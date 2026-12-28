package com.sumitujjwal.kosh.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.sumitujjwal.kosh.MainActivity
import com.sumitujjwal.kosh.R
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.ui.Money

/** Posts local review notifications for uncategorized spends, with quick-tag actions. */
object ReviewNotificationManager {
    const val CHANNEL_REVIEW = "kosh_review"
    const val CHANNEL_SUMMARY = "kosh_summary"
    const val SUMMARY_ID = 900_001

    const val ACTION_TAG = "com.sumitujjwal.kosh.action.TAG"
    const val ACTION_REPLY = "com.sumitujjwal.kosh.action.REPLY"
    const val ACTION_IGNORE = "com.sumitujjwal.kosh.action.IGNORE"
    const val EXTRA_TXN_ID = "txn_id"
    const val EXTRA_CATEGORY = "category_id"
    const val KEY_REPLY_TEXT = "reply_text"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REVIEW, "Spends to review", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Asks you to tag spends Kosh could not categorize"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARY, "Morning review summary", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Summary of spends captured during quiet hours"
            },
        )
    }

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun actionIntent(context: Context, action: String, txnId: Long, category: String?, requestCode: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TXN_ID, txnId)
            category?.let { putExtra(EXTRA_CATEGORY, it) }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (action == ACTION_REPLY) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    fun notifyReview(context: Context, txn: TransactionEntity) {
        if (!canPost(context)) return
        val merchant = txn.merchantDisplay ?: "Unknown merchant"
        val title = "Where did you spend ${Money.format(txn.amountPaise)}?"
        val body = buildString {
            append(merchant)
            txn.bankName?.let { append(" · ").append(it) }
            txn.accountLast4?.let { append(" ••").append(it) }
        }
        val open = PendingIntent.getActivity(
            context,
            txn.id.toInt(),
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_REVIEW, txn.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val base = (txn.id * 10).toInt()
        val builder = NotificationCompat.Builder(context, CHANNEL_REVIEW)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\nTap a category, or reply with your own label."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, "Food", actionIntent(context, ACTION_TAG, txn.id, Category.FOOD.id, base + 1))
            .addAction(0, "Groceries", actionIntent(context, ACTION_TAG, txn.id, Category.GROCERIES.id, base + 2))
            .addAction(0, "Travel", actionIntent(context, ACTION_TAG, txn.id, Category.TRAVEL.id, base + 3))

        val remoteInput = RemoteInput.Builder(KEY_REPLY_TEXT).setLabel("Category or shop name").build()
        builder.addAction(
            NotificationCompat.Action.Builder(
                0,
                "Reply",
                actionIntent(context, ACTION_REPLY, txn.id, null, base + 4),
            ).addRemoteInput(remoteInput).build(),
        )
        builder.addAction(0, "Ignore", actionIntent(context, ACTION_IGNORE, txn.id, null, base + 5))

        NotificationManagerCompat.from(context).notify(txn.id.toInt(), builder.build())
    }

    fun notifyMorningSummary(context: Context, pending: List<TransactionEntity>) {
        if (!canPost(context) || pending.isEmpty()) return
        val total = pending.sumOf { it.amountPaise }
        val open = PendingIntent.getActivity(
            context,
            SUMMARY_ID,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_REVIEW, -1L),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val lines = pending.take(6).joinToString("\n") { "${Money.format(it.amountPaise)} · ${it.merchantDisplay ?: "Unknown"}" }
        val n = NotificationCompat.Builder(context, CHANNEL_SUMMARY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${pending.size} spend${if (pending.size == 1) "" else "s"} to review (${Money.format(total)})")
            .setContentText("Captured overnight. Tap to tag them.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(SUMMARY_ID, n)
    }

    fun cancel(context: Context, txnId: Long) = NotificationManagerCompat.from(context).cancel(txnId.toInt())
}
