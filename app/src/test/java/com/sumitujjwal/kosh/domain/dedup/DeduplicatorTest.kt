package com.sumitujjwal.kosh.domain.dedup

import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.EventSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DeduplicatorTest {
    private val t0 = 1_798_000_000_000L

    private fun cand(
        id: Long,
        amount: Long = 23_315,
        acct: String? = "7215",
        ref: String? = "672831670335",
        ts: Long = t0,
        source: EventSource = EventSource.SMS,
        merchant: String? = "dominos@upi",
        dir: Direction = Direction.DEBIT,
    ) = DedupCandidate(id, amount, dir, acct, ref, ts, source, merchant, merchant)

    private fun inc(
        amount: Long = 23_315,
        acct: String? = "7215",
        ref: String? = "672831670335",
        ts: Long = t0,
        source: EventSource = EventSource.NOTIFICATION,
        merchant: String? = "Dominos Pizza",
        dir: Direction = Direction.DEBIT,
    ) = IncomingTxn(amount, dir, acct, ref, ts, source, merchant, merchant)

    @Test
    fun sameUtrAcrossSmsAndEmailIsDuplicate() {
        assertNotNull(Deduplicator.findDuplicate(inc(ts = t0 + 3 * 60 * 60 * 1000), listOf(cand(1))))
    }

    @Test
    fun sameAmountAccountDirectionWithinFiveMinutesIsDuplicate() {
        assertNotNull(Deduplicator.findDuplicate(inc(ref = null, ts = t0 + 4 * 60 * 1000), listOf(cand(1, ref = null))))
    }

    @Test
    fun outsideFiveMinutesWithoutUtrIsNotDuplicate() {
        assertNull(Deduplicator.findDuplicate(inc(ref = null, ts = t0 + 6 * 60 * 1000), listOf(cand(1, ref = null))))
    }

    @Test
    fun differentUtrsAreDistinctPayments() {
        assertNull(Deduplicator.findDuplicate(inc(ref = "111111111111", ts = t0 + 60_000), listOf(cand(1))))
    }

    @Test
    fun manualEntriesAreNeverDeduplicated() {
        assertNull(Deduplicator.findDuplicate(inc(source = EventSource.MANUAL), listOf(cand(1))))
        assertNull(Deduplicator.findDuplicate(inc(), listOf(cand(1, source = EventSource.MANUAL))))
    }

    @Test
    fun richerMerchantNameWinsOverMaskedVpa() {
        assertEquals("Dominos Pizza", Deduplicator.richerMerchant("*yt8s@pty", "Dominos Pizza"))
        assertEquals("Dominos Pizza", Deduplicator.richerMerchant("Dominos Pizza", "*******************6533@fbpe"))
        assertEquals("Zepto", Deduplicator.richerMerchant(null, "Zepto"))
    }
}
