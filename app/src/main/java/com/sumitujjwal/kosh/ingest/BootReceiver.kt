package com.sumitujjwal.kosh.ingest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sumitujjwal.kosh.work.BinPurgeWorker
import com.sumitujjwal.kosh.work.QuietHoursSummaryWorker

/** Re-schedules the morning summary after reboot. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            QuietHoursSummaryWorker.scheduleNext(context)
            runCatching { BinPurgeWorker.schedule(context) }
        }
    }
}
