package com.sumitujjwal.kosh.ingest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.sumitujjwal.kosh.KoshApp
import com.sumitujjwal.kosh.data.IngestResult
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.RawMessage
import kotlinx.coroutines.launch

/** Receives incoming SMS and feeds transaction alerts into the pipeline. */
class SmsBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return
        // Multipart SMS: concatenate bodies per originating address.
        val grouped = parts.groupBy { it.originatingAddress ?: "" }
        val app = context.applicationContext as KoshApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                for ((sender, msgs) in grouped) {
                    val body = msgs.joinToString("") { it.messageBody ?: "" }
                    val ts = msgs.first().timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
                    val result = app.repository.ingest(
                        RawMessage(source = EventSource.SMS, sender = sender, text = body, receivedAt = ts),
                    )
                    if (result is IngestResult.Created && result.needsReview) {
                        ReviewDispatcher.dispatch(app, result.txn)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
