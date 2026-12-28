package com.sumitujjwal.kosh.ingest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.sumitujjwal.kosh.data.IngestResult
import com.sumitujjwal.kosh.data.TransactionRepository
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.RawMessage

data class BackfillSummary(
    val scanned: Int,
    val created: Int,
    val merged: Int,
    val skipped: Int,
    val needsReview: Int,
    val error: String? = null,
) {
    fun describe(): String =
        error ?: buildString {
            append("Scanned $scanned SMS · $created imported")
            if (merged > 0) append(" · $merged merged")
            if (skipped > 0) append(" · $skipped skipped")
            if (needsReview > 0) append(" · $needsReview need review")
        }
}

/** Reads the SMS inbox for the last [days] days. Idempotent: re-runs are absorbed by fingerprints + dedup. */
class SmsBackfill(private val context: Context, private val repository: TransactionRepository) {

    suspend fun run(days: Int = 30, now: Long = System.currentTimeMillis(), onProgress: (Int, Int) -> Unit = { _, _ -> }): BackfillSummary {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return BackfillSummary(0, 0, 0, 0, 0, error = "SMS permission not granted")
        }
        val since = now - days * 24L * 60 * 60 * 1000
        val rows = mutableListOf<Triple<String?, String, Long>>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            val ai = c.getColumnIndex(Telephony.Sms.ADDRESS)
            val bi = c.getColumnIndex(Telephony.Sms.BODY)
            val di = c.getColumnIndex(Telephony.Sms.DATE)
            while (c.moveToNext()) {
                rows += Triple(c.getString(ai), c.getString(bi) ?: "", c.getLong(di))
            }
        }
        var created = 0
        var merged = 0
        var skipped = 0
        var review = 0
        rows.forEachIndexed { i, (sender, body, date) ->
            when (val r = repository.ingest(RawMessage(EventSource.SMS, sender = sender, text = body, receivedAt = date))) {
                is IngestResult.Created -> {
                    created++
                    if (r.needsReview) review++
                }
                is IngestResult.Merged -> merged++
                else -> skipped++
            }
            onProgress(i + 1, rows.size)
        }
        return BackfillSummary(rows.size, created, merged, skipped, review)
    }
}
