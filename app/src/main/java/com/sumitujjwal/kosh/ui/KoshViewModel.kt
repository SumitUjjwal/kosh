package com.sumitujjwal.kosh.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sumitujjwal.kosh.KoshApp
import com.sumitujjwal.kosh.data.ImportCommitResult
import com.sumitujjwal.kosh.data.ManualExpense
import com.sumitujjwal.kosh.export.JsonImporter
import com.sumitujjwal.kosh.data.db.MerchantRuleEntity
import com.sumitujjwal.kosh.data.db.ParserTemplateEntity
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.quiet.QuietHoursConfig
import com.sumitujjwal.kosh.ingest.SmsBackfill
import com.sumitujjwal.kosh.ui.theme.ThemePreference
import com.sumitujjwal.kosh.work.QuietHoursSummaryWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class KoshViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as KoshApp
    private val repo = app.repository

    val transactions: StateFlow<List<TransactionEntity>> =
        repo.transactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val pending: StateFlow<List<TransactionEntity>> =
        repo.pendingReview.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val deleted: StateFlow<List<TransactionEntity>> =
        repo.deletedTransactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val catalog: StateFlow<CategoryCatalog> =
        repo.categoryCatalog.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryCatalog())
    val rules: StateFlow<List<MerchantRuleEntity>> =
        repo.merchantRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val templates: StateFlow<List<ParserTemplateEntity>> =
        repo.parserTemplates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val quietHours: StateFlow<QuietHoursConfig> = app.settings.quietHours
    val backfillDays: StateFlow<Int> = app.settings.backfillDays
    val themePreference: StateFlow<ThemePreference> = app.settings.themePreference

    val backfillStatus = MutableStateFlow(app.settings.lastBackfillSummary)
    val backfillRunning = MutableStateFlow(false)
    val backfillProgress = MutableStateFlow(0f)

    val encrypted: Boolean get() = com.sumitujjwal.kosh.data.db.KoshDatabase.encrypted

    fun addManual(
        amountPaise: Long,
        merchant: String,
        categoryId: String?,
        instrument: InstrumentType,
        note: String?,
        direction: Direction = Direction.DEBIT,
    ) {
        viewModelScope.launch {
            repo.addManual(
                ManualExpense(
                    amountPaise = amountPaise,
                    merchant = merchant,
                    categoryId = categoryId,
                    instrumentType = instrument,
                    timestamp = System.currentTimeMillis(),
                    note = note,
                    direction = direction,
                ),
            )
        }
    }

    fun confirm(txnId: Long, categoryId: String, merchantName: String?, learnRule: Boolean) {
        viewModelScope.launch { repo.confirmCategory(txnId, categoryId, merchantName, learnRule) }
    }

    fun renameMerchant(txnId: Long, merchantName: String) {
        viewModelScope.launch { repo.updateMerchant(txnId, merchantName) }
    }

    fun ignore(txnId: Long) {
        viewModelScope.launch { repo.markTransferOrIgnore(txnId) }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch { repo.deleteRule(id) }
    }

    fun setQuietHours(config: QuietHoursConfig) {
        app.settings.setQuietHours(config)
        QuietHoursSummaryWorker.scheduleNext(app, force = true)
    }

    fun setBackfillDays(days: Int) = app.settings.setBackfillDays(days)

    fun setThemePreference(preference: ThemePreference) = app.settings.setThemePreference(preference)

    fun runBackfill() {
        if (backfillRunning.value) return
        viewModelScope.launch {
            backfillRunning.value = true
            backfillProgress.value = 0f
            val days = app.settings.backfillDays.value
            try {
                val summary = withContext(Dispatchers.IO) {
                    SmsBackfill(app, repo).run(days) { done, total ->
                        backfillProgress.value = if (total == 0) 1f else done.toFloat() / total
                    }
                }
                val text = "Last $days days: " + summary.describe()
                backfillStatus.value = text
                app.settings.lastBackfillSummary = text
                app.settings.initialBackfillDone = true
            } catch (e: Exception) {
                backfillStatus.value = "Backfill error: ${e.message ?: "unknown"}"
            } finally {
                backfillRunning.value = false
            }
        }
    }

    // ---- Recycle Bin ----
    fun moveToBin(id: Long) { viewModelScope.launch { repo.moveToBin(id) } }
    fun resetAll() { viewModelScope.launch { repo.resetAllTransactions() } }
    fun resetRange(fromInclusive: Long, toInclusive: Long) {
        viewModelScope.launch { repo.resetTransactionsInRange(fromInclusive, toInclusive) }
    }
    fun restore(id: Long) { viewModelScope.launch { repo.restoreFromBin(id) } }
    fun restoreAll() { viewModelScope.launch { repo.restoreAllFromBin() } }
    fun deleteForever(id: Long) { viewModelScope.launch { repo.deleteForever(id) } }
    fun emptyBin() { viewModelScope.launch { repo.emptyBin() } }

    // ---- Custom categories ----
    suspend fun createCategory(name: String, colorIndex: Int): String? = repo.addCustomCategory(name, colorIndex)
    fun deleteCategory(id: String) { viewModelScope.launch { repo.deleteCustomCategory(id) } }

    suspend fun exportRows(): List<TransactionEntity> = repo.allNow()

    suspend fun previewImport(json: String): JsonImporter.Classification = repo.previewImport(json)

    suspend fun commitImport(json: String): ImportCommitResult = repo.commitImport(json)
}
