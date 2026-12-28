package com.sumitujjwal.kosh.ui

import com.sumitujjwal.kosh.domain.period.MonthSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class MonthShiftTest {
    private val current = YearMonth.of(2026, 12)
    private val november = YearMonth.of(2026, 11)
    private val october = YearMonth.of(2026, 10)

    @Test
    fun swipeMovesAcrossMonthsAndAllTime() {
        val months = listOf(november, current)
        val december = MonthSelection(current)
        assertEquals(november, shiftMonth(december, current, -1, months).month)
        assertTrue(shiftMonth(december, current, 1, months).isAllTime)
        assertEquals(current, shiftMonth(MonthSelection(null), current, -1, months).month)
        assertNull(shiftMonth(MonthSelection(null), current, 1, months).month)
        assertEquals(current, shiftMonth(MonthSelection(november), current, 1, months).month)
    }

    @Test
    fun monthChoicesKeepOnlyMonthsWithDataAndCurrent() {
        val choices = monthChoices(current, listOf(october, current, october, YearMonth.of(2027, 1)))
        assertEquals(listOf(october, current), choices)
        assertEquals(listOf(current), monthChoices(current, emptyList()))
    }

    @Test
    fun swipeSkipsEmptyMonthsOutsideTheBoundedList() {
        val months = listOf(october, current)
        assertEquals(october, shiftMonth(MonthSelection(current), current, -1, months).month)
        assertEquals(current, shiftMonth(MonthSelection(october), current, 1, months).month)
        assertEquals(october, shiftMonth(MonthSelection(october), current, -1, months).month)
        assertEquals(MonthSelection(current), boundMonthSelection(MonthSelection(november), months, current))
        assertEquals(MonthSelection(null), boundMonthSelection(MonthSelection(null), months, current))
    }
}
