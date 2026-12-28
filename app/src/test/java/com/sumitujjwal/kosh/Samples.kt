package com.sumitujjwal.kosh

import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.RawMessage
import java.time.LocalDateTime
import java.time.ZoneId

object Samples {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    fun at(y: Int, mo: Int, d: Int, h: Int = 12, mi: Int = 0): Long =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    const val HDFC_SMS = """Txn Rs.130.00
On HDFC Bank Card 7969
At *yt8s@pty 
by UPI 672823678723
On 28-12
Not You?
Call 18002586161/SMS BLOCK CC 7969 to 7308080808"""

    const val HDFC_EMAIL = "Dear Customer, Greetings from HDFC Bank! We're sharing this alert to help you quickly check a recent UPI transaction made using your RuPay Credit Card. Transaction Details: Rs.170.00 has been debited from your RuPay Credit Card (ending 7969) Paid to *******************6533@fbpe Date: 27-12-26 UPI Transaction Reference Number: 672730592283"

    const val SLICE_SMS = "Rs. 4,500 sent from a/c xx7215 on 04-Dec-26 to ISHARATH BANU (UPI Ref: 670409143102). Not you? Call 08048329999 - slice"

    const val SLICE_EMAIL_TITLE = "Your UPI debit transactions on 28-December-2026"
    const val SLICE_EMAIL = "Hi SUMIT, ₹233.15 debited from your slice account xx7215 via UPI. Transaction date 28-Dec-26 To Dominos Pizza RRN 672831670335"

    const val BOB_DEBIT = "Rs.295.00 Dr. from A/C XXXXXX1029 and Cr. to zeptomarketplac846299.rzp@rxairtel. Ref:125158940638. AvlBal:Rs33.42(2026:12:26 12:51:59). Not you? Call 18005700/5000-BOB"

    const val BOB_CREDIT = "Rs.295 Credited to A/c ...1029 from:ONLINE/210412930. Total Bal:Rs.4362.41CR. Avlbl Amt:Rs.4362.41(05-08-2026 14:56:51) - Bank of Baroda"

    fun sms(text: String, receivedAt: Long, sender: String? = null) = RawMessage(EventSource.SMS, sender = sender, text = text, receivedAt = receivedAt)
    fun email(title: String?, text: String, receivedAt: Long) =
        RawMessage(EventSource.NOTIFICATION, packageName = "com.google.android.gm", title = title, text = text, receivedAt = receivedAt)
}
