package com.sumitujjwal.kosh.domain.parser

import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.TemplateStatus

/**
 * A shipped parser template. [groups] maps logical field names
 * (amt, acct, merchant, vpa, ref, date) to regex group indexes.
 */
data class ParserTemplate(
    val id: String,
    val bank: String?,
    val senderPattern: String,
    val source: String,
    val regex: Regex,
    val groups: Map<String, Int>,
    val direction: Direction?,
    val instrument: InstrumentType?,
    val viaUpi: Boolean,
    val status: TemplateStatus = TemplateStatus.SHIPPED,
    val description: String = "",
) {
    val skeletonRegex: String get() = regex.pattern
    val fieldMap: String get() = groups.entries.joinToString(",") { "${it.key}=${it.value}" }
}

object ShippedTemplates {

    private const val AMT = "(?:Rs\\.?|INR|₹)\\s*([\\d,]+(?:\\.\\d{1,2})?)"
    private const val VPA = "([A-Za-z0-9._*\\-]+@[A-Za-z][A-Za-z0-9.\\-]*)"
    private const val TIME = "\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[AaPp]\\.?[Mm]\\.?)?"
    private const val DATE = "(\\d{1,2}(?:[\\-/](?:\\d{1,2}|[A-Za-z]{3,9})(?:[\\-/]\\d{2,4})?|[A-Za-z]{3,9}\\d{2,4})(?:\\s+$TIME)?|\\d{4}[:\\-/]\\d{1,2}[:\\-/]\\d{1,2}(?:\\s+$TIME)?)"

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    /** HDFC Bank RuPay Credit Card UPI SMS. */
    val hdfcCardUpiSms = ParserTemplate(
        id = "hdfc_cc_upi_sms",
        bank = "HDFC Bank",
        senderPattern = "(?i).*(HDFCBK|HDFC).*",
        source = "SMS",
        regex = rx("Txn\\s+" + AMT + "\\s+On\\s+HDFC Bank Card\\s+(\\d{4})\\s+At\\s+" + VPA + "\\s+by UPI\\s+(\\d{6,})(?:\\s+On\\s+" + DATE + ")?"),
        groups = mapOf("amt" to 1, "acct" to 2, "vpa" to 3, "ref" to 4, "date" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.CREDIT_CARD,
        viaUpi = true,
        description = "HDFC RuPay credit card UPI debit (SMS)",
    )

    /** HDFC Bank RuPay Credit Card UPI email alert. */
    val hdfcCardUpiEmail = ParserTemplate(
        id = "hdfc_cc_upi_email",
        bank = "HDFC Bank",
        senderPattern = "(?i).*hdfc.*",
        source = "NOTIFICATION",
        regex = rx(AMT + "\\s+has been debited from your (?:RuPay )?Credit Card\\s*\\(ending\\s+(\\d{4})\\)\\s+Paid to\\s+" + VPA + "\\s+Date:\\s*" + DATE + "\\s+UPI Transaction Reference Number:\\s*(\\d{6,})"),
        groups = mapOf("amt" to 1, "acct" to 2, "vpa" to 3, "date" to 4, "ref" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.CREDIT_CARD,
        viaUpi = true,
        description = "HDFC RuPay credit card UPI debit (email)",
    )

    /** slice UPI debit SMS: "Rs. 4,500 sent from a/c xx7215 on 04-Dec-26 to NAME (UPI Ref: ...)". */
    val sliceUpiSms = ParserTemplate(
        id = "slice_upi_sms",
        bank = "slice",
        senderPattern = "(?i).*slice.*",
        source = "SMS",
        regex = rx(AMT + "\\s+sent from a/c\\s+[xX*]*(\\d{4})\\s+on\\s+" + DATE + "\\s+to\\s+(.+?)\\s*\\(UPI Ref:?\\s*(\\d{6,})\\)"),
        groups = mapOf("amt" to 1, "acct" to 2, "date" to 3, "merchant" to 4, "ref" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.UPI,
        viaUpi = true,
        description = "slice account UPI debit (SMS)",
    )

    /** slice UPI debit email: "₹233.15 debited from your slice account xx7215 via UPI. Transaction date 28-Dec-26 To Dominos Pizza RRN ..." */
    val sliceUpiEmail = ParserTemplate(
        id = "slice_upi_email",
        bank = "slice",
        senderPattern = "(?i).*slice.*",
        source = "NOTIFICATION",
        regex = rx(AMT + "\\s+debited from your slice account\\s+[xX*]*(\\d{4})\\s+via UPI\\.?(?:\\s+Transaction date\\s+" + DATE + ")?\\s+To\\s+(.+?)\\s+RRN\\s*(\\d{6,})"),
        groups = mapOf("amt" to 1, "acct" to 2, "date" to 3, "merchant" to 4, "ref" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.UPI,
        viaUpi = true,
        description = "slice account UPI debit (email)",
    )

    /** Bank of Baroda UPI debit SMS: "Rs.295.00 Dr. from A/C XXXXXX1029 and Cr. to vpa Ref:...". */
    val bobUpiDebitSms = ParserTemplate(
        id = "bob_upi_debit_sms",
        bank = "Bank of Baroda",
        senderPattern = "(?i).*(BOB|BARODA).*",
        source = "SMS",
        regex = rx(AMT + "\\s+Dr\\.?\\s+from A/C\\s+[xX*.]*(\\d{4})\\s+and Cr\\.?\\s+to\\s+(\\S+?)\\.?\\s+Ref:\\s*(\\d{6,})(?:\\.\\s*AvlBal:\\s*(?:Rs\\.?)?[\\d,.]+\\s*\\(" + DATE + "\\))?"),
        groups = mapOf("amt" to 1, "acct" to 2, "vpa" to 3, "ref" to 4, "date" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.UPI,
        viaUpi = true,
        description = "Bank of Baroda UPI debit (SMS)",
    )

    /** Bank of Baroda credit SMS: "Rs.295 Credited to A/c ...1029 from:ONLINE/210412930. ..." */
    val bobCreditSms = ParserTemplate(
        id = "bob_credit_sms",
        bank = "Bank of Baroda",
        senderPattern = "(?i).*(BOB|BARODA).*",
        source = "SMS",
        regex = rx(AMT + "\\s+Credited to A/c\\s+[xX*.]*(\\d{4})\\s+from:\\s*(\\S+?)\\.(?:.*?\\(" + DATE + "\\))?"),
        groups = mapOf("amt" to 1, "acct" to 2, "ref" to 3, "date" to 4),
        direction = Direction.CREDIT,
        instrument = InstrumentType.BANK,
        viaUpi = false,
        description = "Bank of Baroda account credit (SMS)",
    )

    // ------------------------------------------------ generic shipped templates for other banks

    val iciciDebit = ParserTemplate(
        id = "icici_debit_sms",
        bank = "ICICI Bank",
        senderPattern = "(?i).*ICICI.*",
        source = "SMS",
        regex = rx("(?:ICICI Bank\\s+)?(?:Acct|A/c|Account)\\s+[xX*]*(\\d{3,4})\\s+(?:is\\s+)?debited\\s+(?:with\\s+|for\\s+)?" + AMT + "\\s+on\\s+" + DATE + "(?:\\s+(?:and|&)\\s+credited to\\s+(.+?))?\\.(?:.*?(?:UPI:|Ref\\.?\\s*(?:No\\.?)?)\\s*(\\d{6,}))?"),
        groups = mapOf("acct" to 1, "amt" to 2, "date" to 3, "merchant" to 4, "ref" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.BANK,
        viaUpi = false,
        description = "ICICI account debit",
    )

    val iciciCard = ParserTemplate(
        id = "icici_card_sms",
        bank = "ICICI Bank",
        senderPattern = "(?i).*ICICI.*",
        source = "SMS",
        regex = rx(AMT + "\\s+spent (?:on|using) ICICI Bank Card\\s+[xX*]*(\\d{4})\\s+on\\s+" + DATE + "\\s+(?:on|at)\\s+(.+?)\\.(?:\\s*Avl.*)?$"),
        groups = mapOf("amt" to 1, "acct" to 2, "date" to 3, "merchant" to 4),
        direction = Direction.DEBIT,
        instrument = InstrumentType.CREDIT_CARD,
        viaUpi = false,
        description = "ICICI credit card spend",
    )

    val sbiDebit = ParserTemplate(
        id = "sbi_debit_sms",
        bank = "SBI",
        senderPattern = "(?i).*(SBI|SBIINB).*",
        source = "SMS",
        regex = rx("(?:Dear (?:SBI )?User,?\\s+)?(?:your\\s+)?(?:A/c|A/C|account)\\s+[xX*]*(\\d{4})\\s+(?:is\\s+)?debited by\\s+(?:Rs\\.?|INR|₹)?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s+on\\s+(?:date\\s+)?" + DATE + "(?:\\s+(?:transfer to|trf to|to)\\s+(.+?)(?=\\s+(?:Ref|UPI)|\\.|$))?(?:.*?(?:Ref(?:\\s*No)?\\.?|UPI Ref)\\s*:?\\s*(\\d{6,}))?"),
        groups = mapOf("acct" to 1, "amt" to 2, "date" to 3, "merchant" to 4, "ref" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.BANK,
        viaUpi = false,
        description = "SBI account debit",
    )

    val axisDebit = ParserTemplate(
        id = "axis_debit_sms",
        bank = "Axis Bank",
        senderPattern = "(?i).*AXIS.*",
        source = "SMS",
        regex = rx(AMT + "\\s+debited\\s+(?:from\\s+)?(?:A/c|a/c)\\s+(?:no\\.\\s*)?[xX*]*(\\d{4})\\s+on\\s+" + DATE + "\\s+(?:\\d{1,2}:\\d{2}(?::\\d{2})?\\s+)?(?:to\\s+)?(.+?)(?:\\s+UPI/\\w+/(\\d{6,}))?(?:\\.|\\s|$)"),
        groups = mapOf("amt" to 1, "acct" to 2, "date" to 3, "merchant" to 4, "ref" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.BANK,
        viaUpi = false,
        description = "Axis account debit",
    )

    val axisCard = ParserTemplate(
        id = "axis_card_sms",
        bank = "Axis Bank",
        senderPattern = "(?i).*AXIS.*",
        source = "SMS",
        regex = rx("Spent\\s+(?:INR|Rs\\.?|₹)\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s+Axis Bank Card no\\.\\s+[xX*]*(\\d{4})\\s+" + DATE + "\\s+(?:\\d{1,2}:\\d{2}(?::\\d{2})?\\s+)?(.+?)(?:\\s+Avl.*)?$"),
        groups = mapOf("amt" to 1, "acct" to 2, "date" to 3, "merchant" to 4),
        direction = Direction.DEBIT,
        instrument = InstrumentType.CREDIT_CARD,
        viaUpi = false,
        description = "Axis credit card spend",
    )

    val kotakDebit = ParserTemplate(
        id = "kotak_debit_sms",
        bank = "Kotak Mahindra Bank",
        senderPattern = "(?i).*KOTAK.*",
        source = "SMS",
        regex = rx(AMT + "\\s+(?:(?:is\\s+)?debited from|from) Kotak Bank (?:A/c|AC|a/c)\\s+[xX*]*(\\d{4})\\s+to\\s+(.+?)\\s+on\\s+" + DATE + "(?:\\..*?(?:UPI Ref|Ref)\\s*:?\\s*(\\d{6,}))?"),
        groups = mapOf("amt" to 1, "acct" to 2, "merchant" to 3, "date" to 4, "ref" to 5),
        direction = Direction.DEBIT,
        instrument = InstrumentType.BANK,
        viaUpi = false,
        description = "Kotak account debit",
    )

    val all: List<ParserTemplate> = listOf(
        hdfcCardUpiSms,
        hdfcCardUpiEmail,
        sliceUpiSms,
        sliceUpiEmail,
        bobUpiDebitSms,
        bobCreditSms,
        iciciDebit,
        iciciCard,
        sbiDebit,
        axisDebit,
        axisCard,
        kotakDebit,
    )
}
