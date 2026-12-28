package com.sumitujjwal.kosh.domain.period

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Month selection for Pulse / Insights. `null` month means All Time. */
data class MonthSelection(val month: YearMonth?) {
    val isAllTime: Boolean get() = month == null
}

object Periods {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val label = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

    fun currentMonth(now: Long = System.currentTimeMillis(), zone: ZoneId = this.zone): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(now).atZone(zone))

    fun monthOf(timestamp: Long, zone: ZoneId = this.zone): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(timestamp).atZone(zone))

    fun inSelection(timestamp: Long, selection: MonthSelection, zone: ZoneId = this.zone): Boolean =
        selection.month == null || monthOf(timestamp, zone) == selection.month

    fun <T> filter(items: List<T>, selection: MonthSelection, timestamp: (T) -> Long): List<T> =
        if (selection.isAllTime) items else items.filter { inSelection(timestamp(it), selection) }

    fun label(selection: MonthSelection): String = selection.month?.format(label) ?: "All time"

    /** Next month, capped at [current] so the user cannot page into the future. */
    fun next(month: YearMonth, current: YearMonth): YearMonth =
        month.plusMonths(1).let { if (it.isAfter(current)) current else it }

    fun previous(month: YearMonth): YearMonth = month.minusMonths(1)

    fun canGoNext(month: YearMonth, current: YearMonth): Boolean = month.isBefore(current)
}
