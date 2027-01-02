package com.sumitujjwal.kosh.domain.model

import com.sumitujjwal.kosh.domain.parser.TransactionParser

/** Placeholder merchant labels that must never become auto-tag rule keys. */
object MerchantNames {
    private val placeholders = setOf("na", "n/a", "unknown", "upi")

    fun isGenericPlaceholder(raw: String?): Boolean {
        val normalized = raw?.trim()?.lowercase()?.replace(Regex("\\s+"), " ").orEmpty()
        return normalized.isEmpty() || normalized in placeholders
    }

    fun canLearnRule(display: String?, key: String?): Boolean {
        if (isGenericPlaceholder(display)) return false
        val pattern = key?.trim()?.takeIf { it.isNotEmpty() } ?: TransactionParser.merchantKey(display)
        return !pattern.isNullOrBlank() && !isGenericPlaceholder(pattern)
    }
}
