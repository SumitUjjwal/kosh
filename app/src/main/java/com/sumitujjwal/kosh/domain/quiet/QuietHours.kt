package com.sumitujjwal.kosh.domain.quiet

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class QuietHoursConfig(
    val enabled: Boolean = true,
    val startMinute: Int = 23 * 60,
    val endMinute: Int = 8 * 60,
)

/**
 * Quiet Hours only defer *review notifications*. Capture, parsing and saving run 24/7.
 * During quiet hours, pending-review spends are collected and surfaced in one morning summary.
 */
object QuietHours {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    fun isQuiet(epochMs: Long, config: QuietHoursConfig, zone: ZoneId = this.zone): Boolean {
        if (!config.enabled) return false
        val t = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalTime()
        val minute = t.hour * 60 + t.minute
        val s = config.startMinute
        val e = config.endMinute
        if (s == e) return false
        return if (s < e) minute in s until e else minute >= s || minute < e
    }

    /** Next moment quiet hours end (the morning summary time) strictly after [epochMs]. */
    fun nextQuietEnd(epochMs: Long, config: QuietHoursConfig, zone: ZoneId = this.zone): Long {
        val now: ZonedDateTime = Instant.ofEpochMilli(epochMs).atZone(zone)
        val end = LocalTime.of(config.endMinute / 60, config.endMinute % 60)
        var candidate = now.toLocalDate().atTime(end).atZone(zone)
        if (!candidate.isAfter(now)) candidate = candidate.plusDays(1)
        return candidate.toInstant().toEpochMilli()
    }

    /** Whether a review notification for a spend captured at [epochMs] should be deferred. */
    fun shouldDeferReview(epochMs: Long, config: QuietHoursConfig): Boolean = isQuiet(epochMs, config)
}
