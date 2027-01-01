package com.sumitujjwal.kosh

import android.app.Application
import com.sumitujjwal.kosh.data.SettingsStore
import com.sumitujjwal.kosh.data.TransactionRepository
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.notify.ReviewNotificationManager
import com.sumitujjwal.kosh.work.BinPurgeWorker
import com.sumitujjwal.kosh.work.QuietHoursSummaryWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KoshApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: KoshDatabase by lazy { KoshDatabase.get(this) }
    val settings: SettingsStore by lazy { SettingsStore(this) }
    val repository: TransactionRepository by lazy { TransactionRepository(database, settings) }

    override fun onCreate() {
        super.onCreate()
        ReviewNotificationManager.ensureChannels(this)
        appScope.launch {
            repository.seedShippedTemplates()
            runCatching { repository.repairTwelveHourSmsTimes() }
            runCatching { repository.purgeExpiredDeletedTransactions() }
        }
        runCatching { QuietHoursSummaryWorker.scheduleNext(this) }
        runCatching { BinPurgeWorker.schedule(this) }
    }
}
