package com.sumitujjwal.kosh.domain.search

import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import java.math.BigDecimal

/** Fields of a transaction that search looks at. */
data class SearchableTxn(
    val merchantDisplay: String?,
    val merchantKey: String?,
    val categoryId: String?,
    val bankName: String?,
    val accountLast4: String?,
    val referenceId: String?,
    val note: String?,
    val amountPaise: Long,
)

/** Case-insensitive transaction search across merchant, VPA, category, bank, account, UTR, note and amount. */
object TransactionSearch {

    fun matches(t: SearchableTxn, query: String, catalog: CategoryCatalog): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        val tokens = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val haystack = buildList {
            t.merchantDisplay?.let(::add)
            t.merchantKey?.let(::add)
            catalog.plainLabel(t.categoryId)?.let(::add)
            t.categoryId?.let(::add)
            t.bankName?.let(::add)
            t.accountLast4?.let { add(it); add("••$it") }
            t.referenceId?.let(::add)
            t.note?.let(::add)
        }.joinToString(" ").lowercase()
        return tokens.all { tok -> haystack.contains(tok) || amountMatches(t.amountPaise, tok) }
    }

    /** "295" matches ₹295.00 and ₹295.50; "295.5" matches ₹295.50; "4,500" matches ₹4,500. */
    fun amountMatches(amountPaise: Long, token: String): Boolean {
        val cleaned = token.replace(",", "").replace("₹", "").removePrefix("rs").removePrefix("rs.")
        if (cleaned.isEmpty() || !cleaned.all { it.isDigit() || it == '.' }) return false
        val rupees = BigDecimal(amountPaise).movePointLeft(2)
        val plain = rupees.stripTrailingZeros().toPlainString()
        val fixed = rupees.toPlainString()
        return if (cleaned.contains('.')) {
            fixed.startsWith(cleaned) || plain.startsWith(cleaned)
        } else {
            rupees.toBigInteger().toString().startsWith(cleaned) || plain.startsWith(cleaned)
        }
    }

    fun <T> filter(items: List<T>, query: String, catalog: CategoryCatalog, toSearchable: (T) -> SearchableTxn): List<T> =
        if (query.isBlank()) items else items.filter { matches(toSearchable(it), query, catalog) }
}
