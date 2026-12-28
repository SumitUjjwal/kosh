package com.sumitujjwal.kosh.domain.parser

import com.sumitujjwal.kosh.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateLearnerTest {

    @Test
    fun learnsSkeletonFromBobDebit() {
        val msg = Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52))
        val parsed = TransactionParser.parse(msg)!!
        val s = TemplateLearner.skeletonize(Samples.BOB_DEBIT, parsed)
        println(s)
        assertTrue(s.skeleton, s.skeleton.contains("{AMT}"))
        assertTrue(s.skeleton, s.skeleton.contains("{ACCT}"))
        assertTrue(s.skeleton, s.skeleton.contains("{VPA}"))
        assertTrue(s.skeleton, s.skeleton.contains("{REF}"))
        assertTrue(s.skeleton, s.skeleton.contains("{DATE}"))
        assertTrue(s.fieldMap.containsKey("amt"))
    }

    @Test
    fun learnsMerchantNameSkeletonFromSliceSms() {
        val msg = Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4))
        val parsed = TransactionParser.parse(msg)!!
        val s = TemplateLearner.skeletonize(Samples.SLICE_SMS, parsed)
        println(s)
        assertTrue(s.skeleton, s.skeleton.contains("{MERCHANT}"))
        assertTrue(s.skeleton, s.skeleton.contains("{AMT}"))
        assertTrue(s.skeleton, s.skeleton.contains("{REF}"))
    }

    @Test
    fun learnedRegexMatchesAnotherMessageOfSameFormat() {
        val parsed = TransactionParser.parse(Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4)))!!
        val s = TemplateLearner.skeletonize(Samples.SLICE_SMS, parsed)
        val other = "Rs. 780 sent from a/c xx7215 on 10-Dec-26 to RAMESH KUMAR (UPI Ref: 670409999999). Not you? Call 08048329999 - slice"
        val fields = TemplateLearner.match(s, other)
        assertNotNull("regex=${s.regex}", fields)
        assertEquals("780", fields!!["amt"])
        assertEquals("RAMESH KUMAR", fields["merchant"])
        assertEquals("670409999999", fields["ref"])
    }

    @Test
    fun unseenFormatGoesThroughGenericParserAndIsLearnable() {
        val text = "INR 640.00 debited from your account XX5566 on 20-12-2026 to UBER INDIA. Ref 998877665544."
        val parsed = TransactionParser.parse(Samples.sms(text, Samples.at(2026, 12, 20)))!!
        assertEquals("generic_heuristic", parsed.templateId)
        val s = TemplateLearner.skeletonize(text, parsed)
        assertTrue(s.skeleton, s.skeleton.contains("{AMT}"))
        assertTrue(s.skeleton, s.skeleton.contains("{ACCT}"))
    }
}
