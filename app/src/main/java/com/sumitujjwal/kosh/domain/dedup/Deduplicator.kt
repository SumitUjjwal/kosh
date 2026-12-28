package com.sumitujjwal.kosh.domain.dedup

import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.parser.TransactionParser
import kotlin.math.abs

/** Minimal view of a stored transaction needed for duplicate detection. */
data class DedupCandidate(
    val id: Long,
    val amountPaise: Long,
    val direction: Direction,
    val accountLast4: String?,
    val referenceId: String?,
    val timestamp: Long,
    val source: EventSource,
    val merchantDisplay: String?,
    val merchantKey: String?,
)

data class IncomingTxn(
    val amountPaise: Long,
    val direction: Direction,
    val accountLast4: String?,
    val referenceId: String?,
    val timestamp: Long,
    val source: EventSource,
    val merchantDisplay: String?,
    val merchantKey: String?,
)

/**
 * Cross-channel deduplication (SMS + email notification for the same payment).
 *
 * A duplicate is:
 *  - an exact UTR / RRN match, or
 *  - same (amountPaise, accountLast4, direction) within ±5 minutes.
 *
 * Manual entries are never treated as duplicates and never overwritten.
 */
object Deduplicator {
    const val WINDOW_MS: Long = 5 * 60 * 1000L

    fun findDuplicate(incoming: IncomingTxn, existing: List<DedupCandidate>): DedupCandidate? {
        if (incoming.source == EventSource.MANUAL) return null
        val pool = existing.filter { it.source != EventSource.MANUAL }

        val ref = normalizeRef(incoming.referenceId)
        if (ref != null) {
            pool.firstOrNull { normalizeRef(it.referenceId) == ref && it.direction == incoming.direction }?.let { return it }
        }
        return pool.firstOrNull { e ->
            e.amountPaise == incoming.amountPaise &&
                e.direction == incoming.direction &&
                sameAccount(e.accountLast4, incoming.accountLast4) &&
                abs(e.timestamp - incoming.timestamp) <= WINDOW_MS &&
                // Two different UTRs mean two different payments, even if amount/time match.
                !(ref != null && normalizeRef(e.referenceId) != null && normalizeRef(e.referenceId) != ref)
        }
    }

    private fun sameAccount(a: String?, b: String?): Boolean = a == null || b == null || a == b

    fun normalizeRef(ref: String?): String? =
        ref?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

    /** Prefer a human merchant name over a (masked) VPA when merging channels. */
    fun richerMerchant(existing: String?, incoming: String?): String? {
        if (existing.isNullOrBlank()) return incoming
        if (incoming.isNullOrBlank()) return existing
        val existingIsVpa = TransactionParser.isVpa(existing)
        val incomingIsVpa = TransactionParser.isVpa(incoming)
        return when {
            existingIsVpa && !incomingIsVpa -> incoming
            !existingIsVpa && incomingIsVpa -> existing
            existing.contains('*') && !incoming.contains('*') -> incoming
            else -> existing
        }
    }

    fun richerKey(existing: String?, incoming: String?): String? {
        if (existing.isNullOrBlank()) return incoming
        if (incoming.isNullOrBlank()) return existing
        // Keep a VPA key when available: it is the stable identifier for learned rules.
        val existingVpa = existing.contains('@')
        val incomingVpa = incoming.contains('@')
        return if (!existingVpa && incomingVpa) incoming else existing
    }
}

/** Links refunds / credits back to the original debit. */
object RefundMatcher {
    const val WINDOW_MS: Long = 30L * 24 * 60 * 60 * 1000L

    fun findOriginalDebit(credit: IncomingTxn, debits: List<DedupCandidate>): DedupCandidate? {
        if (credit.direction != Direction.CREDIT) return null
        return debits
            .filter {
                it.direction == Direction.DEBIT &&
                    it.amountPaise == credit.amountPaise &&
                    it.timestamp <= credit.timestamp + Deduplicator.WINDOW_MS &&
                    credit.timestamp - it.timestamp <= WINDOW_MS &&
                    (credit.accountLast4 == null || it.accountLast4 == null || it.accountLast4 == credit.accountLast4)
            }
            .maxByOrNull { it.timestamp }
    }
}
