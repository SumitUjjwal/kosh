package com.sumitujjwal.kosh.data

import android.content.Context
import com.sumitujjwal.kosh.data.db.CustomCategoryEntity
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.data.db.MerchantRuleEntity
import com.sumitujjwal.kosh.data.db.ParserTemplateEntity
import com.sumitujjwal.kosh.data.db.RawEventEntity
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.categorize.Categorizer
import com.sumitujjwal.kosh.domain.categorize.MerchantRule
import com.sumitujjwal.kosh.domain.dedup.DedupCandidate
import com.sumitujjwal.kosh.domain.dedup.Deduplicator
import com.sumitujjwal.kosh.domain.dedup.IncomingTxn
import com.sumitujjwal.kosh.domain.dedup.RefundMatcher
import com.sumitujjwal.kosh.domain.bin.RecycleBin
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.model.CategoryOption
import com.sumitujjwal.kosh.domain.model.MerchantNames
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.ParseStatus
import com.sumitujjwal.kosh.domain.model.RawMessage
import com.sumitujjwal.kosh.domain.model.TemplateStatus
import com.sumitujjwal.kosh.domain.model.TxnStatus
import com.sumitujjwal.kosh.domain.parser.ShippedTemplates
import com.sumitujjwal.kosh.domain.parser.TemplateLearner
import com.sumitujjwal.kosh.domain.parser.TransactionParser
import com.sumitujjwal.kosh.domain.parser.TwelveHourSmsRepair
import com.sumitujjwal.kosh.export.JsonImporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest

sealed class IngestResult {
    data class Created(val txn: TransactionEntity, val needsReview: Boolean) : IngestResult()
    data class Merged(val txn: TransactionEntity) : IngestResult()
    data object DuplicateEvent : IngestResult()
    data object NotATransaction : IngestResult()
}

data class ImportCommitResult(
    val imported: Int,
    val duplicatesSkipped: Int,
    val invalidSkipped: Int,
    val error: String? = null,
) {
    fun describe(): String = when {
        error != null -> error
        imported == 0 && duplicatesSkipped == 0 && invalidSkipped == 0 -> "Nothing to import"
        else -> buildString {
            append("Imported $imported")
            if (duplicatesSkipped > 0) append(" · skipped $duplicatesSkipped duplicate${if (duplicatesSkipped == 1) "" else "s"}")
            if (invalidSkipped > 0) append(" · skipped $invalidSkipped invalid")
        }
    }
}

data class ManualExpense(
    val amountPaise: Long,
    val merchant: String,
    val categoryId: String?,
    val instrumentType: InstrumentType,
    val timestamp: Long,
    val note: String?,
    val direction: Direction = Direction.DEBIT,
)

/** Single entry point for turning captured messages into stored transactions. */
class TransactionRepository(
    private val db: KoshDatabase,
    private val settings: SettingsStore,
) {
    private val mutex = Mutex()
    private val txns = db.transactionDao()
    private val raws = db.rawEventDao()
    private val rules = db.merchantRuleDao()
    private val templates = db.parserTemplateDao()
    private val customCategories = db.customCategoryDao()

    val transactions: Flow<List<TransactionEntity>> = txns.observeAll()
    val pendingReview: Flow<List<TransactionEntity>> = txns.observePending()
    val merchantRules: Flow<List<MerchantRuleEntity>> = rules.observeAll()
    val parserTemplates: Flow<List<ParserTemplateEntity>> = templates.observeAll()
    val deletedTransactions: Flow<List<TransactionEntity>> = txns.observeDeleted()

    /** Built-in + user-created categories. */
    val categoryCatalog: Flow<CategoryCatalog> = customCategories.observeAll().map { list ->
        CategoryCatalog(list.map { it.toOption() })
    }

    suspend fun catalogNow(): CategoryCatalog = CategoryCatalog(customCategories.all().map { it.toOption() })

    suspend fun seedShippedTemplates() {
        val existing = templates.all().map { it.templateKey }.toSet()
        ShippedTemplates.all.filter { it.id !in existing }.forEach { t ->
            templates.insert(
                ParserTemplateEntity(
                    templateKey = t.id,
                    senderPattern = t.senderPattern,
                    source = t.source,
                    skeletonRegex = t.skeletonRegex,
                    fieldMap = t.fieldMap,
                    status = TemplateStatus.SHIPPED.name,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    /**
     * One-time correction for SMS rows whose 12-hour stamp was stored without AM/PM.
     * Uses the original [RawEventEntity.receivedAt] kept with each captured message.
     * Manual and cash entries are never changed.
     */
    suspend fun repairTwelveHourSmsTimes(): Int = mutex.withLock {
        if (settings.twelveHourSmsTimeRepairDone) return@withLock 0
        val rawById = raws.all().associateBy { it.id }
        var repaired = 0
        for (txn in txns.allIncludingDeleted()) {
            if (txn.source != EventSource.SMS.name) continue
            val rawId = txn.rawEventId ?: continue
            val raw = rawById[rawId] ?: continue
            if (raw.source != EventSource.SMS.name) continue
            val corrected = TwelveHourSmsRepair.correctedTimestamp(txn.timestamp, raw.receivedAt) ?: continue
            txns.update(txn.copy(timestamp = corrected))
            repaired++
        }
        settings.twelveHourSmsTimeRepairDone = true
        repaired
    }

    /**
     * Parse → dedup → categorize → store. [notifyAllowed] is false for backfill so historical
     * messages never spam review notifications.
     */
    suspend fun ingest(message: RawMessage): IngestResult = mutex.withLock {
        val fullText = listOfNotNull(message.title, message.text).joinToString("\n")
        val fp = fingerprint(message.source, message.sender ?: message.packageName, fullText, message.receivedAt)
        val existingRaw = raws.byFingerprint(fp)
        if (existingRaw != null) {
            if (existingRaw.parseStatus == ParseStatus.IGNORED.name) {
                return IngestResult.NotATransaction
            }
            // If a transaction (active or in Recycle Bin) still exists for this raw event, skip it.
            // If the transaction was permanently deleted (orphaned raw_event), remove the stale row and re-ingest.
            if (txns.byRawEventId(existingRaw.id) != null) {
                return IngestResult.DuplicateEvent
            }
            raws.deleteById(existingRaw.id)
        }
        val rawId = raws.insert(
            RawEventEntity(
                source = message.source.name,
                sender = message.sender,
                packageName = message.packageName,
                rawText = fullText,
                receivedAt = message.receivedAt,
                parseStatus = ParseStatus.UNPARSED.name,
                fingerprint = fp,
            ),
        )

        val parsed = TransactionParser.parse(message)
        if (parsed == null) {
            raws.updateStatus(rawId, ParseStatus.IGNORED.name)
            return IngestResult.NotATransaction
        }
        raws.updateStatus(rawId, ParseStatus.PARSED.name)
        templates.incrementHit(parsed.templateId)

        // Learn a skeleton for formats that only the generic heuristic understood.
        if (parsed.templateId == "generic_heuristic") {
            val learned = TemplateLearner.skeletonize(fullText, parsed)
            val existing = templates.bySkeleton(learned.skeleton)
            if (existing == null) {
                templates.insert(
                    ParserTemplateEntity(
                        templateKey = "learned_" + learned.skeleton.hashCode().toUInt().toString(16),
                        senderPattern = message.sender ?: message.packageName ?: "",
                        source = message.source.name,
                        skeletonRegex = learned.skeleton,
                        fieldMap = learned.fieldMap.entries.joinToString(",") { "${it.key}=${it.value}" },
                        status = TemplateStatus.DRAFT.name,
                        hitCount = 1,
                        createdAt = System.currentTimeMillis(),
                    ),
                )
            } else {
                templates.incrementSkeletonHit(learned.skeleton)
            }
        }

        val incoming = IncomingTxn(
            amountPaise = parsed.amountPaise,
            direction = parsed.direction,
            accountLast4 = parsed.accountLast4,
            referenceId = parsed.referenceId,
            timestamp = parsed.timestamp,
            source = message.source,
            merchantDisplay = parsed.merchantDisplay,
            merchantKey = parsed.merchantKey,
        )

        val window = txns.between(parsed.timestamp - Deduplicator.WINDOW_MS, parsed.timestamp + Deduplicator.WINDOW_MS)
        val byRef = parsed.referenceId?.let { txns.byReference(it) }.orEmpty()
        val candidates = (window + byRef).distinctBy { it.id }.map { it.toCandidate() }
        val dup = Deduplicator.findDuplicate(incoming, candidates)
        if (dup != null) {
            val current = txns.byId(dup.id)!!
            if (current.deletedAt != null) {
                // The user moved this payment to the Recycle Bin: never re-create it from a
                // re-delivered SMS / email or a backfill re-run.
                raws.updateStatus(rawId, ParseStatus.DUPLICATE.name)
                return IngestResult.Merged(current)
            }
            val mergedMerchant = Deduplicator.richerMerchant(current.merchantDisplay, parsed.merchantDisplay)
            val mergedKey = Deduplicator.richerKey(current.merchantKey, parsed.merchantKey)
            var updated = current.copy(
                merchantDisplay = mergedMerchant,
                merchantKey = mergedKey,
                referenceId = current.referenceId ?: parsed.referenceId,
                accountLast4 = current.accountLast4 ?: parsed.accountLast4,
                bankName = current.bankName ?: parsed.bankName,
                viaUpi = current.viaUpi || parsed.viaUpi,
            )
            if (updated.status == TxnStatus.PENDING_REVIEW.name) {
                val cat = Categorizer.categorize(parsed.copy(merchantDisplay = mergedMerchant, merchantKey = mergedKey), loadRules())
                if (cat.status == TxnStatus.AUTO) updated = updated.copy(categoryId = cat.categoryId, status = cat.status.name)
            }
            txns.update(updated)
            raws.updateStatus(rawId, ParseStatus.DUPLICATE.name)
            return IngestResult.Merged(updated)
        }

        val cat = Categorizer.categorize(parsed, loadRules())
        var entity = TransactionEntity(
            amountPaise = parsed.amountPaise,
            direction = parsed.direction.name,
            merchantDisplay = parsed.merchantDisplay,
            merchantKey = parsed.merchantKey,
            categoryId = cat.categoryId,
            instrumentType = parsed.instrumentType.name,
            accountLast4 = parsed.accountLast4,
            bankName = parsed.bankName,
            referenceId = parsed.referenceId,
            timestamp = parsed.timestamp,
            source = message.source.name,
            status = cat.status.name,
            rawEventId = rawId,
            viaUpi = parsed.viaUpi,
        )
        val id = txns.insert(entity)
        entity = entity.copy(id = id)

        if (parsed.direction == Direction.CREDIT) {
            val debit = RefundMatcher.findOriginalDebit(incoming, txns.unrefundedDebits().map { it.toCandidate() })
            if (debit != null) {
                txns.byId(debit.id)?.let { d -> txns.update(d.copy(linkedRefundId = id)) }
                entity = entity.copy(linkedRefundId = debit.id)
                txns.update(entity)
            }
        }
        IngestResult.Created(entity, needsReview = entity.status == TxnStatus.PENDING_REVIEW.name)
    }

    private suspend fun loadRules(): List<MerchantRule> =
        rules.all().map { MerchantRule(it.pattern, it.categoryId, it.displayName) }

    suspend fun addManual(m: ManualExpense): Long = mutex.withLock {
        txns.insert(
            TransactionEntity(
                amountPaise = m.amountPaise,
                direction = m.direction.name,
                merchantDisplay = m.merchant.ifBlank { "Cash expense" },
                merchantKey = TransactionParser.merchantKey(m.merchant),
                categoryId = m.categoryId,
                instrumentType = m.instrumentType.name,
                accountLast4 = null,
                bankName = null,
                referenceId = null,
                timestamp = m.timestamp,
                source = EventSource.MANUAL.name,
                status = if (m.categoryId != null) TxnStatus.CONFIRMED.name else TxnStatus.PENDING_REVIEW.name,
                note = m.note,
            ),
        )
    }

    /** Confirm a category from the review sheet or a notification action; optionally learn a rule. */
    suspend fun confirmCategory(
        txnId: Long,
        categoryId: String,
        merchantName: String? = null,
        learnRule: Boolean = true,
    ) = mutex.withLock {
        val txn = txns.byId(txnId) ?: return@withLock
        val incomingName = merchantName?.trim()?.takeIf { it.isNotEmpty() }
        val display = incomingName ?: txn.merchantDisplay
        val incomingKey = incomingName?.let(TransactionParser::merchantKey)
        val key = when {
            incomingKey != null && (
                txn.merchantKey.isNullOrBlank() ||
                    MerchantNames.isGenericPlaceholder(txn.merchantDisplay) ||
                    MerchantNames.isGenericPlaceholder(txn.merchantKey)
                ) -> incomingKey
            else -> txn.merchantKey ?: incomingKey ?: TransactionParser.merchantKey(display)
        }
        txns.update(
            txn.copy(
                categoryId = categoryId,
                status = TxnStatus.CONFIRMED.name,
                merchantDisplay = display,
                merchantKey = key,
                reviewDeferred = false,
            ),
        )
        val pattern = key
        if (learnRule && categoryId != Category.TRANSFER.id && MerchantNames.canLearnRule(display, pattern)) {
            val existing = rules.byPattern(pattern!!)
            rules.upsert(
                MerchantRuleEntity(
                    id = existing?.id ?: 0,
                    pattern = pattern,
                    categoryId = categoryId,
                    displayName = incomingName ?: existing?.displayName ?: display,
                    matchCount = (existing?.matchCount ?: 0) + 1,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                ),
            )
            // Apply the new rule to other pending spends from the same merchant.
            txns.pending().filter { it.id != txnId && it.merchantKey == pattern }.forEach {
                txns.update(it.copy(categoryId = categoryId, status = TxnStatus.AUTO.name))
            }
        }
    }

    /** Rename a stored spend without changing amount, date, UTR, source, or SMS dedupe identity. */
    suspend fun updateMerchant(txnId: Long, merchantName: String) = mutex.withLock {
        val txn = txns.byId(txnId) ?: return@withLock
        val display = merchantName.trim().replace(Regex("\\s+"), " ")
        if (display.isEmpty()) return@withLock
        txns.update(
            txn.copy(
                merchantDisplay = display,
                merchantKey = TransactionParser.merchantKey(display),
            ),
        )
    }

    suspend fun markTransferOrIgnore(txnId: Long) = mutex.withLock {
        txns.byId(txnId)?.let {
            txns.update(it.copy(categoryId = Category.TRANSFER.id, status = TxnStatus.CONFIRMED.name, reviewDeferred = false))
        }
    }

    /** Permanently delete (used internally). User-facing deletes go to the Recycle Bin. */
    suspend fun deleteTransaction(txnId: Long) = txns.delete(txnId)

    // ------------------------------------------------------------ Recycle Bin

    suspend fun moveToBin(txnId: Long, now: Long = System.currentTimeMillis()) = mutex.withLock {
        txns.softDelete(txnId, now)
        Unit
    }

    /** Soft-delete every active transaction. Returns how many were moved to the Bin. */
    suspend fun resetAllTransactions(now: Long = System.currentTimeMillis()): Int = mutex.withLock {
        txns.softDeleteAll(now)
    }

    suspend fun activeInRange(fromInclusive: Long, toInclusive: Long): List<TransactionEntity> =
        txns.activeBetween(fromInclusive, toInclusive)

    /**
     * Soft-delete active transactions whose timestamps fall in [[fromInclusive], [toInclusive]].
     * Rows move to the Recycle Bin the same way as [resetAllTransactions], including manual entries.
     */
    suspend fun resetTransactionsInRange(
        fromInclusive: Long,
        toInclusive: Long,
        now: Long = System.currentTimeMillis(),
    ): Int = mutex.withLock {
        if (fromInclusive > toInclusive) return@withLock 0
        txns.softDeleteBetween(fromInclusive, toInclusive, now)
    }

    suspend fun restoreFromBin(txnId: Long) = txns.restore(txnId)

    suspend fun restoreAllFromBin() = txns.restoreAll()

    suspend fun deleteForever(txnId: Long) = mutex.withLock {
        val rawId = txns.byId(txnId)?.rawEventId
        txns.deleteForever(txnId)
        if (rawId != null) raws.deleteById(rawId)
    }

    suspend fun emptyBin(): Int = mutex.withLock {
        raws.deleteForBinnedTransactions()
        val removed = txns.emptyBin()
        raws.deleteOrphanedTransactionEvents()
        removed
    }

    /** Permanently remove Bin items older than 30 days. */
    suspend fun purgeExpiredDeletedTransactions(now: Long = System.currentTimeMillis()): Int = mutex.withLock {
        val cutoff = RecycleBin.cutoff(now)
        raws.deleteForExpiredBinnedTransactions(cutoff)
        val removed = txns.purgeDeletedBefore(cutoff)
        if (removed > 0) raws.deleteOrphanedTransactionEvents()
        removed
    }

    suspend fun deletedNow(): List<TransactionEntity> = txns.deleted()

    // ------------------------------------------------------------ Custom categories

    /** Create a custom category. Returns its id, or null if the name is invalid / duplicate. */
    suspend fun addCustomCategory(name: String, colorIndex: Int, now: Long = System.currentTimeMillis()): String? = mutex.withLock {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        if (CategoryCatalog.validateName(clean, catalogNow()) != null) return@withLock null
        val id = CategoryCatalog.customId(clean, now)
        runCatching { customCategories.insert(CustomCategoryEntity(id, clean, colorIndex, now)) }.getOrNull() ?: return@withLock null
        id
    }

    /** Delete a custom category; its transactions (including binned ones) and rules fall back to Other. */
    suspend fun deleteCustomCategory(id: String) = mutex.withLock {
        if (!id.startsWith("custom_")) return@withLock
        txns.reassignCategory(id, Category.OTHER.id)
        rules.all().filter { it.categoryId == id }.forEach { rules.delete(it.id) }
        customCategories.delete(id)
    }

    /** Resolve an inline-reply label, including custom category names. */
    suspend fun resolveCategoryLabel(text: String): String? = catalogNow().resolveLabel(text)

    suspend fun deleteRule(id: Long) = rules.delete(id)

    suspend fun markDeferred(id: Long) {
        txns.byId(id)?.let { txns.update(it.copy(reviewDeferred = true)) }
    }

    suspend fun markNotified(id: Long) = txns.markNotified(listOf(id))

    suspend fun deferredUnnotified(): List<TransactionEntity> = txns.deferredUnnotified()

    suspend fun markNotifiedAll(ids: List<Long>) = txns.markNotified(ids)

    suspend fun pendingNow(): List<TransactionEntity> = txns.pending()

    suspend fun allNow(): List<TransactionEntity> = txns.all()

    suspend fun byId(id: Long): TransactionEntity? = txns.byId(id)

    suspend fun previewImport(json: String): JsonImporter.Classification {
        val parsed = JsonImporter.parse(json)
        return JsonImporter.classify(parsed, txns.allIncludingDeleted(), catalogNow())
    }

    /**
     * Insert classified import rows as IMPORT-sourced transactions.
     * Re-checks duplicates against the live ledger so a second import of the same file is a no-op.
     * Imported spends never enqueue review notifications.
     */
    suspend fun commitImport(json: String): ImportCommitResult = mutex.withLock {
        val preview = JsonImporter.classify(JsonImporter.parse(json), txns.allIncludingDeleted(), catalogNow())
        if (preview.parseError != null) {
            return@withLock ImportCommitResult(0, preview.duplicateCount, preview.invalidCount, preview.parseError)
        }
        preview.fresh.forEach { row ->
            val parsed = row.parsed
            txns.insert(
                TransactionEntity(
                    amountPaise = parsed.amountPaise,
                    direction = parsed.direction.name,
                    merchantDisplay = parsed.merchant?.ifBlank { null } ?: if (parsed.direction == Direction.CREDIT) "Income" else "Imported",
                    merchantKey = TransactionParser.merchantKey(parsed.merchant),
                    categoryId = row.categoryId,
                    instrumentType = parsed.instrument.name,
                    accountLast4 = parsed.accountLast4,
                    bankName = parsed.bank,
                    referenceId = parsed.referenceId,
                    timestamp = parsed.timestamp,
                    source = EventSource.IMPORT.name,
                    status = row.status.name,
                    note = parsed.note,
                    viaUpi = parsed.instrument == InstrumentType.UPI,
                    reviewNotified = true,
                    reviewDeferred = false,
                ),
            )
        }
        ImportCommitResult(preview.newCount, preview.duplicateCount, preview.invalidCount, null)
    }

    companion object {
        fun fingerprint(source: EventSource, origin: String?, text: String, receivedAt: Long): String {
            val bucket = receivedAt / 1000L
            val input = "${source.name}|${origin.orEmpty()}|${TransactionParser.normalize(text)}|$bucket"
            return MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
        }

        fun create(context: Context): TransactionRepository =
            TransactionRepository(KoshDatabase.get(context), SettingsStore(context))
    }
}

fun TransactionEntity.toCandidate() = DedupCandidate(
    id = id,
    amountPaise = amountPaise,
    direction = Direction.valueOf(direction),
    accountLast4 = accountLast4,
    referenceId = referenceId,
    timestamp = timestamp,
    source = EventSource.valueOf(source),
    merchantDisplay = merchantDisplay,
    merchantKey = merchantKey,
)

fun CustomCategoryEntity.toOption() = CategoryOption(
    id = id,
    label = name,
    emoji = "🏷️",
    color = CategoryCatalog.colorFor(colorIndex),
    custom = true,
)
