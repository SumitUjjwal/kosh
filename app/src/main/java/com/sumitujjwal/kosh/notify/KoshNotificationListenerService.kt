package com.sumitujjwal.kosh.notify

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.sumitujjwal.kosh.KoshApp
import com.sumitujjwal.kosh.data.IngestResult
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.RawMessage
import com.sumitujjwal.kosh.ingest.ReviewDispatcher
import kotlinx.coroutines.launch

/**
 * Reads transaction alerts from email apps' notifications (Gmail, Outlook, and other mail apps).
 * Nothing leaves the device; only notifications from the allow-listed packages are inspected.
 */
class KoshNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in EMAIL_PACKAGES) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") { it.toString() }
        val body = listOfNotNull(big ?: text, lines).distinct().joinToString("\n").ifBlank { return }
        val app = applicationContext as KoshApp
        val message = RawMessage(
            source = EventSource.NOTIFICATION,
            sender = title,
            packageName = sbn.packageName,
            title = title,
            text = body,
            receivedAt = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis(),
        )
        app.appScope.launch {
            val result = app.repository.ingest(message)
            if (result is IngestResult.Created && result.needsReview) {
                ReviewDispatcher.dispatch(app, result.txn)
            }
        }
    }

    companion object {
        val EMAIL_PACKAGES = setOf(
            "com.google.android.gm",
            "com.microsoft.office.outlook",
            "com.samsung.android.email.provider",
        )
    }
}
