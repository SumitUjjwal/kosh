package com.sumitujjwal.kosh.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.sumitujjwal.kosh.KoshApp
import com.sumitujjwal.kosh.domain.model.Category
import kotlinx.coroutines.launch

/** Handles quick-tag buttons, inline replies and Ignore from review notifications. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val txnId = intent.getLongExtra(ReviewNotificationManager.EXTRA_TXN_ID, -1L)
        if (txnId < 0) return
        val app = context.applicationContext as KoshApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                when (intent.action) {
                    ReviewNotificationManager.ACTION_TAG -> {
                        val category = intent.getStringExtra(ReviewNotificationManager.EXTRA_CATEGORY) ?: return@launch
                        app.repository.confirmCategory(txnId, category, learnRule = true)
                    }
                    ReviewNotificationManager.ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(ReviewNotificationManager.KEY_REPLY_TEXT)?.toString()?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            val category = app.repository.resolveCategoryLabel(text)
                            if (category != null) {
                                app.repository.confirmCategory(txnId, category, learnRule = true)
                            } else {
                                // Treat free text as a shop label; keep it pending for a category choice in-app
                                // but remember the name.
                                val txn = app.repository.byId(txnId)
                                if (txn != null) {
                                    app.repository.confirmCategory(txnId, Category.OTHER.id, merchantName = text, learnRule = false)
                                }
                            }
                        }
                    }
                    ReviewNotificationManager.ACTION_IGNORE -> app.repository.markTransferOrIgnore(txnId)
                }
                ReviewNotificationManager.cancel(context, txnId)
            } finally {
                pending.finish()
            }
        }
    }
}
