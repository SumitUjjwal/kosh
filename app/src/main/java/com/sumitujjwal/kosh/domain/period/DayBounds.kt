package com.sumitujjwal.kosh.domain.period

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Inclusive whole-day bounds in a given time zone, used by Vault date-range reset. */
object DayBounds {
    fun startOfDay(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfDay(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

    /**
     * Material3 date pickers report UTC midnight for the civil date the user tapped.
     * Convert that stamp back to a [LocalDate] without shifting the day in local time.
     */
    fun localDateFromPickerUtc(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
}
