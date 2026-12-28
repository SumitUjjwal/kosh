package com.sumitujjwal.kosh.domain.bin

/** Recycle Bin retention rules: soft-deleted transactions are kept 30 days, then purged. */
object RecycleBin {
    const val RETENTION_DAYS = 30
    const val RETENTION_MS = RETENTION_DAYS * 24L * 60 * 60 * 1000
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun cutoff(now: Long): Long = now - RETENTION_MS

    fun isExpired(deletedAt: Long, now: Long): Boolean = deletedAt < cutoff(now)

    /** Whole days left before permanent deletion (rounded up, minimum 0). */
    fun daysLeft(deletedAt: Long, now: Long): Int {
        val remaining = deletedAt + RETENTION_MS - now
        if (remaining <= 0) return 0
        return ((remaining + DAY_MS - 1) / DAY_MS).toInt()
    }

    fun expiryLabel(deletedAt: Long, now: Long): String {
        val d = daysLeft(deletedAt, now)
        return when (d) {
            0 -> "Expires today"
            1 -> "Expires in 1 day"
            else -> "Expires in $d days"
        }
    }
}

/** User-configurable SMS backfill window. */
object BackfillDays {
    const val MIN = 7
    const val MAX = 90
    const val DEFAULT = 30
    val presets = listOf(7, 14, 30, 60, 90)

    fun clamp(days: Int): Int = days.coerceIn(MIN, MAX)
}
