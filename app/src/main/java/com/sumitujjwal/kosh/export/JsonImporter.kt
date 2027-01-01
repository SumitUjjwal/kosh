package com.sumitujjwal.kosh.export

import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.TxnStatus
import com.sumitujjwal.kosh.domain.parser.TransactionParser
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import kotlin.math.abs

/**
 * Accepted JSON for Vault import. Fully offline; invalid rows are skipped.
 *
 * Root may be:
 *  - Kosh export: `{ "app": "Kosh", "transactions": [ ... ] }`
 *  - `{ "transactions": [ ... ] }`
 *  - a bare array of objects
 *
 * Each object:
 *  - amount: rupees as a number or string (e.g. 42.10 or "42.10")
 *  - amountPaise: integer paise as a number or string (preferred when both are present)
 *  - timestamp: epoch milliseconds
 *  - date: ISO-8601 date (`2026-12-28`) or date-time (`2026-12-28T14:30:00`, with optional offset / Z)
 *  - direction: `DEBIT` or `CREDIT` (default DEBIT)
 *  - merchant
 *  - category: built-in or custom id, or a category name, matched case-insensitively
 *  - note
 *  - bank
 *  - account or accountLast4
 *  - reference, referenceId, or utr
 *  - instrument: UPI / CREDIT_CARD / DEBIT_CARD / BANK / CASH
 *  - id: optional Kosh export id, used only for duplicate detection
 *
 * Unknown categories become uncategorized (pending review for spends).
 */
object JsonImporter {
    const val DUPLICATE_WINDOW_MS: Long = 60_000L

    data class ParsedRow(
        val exportId: Long?,
        val amountPaise: Long,
        val timestamp: Long,
        val direction: Direction,
        val merchant: String?,
        val categoryRaw: String?,
        val note: String?,
        val bank: String?,
        val accountLast4: String?,
        val referenceId: String?,
        val instrument: InstrumentType,
        val statusRaw: String?,
    )

    data class ParseResult(
        val rows: List<ParsedRow>,
        val invalidCount: Int,
        val parseError: String? = null,
    )

    data class PreparedRow(
        val parsed: ParsedRow,
        val categoryId: String?,
        val status: TxnStatus,
    )

    data class Classification(
        val fresh: List<PreparedRow>,
        val duplicateCount: Int,
        val invalidCount: Int,
        val spanStart: Long?,
        val spanEnd: Long?,
        val parseError: String? = null,
    ) {
        val newCount: Int get() = fresh.size
    }

    fun parse(json: String, zone: ZoneId = ZoneId.systemDefault()): ParseResult {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return ParseResult(emptyList(), 0, "Empty file")
        return try {
            val tokener = JSONTokener(trimmed)
            when (val root = tokener.nextValue()) {
                is JSONArray -> parseArray(root, zone)
                is JSONObject -> {
                    val arr = root.optJSONArray("transactions")
                        ?: return ParseResult(emptyList(), 0, "JSON must be an array or a Kosh export object")
                    parseArray(arr, zone)
                }
                else -> ParseResult(emptyList(), 0, "JSON must be an array or a Kosh export object")
            }
        } catch (_: Exception) {
            ParseResult(emptyList(), 0, "Could not read JSON")
        }
    }

    fun classify(
        parsed: ParseResult,
        existing: List<TransactionEntity>,
        catalog: CategoryCatalog,
    ): Classification {
        if (parsed.parseError != null) {
            return Classification(emptyList(), 0, parsed.invalidCount, null, null, parsed.parseError)
        }
        val pool = existing.toMutableList()
        val fresh = mutableListOf<PreparedRow>()
        var duplicates = 0
        parsed.rows.forEach { row ->
            if (isDuplicate(row, pool)) {
                duplicates++
            } else {
                val prepared = prepare(row, catalog)
                fresh += prepared
                pool += prepared.toSyntheticEntity()
            }
        }
        val stamps = parsed.rows.map { it.timestamp }
        return Classification(
            fresh = fresh,
            duplicateCount = duplicates,
            invalidCount = parsed.invalidCount,
            spanStart = stamps.minOrNull(),
            spanEnd = stamps.maxOrNull(),
        )
    }

    fun matchCategory(raw: String?, catalog: CategoryCatalog): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        catalog.byId(text)?.let { return it.id }
        catalog.all.firstOrNull { it.id.equals(text, ignoreCase = true) }?.let { return it.id }
        catalog.all.firstOrNull { it.label.equals(text, ignoreCase = true) }?.let { return it.id }
        Category.fromLabel(text)?.let { return it.id }
        return catalog.resolveLabel(text)
    }

    private fun parseArray(arr: JSONArray, zone: ZoneId): ParseResult {
        val rows = mutableListOf<ParsedRow>()
        var invalid = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            val row = obj?.let { runCatching { parseObject(it, zone) }.getOrNull() }
            if (row == null) invalid++ else rows += row
        }
        return ParseResult(rows, invalid)
    }

    private fun parseObject(obj: JSONObject, zone: ZoneId): ParsedRow? {
        val amountPaise = readAmountPaise(obj) ?: return null
        if (amountPaise <= 0L) return null
        val timestamp = readTimestamp(obj, zone) ?: return null
        val direction = readDirection(obj) ?: return null
        return ParsedRow(
            exportId = readLong(obj, "id"),
            amountPaise = amountPaise,
            timestamp = timestamp,
            direction = direction,
            merchant = readString(obj, "merchant") ?: readString(obj, "merchantDisplay"),
            categoryRaw = readString(obj, "category"),
            note = readString(obj, "note"),
            bank = readString(obj, "bank") ?: readString(obj, "bankName"),
            accountLast4 = readAccount(obj),
            referenceId = readString(obj, "reference")
                ?: readString(obj, "referenceId")
                ?: readString(obj, "utr"),
            instrument = readInstrument(obj),
            statusRaw = readString(obj, "status"),
        )
    }

    private fun prepare(row: ParsedRow, catalog: CategoryCatalog): PreparedRow {
        val matched = matchCategory(row.categoryRaw, catalog)
        val unknownCategory = !row.categoryRaw.isNullOrBlank() && matched == null
        val categoryId = when {
            matched != null -> matched
            unknownCategory && row.direction == Direction.CREDIT -> Category.INCOME.id
            unknownCategory -> null
            row.direction == Direction.CREDIT -> Category.INCOME.id
            else -> null
        }
        val status = when {
            categoryId == null -> TxnStatus.PENDING_REVIEW
            unknownCategory && row.direction == Direction.DEBIT -> TxnStatus.PENDING_REVIEW
            else -> parseStatus(row.statusRaw) ?: TxnStatus.CONFIRMED
        }
        return PreparedRow(row, categoryId, status)
    }

    private fun parseStatus(raw: String?): TxnStatus? =
        raw?.trim()?.uppercase()?.let { name -> TxnStatus.entries.firstOrNull { it.name == name } }

    internal fun isDuplicate(row: ParsedRow, existing: List<TransactionEntity>): Boolean {
        if (row.exportId != null && existing.any { it.id == row.exportId }) return true
        val ref = normalizeRef(row.referenceId)
        if (ref != null && existing.any { normalizeRef(it.referenceId) == ref }) return true
        val merchant = normalizeMerchant(row.merchant)
        return existing.any { e ->
            e.amountPaise == row.amountPaise &&
                e.direction == row.direction.name &&
                abs(e.timestamp - row.timestamp) <= DUPLICATE_WINDOW_MS &&
                normalizeMerchant(e.merchantDisplay) == merchant
        }
    }

    private fun PreparedRow.toSyntheticEntity() = TransactionEntity(
        id = parsed.exportId ?: Long.MIN_VALUE + parsed.timestamp,
        amountPaise = parsed.amountPaise,
        direction = parsed.direction.name,
        merchantDisplay = parsed.merchant,
        merchantKey = TransactionParser.merchantKey(parsed.merchant),
        categoryId = categoryId,
        instrumentType = parsed.instrument.name,
        accountLast4 = parsed.accountLast4,
        bankName = parsed.bank,
        referenceId = parsed.referenceId,
        timestamp = parsed.timestamp,
        source = "IMPORT",
        status = status.name,
        note = parsed.note,
        reviewNotified = true,
    )

    private fun readAmountPaise(obj: JSONObject): Long? {
        readDecimal(obj, "amountPaise")?.let { paise ->
            return paise.setScale(0, RoundingMode.HALF_UP).longValueExactOrNull()
        }
        val rupees = readDecimal(obj, "amount") ?: return null
        return rupees.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExactOrNull()
    }

    private fun readTimestamp(obj: JSONObject, zone: ZoneId): Long? {
        readLong(obj, "timestamp")?.let { return it }
        val date = readString(obj, "date") ?: return null
        return parseIsoDate(date, zone)
    }

    internal fun parseIsoDate(raw: String, zone: ZoneId): Long? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        try {
            return Instant.parse(text).toEpochMilli()
        } catch (_: DateTimeParseException) {
        }
        try {
            return OffsetDateTime.parse(text).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
        }
        try {
            return LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
        }
        try {
            return LocalDate.parse(text).atStartOfDay(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
        }
        return null
    }

    private fun readDirection(obj: JSONObject): Direction? {
        val raw = readString(obj, "direction") ?: return Direction.DEBIT
        return when (raw.trim().uppercase()) {
            "DEBIT", "DR" -> Direction.DEBIT
            "CREDIT", "CR" -> Direction.CREDIT
            else -> null
        }
    }

    private fun readInstrument(obj: JSONObject): InstrumentType {
        val raw = readString(obj, "instrument") ?: readString(obj, "instrumentType") ?: return InstrumentType.CASH
        val key = raw.trim().uppercase().replace(' ', '_').replace('-', '_')
        return when (key) {
            "UPI" -> InstrumentType.UPI
            "CREDIT_CARD", "CREDITCARD", "CARD", "CC" -> InstrumentType.CREDIT_CARD
            "DEBIT_CARD", "DEBITCARD", "DC" -> InstrumentType.DEBIT_CARD
            "BANK", "ACCOUNT" -> InstrumentType.BANK
            "CASH" -> InstrumentType.CASH
            else -> InstrumentType.entries.firstOrNull { it.name == key } ?: InstrumentType.CASH
        }
    }

    private fun readAccount(obj: JSONObject): String? {
        val raw = readString(obj, "accountLast4") ?: readString(obj, "account") ?: return null
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length >= 4 -> digits.takeLast(4)
            raw.isNotBlank() -> raw.trim()
            else -> null
        }
    }

    private fun readString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.opt(key) ?: return null
        val text = value.toString().trim()
        return text.takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun readLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return when (val value = obj.opt(key)) {
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull()
            else -> null
        }
    }

    private fun readDecimal(obj: JSONObject, key: String): BigDecimal? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return when (val value = obj.opt(key)) {
            is Number -> BigDecimal(value.toString())
            is String -> value.replace(",", "").replace("₹", "").trim().toBigDecimalOrNull()
            else -> null
        }
    }

    private fun normalizeRef(ref: String?): String? =
        ref?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

    private fun normalizeMerchant(merchant: String?): String =
        merchant?.trim()?.lowercase()?.replace(Regex("\\s+"), " ").orEmpty()

    private fun BigDecimal.longValueExactOrNull(): Long? =
        try {
            longValueExact()
        } catch (_: ArithmeticException) {
            null
        }
}
