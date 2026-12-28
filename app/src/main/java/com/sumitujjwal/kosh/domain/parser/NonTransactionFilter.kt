package com.sumitujjwal.kosh.domain.parser

/** Drops messages that mention money but are not completed transactions. */
object NonTransactionFilter {
    private val patterns = listOf(
        Regex("(?i)\\bOTP\\b|one[- ]time password|verification code"),
        Regex("(?i)\\b(requested|requests)\\b.*\\b(money|payment|collect)\\b|collect request|payment request"),
        Regex("(?i)\\b(failed|declined|unsuccessful|could not be processed|reversed)\\b"),
        Regex("(?i)will be (debited|deducted)|scheduled|upcoming|due on|is due|minimum amount due|total amount due|statement"),
        Regex("(?i)\\b(pre-?approved|apply now|offer|cashback up to|win |loan)"),
    )

    private val txnSignal = Regex("(?i)\\b(debited|credited|sent|spent|paid|withdrawn|received|txn|dr\\.?|purchase|refund)\\b")

    fun isNonTransaction(body: String): Boolean {
        if (patterns.any { it.containsMatchIn(body) }) return true
        return !txnSignal.containsMatchIn(body)
    }
}
