package com.sumitujjwal.kosh.ui

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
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

    fun rupees(paise: Long): String {
        val nf = NumberFormat.getNumberInstance(india)
        nf.minimumFractionDigits = 0
        nf.maximumFractionDigits = 0
        return nf.format(paise / 100)
    }

    fun paisePart(paise: Long): String = ".%02d".format(paise % 100)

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
    private val pulseDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val detail = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    private val binDay = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

    fun dayLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(day)
    fun timeLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(time)
    fun monthLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(month)

    /** e.g. "Mon, 28 Dec 2026 • 2:46 PM" */
    fun fullLabel(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(full)

    /** e.g. "Mon, 28 Dec 2026 · 1:54 AM" */
    fun detailWhen(ms: Long): String {
        val z = Instant.ofEpochMilli(ms).atZone(zone)
        return z.format(detail) + " · " + z.format(time)
    }

    fun binWhen(ms: Long): String {
        val z = Instant.ofEpochMilli(ms).atZone(zone)
        return z.format(binDay) + " · " + z.format(time)
    }

    fun pulseDayHeader(ms: Long, now: Long = System.currentTimeMillis()): String {
        val date = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val stamp = Instant.ofEpochMilli(ms).atZone(zone).format(pulseDay)
        return when (date) {
            today -> "Today · $stamp"
            today.minusDays(1) -> "Yesterday · $stamp"
            else -> stamp
        }
    }

    fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
}

fun shortCategoryLabel(label: String?): String = when (label) {
    "Food & Dining" -> "Food"
    "Travel & Transport" -> "Travel"
    "Bills & Recharge" -> "Bills"
    "Health & Medical" -> "Health"
    "Rent & Housing" -> "Rent"
    "Income / Credit" -> "Income"
    "Transfer / Self" -> "Transfer"
    null, "" -> "Uncategorized"
    else -> label
}

fun clockLabel(minuteOfDay: Int): String {
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    val suffix = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return "%d:%02d %s".format(h12, m, suffix)
}
