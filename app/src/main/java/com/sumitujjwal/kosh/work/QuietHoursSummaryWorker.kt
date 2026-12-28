package com.sumitujjwal.kosh.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sumitujjwal.kosh.KoshApp
import com.sumitujjwal.kosh.domain.quiet.QuietHours
import com.sumitujjwal.kosh.notify.ReviewNotificationManager
import java.util.concurrent.TimeUnit

/** Posts one morning summary of spends whose review notifications were deferred by Quiet Hours. */
class QuietHoursSummaryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as KoshApp
        val deferred = app.repository.deferredUnnotified()
        if (deferred.isNotEmpty()) {
            ReviewNotificationManager.notifyMorningSummary(applicationContext, deferred)
            app.repository.markNotifiedAll(deferred.map { it.id })
        }
        scheduleNext(applicationContext, force = true)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "kosh_quiet_hours_summary"

        fun scheduleNext(context: Context, force: Boolean = false) {
            val app = context.applicationContext as? KoshApp
            val config = app?.settings?.quietHours?.value ?: com.sumitujjwal.kosh.domain.quiet.QuietHoursConfig()
            val now = System.currentTimeMillis()
            val target = QuietHours.nextQuietEnd(now, config.copy(endMinute = config.endMinute))
            val request = OneTimeWorkRequestBuilder<QuietHoursSummaryWorker>()
                .setInitialDelay((target - now).coerceAtLeast(60_000L), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                if (force) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
