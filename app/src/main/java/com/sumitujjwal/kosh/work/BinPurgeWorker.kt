package com.sumitujjwal.kosh.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sumitujjwal.kosh.KoshApp
import java.util.concurrent.TimeUnit

/** Daily job that permanently deletes Recycle Bin items older than 30 days. */
class BinPurgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as KoshApp
        runCatching { app.repository.purgeExpiredDeletedTransactions() }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "kosh_bin_purge"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BinPurgeWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
