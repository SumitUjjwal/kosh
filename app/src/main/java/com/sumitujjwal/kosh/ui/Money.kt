package com.sumitujjwal.kosh.ui

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Money {
    private val india = Locale("en", "IN")

    fun format(paise: Long, withDecimals: Boolean = paise % 100 != 0L): String {
        val nf = NumberFormat.getNumberInstance(india)
        nf.minimumFractionDigits = if (withDecimals) 2 else 0
        nf.maximumFractionDigits = if (withDecimals) 2 else 0
        return "₹" + nf.format(paise / 100.0)
    }

    fun parseToPaise(input: String): Long? {
        val cleaned = input.replace(",", "").replace("₹", "").trim()
        if (cleaned.isEmpty()) return null
        val v = cleaned.toBigDecimalOrNull() ?: return null
        if (v.signum() <= 0) return null
        return v.movePointRight(2).toLong()
    }
}

object Dates {
    /** Device default timezone, as requested for the detail view. */
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val day = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
    private val time = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val month = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    private val full = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy • h:mm a", Locale.ENGLISH)

    fun dayLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(day)
    fun timeLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(time)
    fun monthLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(month)

    /** e.g. "Mon, 28 Dec 2026 • 2:46 PM" */
    fun fullLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(full)
}
