package com.sumitujjwal.kosh.ui

import com.sumitujjwal.kosh.domain.period.MonthSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class MonthShiftTest {
    private val current = YearMonth.of(2026, 12)

    @Test
    fun swipeMovesAcrossMonthsAndAllTime() {
        val december = MonthSelection(current)
        assertEquals(YearMonth.of(2026, 11), shiftMonth(december, current, -1).month)
        assertTrue(shiftMonth(december, current, 1).isAllTime)
        assertEquals(current, shiftMonth(MonthSelection(null), current, -1).month)
        assertNull(shiftMonth(MonthSelection(null), current, 1).month)
        assertEquals(current, shiftMonth(MonthSelection(YearMonth.of(2026, 11)), current, 1).month)
    }
}
