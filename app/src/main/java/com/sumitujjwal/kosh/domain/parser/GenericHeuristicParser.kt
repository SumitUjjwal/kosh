package com.sumitujjwal.kosh.domain.parser

import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.ParsedTransaction
import com.sumitujjwal.kosh.domain.model.RawMessage

/**
 * Fallback heuristic parser for formats no shipped or learned template covers.
 * Extracts amount, direction, account, counterparty (VPA or name) and reference by
 * looking for common Indian banking phrasings.
 */
object GenericHeuristicParser {

    private val AMOUNT = Regex("(?i)(?:(?:Rs\\.?|INR|₹)\\s*([\\d,]+(?:\\.\\d{1,2})?)|(?:debited|credited)\\s+(?:by|with|for)\\s+([\\d,]+(?:\\.\\d{1,2})?))")
    private val ACCOUNT = Regex(
        "(?i)(?:a/c|ac|acct|account|card)\\s*(?:no\\.?\\s*)?(?:ending(?:\\s+with)?\\s*)?[:\\-]?\\s*[xX*.]*(\\d{2,6})\\b",
    )
    private val REF = Regex(
        "(?i)(?:UPI\\s*(?:Ref(?:erence)?(?:\\s*(?:No|Number|ID))?\\.?)?|RRN|Ref(?:erence)?(?:\\s*(?:No|Number|ID))?\\.?|Txn(?:\\s*ID)?|IMPS|NEFT)\\s*[:#-]?\\s*([A-Za-z0-9/]{6,})",
    )
    private val DATE = Regex(
        "\\b(\\d{4}[:\\-/]\\d{1,2}[:\\-/]\\d{1,2}(?:\\s+\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[AaPp]\\.?[Mm]\\.?)?)?|\\d{1,2}[\\-/](?:\\d{1,2}|[A-Za-z]{3,9})(?:[\\-/]\\d{2,4})?(?:\\s+\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[AaPp]\\.?[Mm]\\.?)?)?)(?![0-9A-Za-z])",
    )
    private val MERCHANT_AFTER = Regex(
        "(?i)\\b(?:to|at|towards|paid to|trf to|transfer to|info:|from:)\\s+(?:VPA\\s+)?(.+?)(?=\\s+(?:on|via|using|through|ref|upi|rrn|avl|available|bal|dated|date|by|from)\\b|\\s*\\(|[.;,](?:\\s|$)|$)",
    )

    fun parse(body: String, message: RawMessage): ParsedTransaction? {
        val amountMatch = AMOUNT.find(body) ?: return null
        val amount = TransactionParser.parseAmountPaise(amountMatch.groupValues[1].ifEmpty { amountMatch.groupValues[2] }) ?: return null
        val direction = TransactionParser.detectDirection(body) ?: return null

        val vpa = TransactionParser.VPA.find(body)?.value
        val nameMatch = MERCHANT_AFTER.findAll(body)
            .map { it.groupValues[1].trim() }
            .firstOrNull { it.isNotEmpty() && !it.matches(Regex("(?i)(?:your|my)?\\s*(?:a/c|account|card).*")) }
        val merchant = when {
            direction == Direction.DEBIT && vpa != null -> vpa
            nameMatch != null && !TransactionParser.isVpa(nameMatch) -> TransactionParser.cleanMerchant(nameMatch)
            vpa != null -> vpa
            nameMatch != null -> nameMatch
            else -> null
        }
        val ref = REF.findAll(body).map { it.groupValues[1] }.firstOrNull { it.any(Char::isDigit) && it.length >= 6 }
        val acct = ACCOUNT.find(body)?.groupValues?.get(1)?.let(TransactionParser::last4)
        val date = DATE.findAll(body)
            .mapNotNull { TransactionParser.parseDate(it.value, message.receivedAt) }
            .firstOrNull { TransactionParser.isSaneTimestamp(it, message, maxDriftDays = 7L) }

        return ParsedTransaction(
            amountPaise = amount,
            direction = direction,
            merchantDisplay = merchant,
            merchantKey = TransactionParser.merchantKey(merchant),
            instrumentType = InstrumentType.BANK,
            accountLast4 = acct,
            bankName = TransactionParser.detectBank(body, message.sender),
            referenceId = ref,
            timestamp = date ?: message.receivedAt,
            viaUpi = body.contains("UPI", true) || vpa != null,
            templateId = "generic_heuristic",
            counterpartyMasked = TransactionParser.isMaskedVpa(vpa) && merchant == vpa,
        )
    }
}
