package com.sumitujjwal.kosh.domain.parser

import com.sumitujjwal.kosh.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class TwelveHourDateParserTest {

    private fun atSec(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0): Long =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(Samples.zone).toInstant().toEpochMilli()

    private fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(Samples.zone)

    private val bobEveningDebit =
        "Rs.160.00 Dr. from A/C XXXXXX1029 and Cr. to q197631997@ybl. Ref:736721467374. AvlBal:Rs33.42(2027:01:01 08:32:25). Not you? Call 18005700/5000-BOB"

    @Test
    fun bobDebitStampWithoutAmPm_receivedEvening_storesPm() {
        val received = atSec(2027, 1, 1, 20, 32)
        val p = TransactionParser.parse(Samples.sms(bobEveningDebit, received, "VM-BOBSMS"))
        assertNotNull(p)
        val d = local(p!!.timestamp)
        assertEquals(2027, d.year)
        assertEquals(1, d.monthValue)
        assertEquals(1, d.dayOfMonth)
        assertEquals(20, d.hour)
        assertEquals(32, d.minute)
        assertEquals(25, d.second)
        assertEquals("736721467374", p.referenceId)
        assertEquals("bob_upi_debit_sms", p.templateId)
    }

    @Test
    fun bobDebitStampWithoutAmPm_receivedMorning_storesAm() {
        val received = atSec(2027, 1, 1, 8, 33)
        val p = TransactionParser.parse(Samples.sms(bobEveningDebit, received, "VM-BOBSMS"))
        assertNotNull(p)
        val d = local(p!!.timestamp)
        assertEquals(8, d.hour)
        assertEquals(32, d.minute)
        assertEquals(25, d.second)
    }

    @Test
    fun existingBobSampleNoonStamp_stays125159() {
        val p = TransactionParser.parse(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        assertNotNull(p)
        val d = local(p!!.timestamp)
        assertEquals(2026, d.year)
        assertEquals(12, d.monthValue)
        assertEquals(26, d.dayOfMonth)
        assertEquals(12, d.hour)
        assertEquals(51, d.minute)
        assertEquals(59, d.second)
    }

    @Test
    fun explicitPmAndAmFormsConvertTo24Hour() {
        val pm = TransactionParser.parseDate("01-01-2027 08:32 PM", atSec(2027, 1, 1, 20, 32))
        assertNotNull(pm)
        val pmDt = local(pm!!)
        assertEquals(20, pmDt.hour)
        assertEquals(32, pmDt.minute)

        val pmDots = TransactionParser.parseDate("01-01-2027 08:32 p.m.", atSec(2027, 1, 1, 20, 32))
        assertNotNull(pmDots)
        assertEquals(20, local(pmDots!!).hour)

        val am = TransactionParser.parseDate("01-01-2027 12:05 AM", atSec(2027, 1, 1, 0, 6))
        assertNotNull(am)
        val amDt = local(am!!)
        assertEquals(0, amDt.hour)
        assertEquals(5, amDt.minute)

        val amDots = TransactionParser.parseDate("01-01-2027 12:05 a.m.", atSec(2027, 1, 1, 0, 6))
        assertNotNull(amDots)
        assertEquals(0, local(amDots!!).hour)
        assertEquals(5, local(amDots).minute)

        val bobPm =
            "Rs.160.00 Dr. from A/C XXXXXX1029 and Cr. to q197631997@ybl. Ref:736721467374. AvlBal:Rs33.42(2027:01:01 08:32:25 PM). Not you? Call 18005700/5000-BOB"
        val parsed = TransactionParser.parse(Samples.sms(bobPm, atSec(2027, 1, 1, 20, 32), "VM-BOBSMS"))
        assertNotNull(parsed)
        val d = local(parsed!!.timestamp)
        assertEquals(20, d.hour)
        assertEquals(32, d.minute)
        assertEquals(25, d.second)
    }

    @Test
    fun twentyFourHourStampStays145651() {
        val parsed = TransactionParser.parseDate("05-08-2026 14:56:51", Samples.at(2026, 8, 5, 14, 57))
        assertNotNull(parsed)
        val d = local(parsed!!)
        assertEquals(14, d.hour)
        assertEquals(56, d.minute)
        assertEquals(51, d.second)

        val bob = TransactionParser.parse(Samples.sms(Samples.BOB_CREDIT, Samples.at(2026, 8, 5, 14, 57)))
        assertNotNull(bob)
        val bobDt = local(bob!!.timestamp)
        assertEquals(14, bobDt.hour)
        assertEquals(56, bobDt.minute)
        assertEquals(51, bobDt.second)
    }

    @Test
    fun genericHeuristicCapturesExplicitAmPm() {
        val text = "INR 160.00 debited from your account XX1029 on 01-01-2027 08:32 PM to UBER INDIA. Ref 736721467374."
        val p = TransactionParser.parse(Samples.sms(text, atSec(2027, 1, 1, 20, 33)))
        assertNotNull(p)
        val d = local(p!!.timestamp)
        assertEquals(20, d.hour)
        assertEquals(32, d.minute)
    }

    @Test
    fun twelveHourRepairShiftsTowardReceivedTime() {
        val stored = atSec(2027, 1, 1, 8, 32, 25)
        val received = atSec(2027, 1, 1, 20, 32)
        val corrected = TwelveHourSmsRepair.correctedTimestamp(stored, received)
        assertNotNull(corrected)
        val d = local(corrected!!)
        assertEquals(20, d.hour)
        assertEquals(32, d.minute)
        assertEquals(25, d.second)
    }

    @Test
    fun twelveHourRepairLeavesMorningSmsAlone() {
        val stored = atSec(2027, 1, 1, 8, 32, 25)
        val received = atSec(2027, 1, 1, 8, 33)
        assertEquals(null, TwelveHourSmsRepair.correctedTimestamp(stored, received))
    }
}
