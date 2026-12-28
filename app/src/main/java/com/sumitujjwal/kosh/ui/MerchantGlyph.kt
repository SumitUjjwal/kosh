package com.sumitujjwal.kosh.ui

/**
 * Picks a display letter for merchant monograms.
 * Leading punctuation such as `*` on UPI handles is ignored so `*yt8s@pty` resolves to `Y`.
 * Digit-only or fully masked names return null so the UI can fall back to a category icon.
 */
object MerchantGlyph {
    fun letter(name: String?): Char? {
        if (name.isNullOrBlank()) return null
        val trimmed = name.trim()
        val start = trimmed.indexOfFirst { it.isLetterOrDigit() }
        if (start < 0) return null
        val token = trimmed.substring(start).substringBefore('@').substringBefore(' ')
        return token.firstOrNull { it.isLetter() }?.uppercaseChar()
    }
}
