package com.sumitujjwal.kosh.ingest

import com.sumitujjwal.kosh.KoshApp
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.quiet.QuietHours
import com.sumitujjwal.kosh.notify.ReviewNotificationManager

/** Decides whether to show a review notification now or defer it to the morning summary. */
object ReviewDispatcher {
    suspend fun dispatch(app: KoshApp, txn: TransactionEntity, now: Long = System.currentTimeMillis()) {
        val config = app.settings.quietHours.value
        if (QuietHours.shouldDeferReview(now, config)) {
            app.repository.markDeferred(txn.id)
        } else {
            ReviewNotificationManager.notifyReview(app, txn)
            app.repository.markNotified(txn.id)
        }
    }
}
