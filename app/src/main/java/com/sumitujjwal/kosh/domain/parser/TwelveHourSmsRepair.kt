package com.sumitujjwal.kosh.domain.parser

import kotlin.math.abs

/**
 * One-time correction for SMS timestamps stored as a 12-hour clock without AM/PM.
 * A stamp of `08:32:25` for an evening payment was saved as 08:32, about 12 hours
 * away from the SMS [receivedAt].
 */
object TwelveHourSmsRepair {
    const val TWELVE_HOURS_MS = 12L * 60 * 60 * 1000
    /** Stored time must sit this close to exactly 12 hours from the SMS arrival. */
    const val SLACK_MS = 3L * 60 * 1000

    /**
     * If [stored] is within [SLACK_MS] of exactly 12 hours from [receivedAt], return
     * [stored] shifted by 12 hours toward [receivedAt]. Otherwise return null.
     */
    fun correctedTimestamp(stored: Long, receivedAt: Long, slackMs: Long = SLACK_MS): Long? {
        val delta = abs(stored - receivedAt)
        if (abs(delta - TWELVE_HOURS_MS) > slackMs) return null
        val plus = stored + TWELVE_HOURS_MS
        val minus = stored - TWELVE_HOURS_MS
        val chosen = if (abs(plus - receivedAt) <= abs(minus - receivedAt)) plus else minus
        if (abs(chosen - receivedAt) >= abs(stored - receivedAt)) return null
        return chosen
    }
}
