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

    /**
     * Credit-card bill payment acknowledgements are not income. The card spends
     * are already tracked, and the bank / UPI outflow may already be logged.
     */
    private val creditCardPaymentAck = listOf(
        Regex("(?i)payment\\s+of\\s+.+received\\s+towards\\s+your\\s+credit\\s*card"),
        Regex("(?i)received\\s+towards\\s+your\\s+credit\\s*card"),
        Regex("(?i)credited\\s+to\\s+your\\s+credit\\s*card"),
        Regex("(?i)credit\\s*card\\s+payment\\s+received"),
        Regex("(?i)payment\\s+towards\\s+your\\s+credit\\s*card"),
        Regex("(?i)bill\\s+payment\\s+received\\s+for\\s+your\\s+credit\\s*card"),
        Regex("(?i)payment\\s+.{0,48}(?:received|credited).{0,48}credit\\s*card"),
        Regex("(?i)(?:received|credited).{0,48}(?:towards|for|on)\\s+your\\s+credit\\s*card"),
        Regex("(?i)thank\\s+you\\s+for\\s+(?:your\\s+)?payment.{0,48}credit\\s*card"),
    )

    private val txnSignal = Regex("(?i)\\b(debited|credited|sent|spent|paid|withdrawn|received|txn|dr\\.?|purchase|refund)\\b")

    fun isNonTransaction(body: String): Boolean {
        if (patterns.any { it.containsMatchIn(body) }) return true
        if (creditCardPaymentAck.any { it.containsMatchIn(body) }) return true
        return !txnSignal.containsMatchIn(body)
    }
}
