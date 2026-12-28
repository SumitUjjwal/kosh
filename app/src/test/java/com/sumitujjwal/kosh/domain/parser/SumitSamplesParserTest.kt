package com.sumitujjwal.kosh.domain.parser

import com.sumitujjwal.kosh.Samples
import com.sumitujjwal.kosh.domain.categorize.Categorizer
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.TxnStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SumitSamplesParserTest {

    private fun status(p: com.sumitujjwal.kosh.domain.model.ParsedTransaction) = Categorizer.categorize(p, emptyList())

    @Test
    fun sample1_hdfcRupayCreditCardUpiSms() {
        val p = TransactionParser.parse(Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30), "VM-HDFCBK"))
        assertNotNull(p)
        p!!
        assertEquals(13_000L, p.amountPaise)
        assertEquals(Direction.DEBIT, p.direction)
        assertEquals("HDFC Bank", p.bankName)
        assertEquals(InstrumentType.CREDIT_CARD, p.instrumentType)
        assertTrue(p.viaUpi)
        assertEquals("7969", p.accountLast4)
        assertEquals("*yt8s@pty", p.merchantKey)
        assertEquals("672823678723", p.referenceId)
        assertEquals("hdfc_cc_upi_sms", p.templateId)
        assertEquals(TxnStatus.PENDING_REVIEW, status(p).status)
        val d = java.time.Instant.ofEpochMilli(p.timestamp).atZone(Samples.zone)
        assertEquals(28, d.dayOfMonth)
        assertEquals(12, d.monthValue)
    }

    @Test
    fun sample2_hdfcRupayCreditCardUpiEmail() {
        val p = TransactionParser.parse(Samples.email(null, Samples.HDFC_EMAIL, Samples.at(2026, 12, 27, 20, 0)))
        assertNotNull(p)
        p!!
        assertEquals(17_000L, p.amountPaise)
        assertEquals(Direction.DEBIT, p.direction)
        assertEquals("HDFC Bank", p.bankName)
        assertEquals(InstrumentType.CREDIT_CARD, p.instrumentType)
        assertTrue(p.viaUpi)
        assertEquals("7969", p.accountLast4)
        assertEquals("*******************6533@fbpe", p.merchantKey)
        assertEquals("672730592283", p.referenceId)
        assertEquals("hdfc_cc_upi_email", p.templateId)
        assertEquals(TxnStatus.PENDING_REVIEW, status(p).status)
    }

    @Test
    fun sample3_sliceUpiSms() {
        val p = TransactionParser.parse(Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4, 18, 0)))
        assertNotNull(p)
        p!!
        assertEquals(450_000L, p.amountPaise)
        assertEquals(Direction.DEBIT, p.direction)
        assertEquals("slice", p.bankName)
        assertEquals(InstrumentType.UPI, p.instrumentType)
        assertEquals("7215", p.accountLast4)
        assertEquals("ISHARATH BANU", p.merchantDisplay)
        assertEquals("670409143102", p.referenceId)
        assertEquals(TxnStatus.PENDING_REVIEW, status(p).status)
    }

    @Test
    fun sample4_sliceUpiEmailDominos() {
        val p = TransactionParser.parse(Samples.email(Samples.SLICE_EMAIL_TITLE, Samples.SLICE_EMAIL, Samples.at(2026, 12, 28, 1, 54)))
        assertNotNull(p)
        p!!
        assertEquals(23_315L, p.amountPaise)
        assertEquals(Direction.DEBIT, p.direction)
        assertEquals("slice", p.bankName)
        assertEquals(InstrumentType.UPI, p.instrumentType)
        assertEquals("7215", p.accountLast4)
        assertEquals("Dominos Pizza", p.merchantDisplay)
        assertEquals("672831670335", p.referenceId)
        val c = status(p)
        assertEquals(Category.FOOD.id, c.categoryId)
        assertEquals(TxnStatus.AUTO, c.status)
    }

    @Test
    fun sample5_bobUpiDebitZepto() {
        val p = TransactionParser.parse(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        assertNotNull(p)
        p!!
        assertEquals(29_500L, p.amountPaise)
        assertEquals(Direction.DEBIT, p.direction)
        assertEquals("Bank of Baroda", p.bankName)
        assertEquals(InstrumentType.UPI, p.instrumentType)
        assertEquals("1029", p.accountLast4)
        assertEquals("zeptomarketplac846299.rzp@rxairtel", p.merchantKey)
        assertEquals("125158940638", p.referenceId)
        val c = status(p)
        assertEquals(Category.GROCERIES.id, c.categoryId)
        assertEquals(TxnStatus.AUTO, c.status)
        val d = java.time.Instant.ofEpochMilli(p.timestamp).atZone(Samples.zone)
        assertEquals(26, d.dayOfMonth)
        assertEquals(12, d.hour)
    }

    @Test
    fun sample6_bobCredit() {
        val p = TransactionParser.parse(Samples.sms(Samples.BOB_CREDIT, Samples.at(2026, 8, 5, 14, 57)))
        assertNotNull(p)
        p!!
        assertEquals(29_500L, p.amountPaise)
        assertEquals(Direction.CREDIT, p.direction)
        assertEquals("Bank of Baroda", p.bankName)
        assertEquals("1029", p.accountLast4)
        assertEquals("ONLINE/210412930", p.referenceId)
    }

    @Test
    fun otpAndPromoMessagesAreIgnored() {
        assertNull(TransactionParser.parse(Samples.sms("123456 is your OTP for txn of Rs.500 at AMAZON. Do not share.", Samples.at(2026, 12, 1))))
        assertNull(TransactionParser.parse(Samples.sms("Get a pre-approved loan of Rs.5,00,000 today!", Samples.at(2026, 12, 1))))
    }

    @Test
    fun otherBankTemplatesParse() {
        val icici = TransactionParser.parse(Samples.sms("ICICI Bank Acct XX123 debited for Rs 250.00 on 12-Dec-26; SWIGGY credited. UPI:612345678901. Call 18002662 for dispute.", Samples.at(2026, 12, 12)))
        assertNotNull(icici)
        assertEquals(25_000L, icici!!.amountPaise)
        assertEquals(Direction.DEBIT, icici.direction)

        val axis = TransactionParser.parse(Samples.sms("Spent INR 899 Axis Bank Card no. XX4321 10-12-26 20:15:01 AMAZON Avl Limit: INR 50000", Samples.at(2026, 12, 10)))
        assertNotNull(axis)
        assertEquals(89_900L, axis!!.amountPaise)
        assertEquals("4321", axis.accountLast4)

        val kotak = TransactionParser.parse(Samples.sms("Sent Rs.120.00 from Kotak Bank AC X9876 to zomato@hdfcbank on 11-12-26.UPI Ref 612300001111.", Samples.at(2026, 12, 11)))
        assertNotNull(kotak)
        assertEquals(Direction.DEBIT, kotak!!.direction)

        val sbi = TransactionParser.parse(Samples.sms("Dear UPI user A/C X4321 debited by 150.0 on date 09Dec26 trf to BLINKIT Refno 612345600000. If not u? call 1800111109 -SBI", Samples.at(2026, 12, 9)))
        assertNotNull(sbi)
        assertEquals(15_000L, sbi!!.amountPaise)
    }

    @Test
    fun genericHeuristicHandlesUnseenFormat() {
        val p = TransactionParser.parse(Samples.sms("INR 640.00 debited from your account XX5566 on 20-12-2026 to UBER INDIA. Ref 998877665544. Avl Bal INR 1,200.00", Samples.at(2026, 12, 20)))
        assertNotNull(p)
        assertEquals(64_000L, p!!.amountPaise)
        assertEquals(Direction.DEBIT, p.direction)
        assertEquals("5566", p.accountLast4)
    }
}
