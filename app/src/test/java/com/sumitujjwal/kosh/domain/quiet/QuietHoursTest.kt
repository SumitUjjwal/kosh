package com.sumitujjwal.kosh.domain.quiet

import com.sumitujjwal.kosh.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class QuietHoursTest {
    private val cfg = QuietHoursConfig()

    @Test
    fun defaultWindowIs23To08() {
        assertTrue(QuietHours.isQuiet(Samples.at(2026, 12, 28, 23, 30), cfg))
        assertTrue(QuietHours.isQuiet(Samples.at(2026, 12, 28, 2, 0), cfg))
        assertTrue(QuietHours.isQuiet(Samples.at(2026, 12, 28, 7, 59), cfg))
        assertFalse(QuietHours.isQuiet(Samples.at(2026, 12, 28, 8, 0), cfg))
        assertFalse(QuietHours.isQuiet(Samples.at(2026, 12, 28, 14, 0), cfg))
        assertFalse(QuietHours.isQuiet(Samples.at(2026, 12, 28, 22, 59), cfg))
        assertTrue(QuietHours.isQuiet(Samples.at(2026, 12, 28, 23, 0), cfg))
    }

    @Test
    fun disabledNeverQuiet() {
        assertFalse(QuietHours.shouldDeferReview(Samples.at(2026, 12, 28, 3, 0), cfg.copy(enabled = false)))
    }

    @Test
    fun daytimeWindowSupported() {
        val c = QuietHoursConfig(true, 13 * 60, 15 * 60)
        assertTrue(QuietHours.isQuiet(Samples.at(2026, 12, 28, 14, 0), c))
        assertFalse(QuietHours.isQuiet(Samples.at(2026, 12, 28, 16, 0), c))
    }

    @Test
    fun morningSummaryIsNextEightAm() {
        val late = QuietHours.nextQuietEnd(Samples.at(2026, 12, 28, 23, 30), cfg)
        assertEquals(Samples.at(2026, 12, 29, 8, 0), late)
        val early = QuietHours.nextQuietEnd(Samples.at(2026, 12, 28, 2, 0), cfg)
        assertEquals(Samples.at(2026, 12, 28, 8, 0), early)
        assertTrue(Instant.ofEpochMilli(late).isAfter(Instant.ofEpochMilli(Samples.at(2026, 12, 28, 23, 30))))
    }
}
