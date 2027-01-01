package com.sumitujjwal.kosh.domain.parser

import com.sumitujjwal.kosh.domain.model.ParsedTransaction

/** A skeleton learned from an unseen message format, ready to be stored as a DRAFT template. */
data class LearnedSkeleton(
    val skeleton: String,
    val regex: String,
    val fieldMap: Map<String, Int>,
)

/**
 * Offline template learner. Turns a concrete alert into a structural skeleton by replacing
 * variable fields with tokens ({AMT}, {ACCT}, {MERCHANT}, {VPA}, {REF}, {DATE}, {BAL}, {NUM})
 * and compiles that skeleton into a regex with named capture groups, so the same format can be
 * recognised the next time without hand-written rules.
 */
object TemplateLearner {

    private val AMOUNT = Regex("(?i)(?:Rs\\.?|INR|₹)\\s*[\\d,]+(?:\\.\\d{1,2})?")
    private val BALANCE = Regex("(?i)(?:Avl\\.?\\s*Bal|Avlbl\\s*Amt|Available\\s*(?:Bal(?:ance)?|Limit)|Total\\s*Bal|Bal)\\s*[:.]?\\s*(?:Rs\\.?|INR|₹)?\\s*[\\d,]+(?:\\.\\d{1,2})?(?:\\s*(?:CR|DR))?")
    private val DATE = Regex("\\b(?:\\d{4}[:\\-/]\\d{1,2}[:\\-/]\\d{1,2}(?:\\s+\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[AaPp]\\.?[Mm]\\.?)?)?|\\d{1,2}[\\-/](?:\\d{1,2}|[A-Za-z]{3,9})(?:[\\-/]\\d{2,4})?(?:\\s+\\d{1,2}:\\d{2}(?::\\d{2})?(?:\\s*[AaPp]\\.?[Mm]\\.?)?)?)(?![0-9A-Za-z])")
    private val MASKED_ACCT = Regex("\\b(?:[xX*]{2,}\\d{2,6}|\\.{2,}\\d{2,6})\\b")

    fun skeletonize(rawText: String, parsed: ParsedTransaction?): LearnedSkeleton {
        var s = TransactionParser.normalize(rawText)
        val fields = mutableListOf<String>()

        fun put(token: String, field: String) {
            fields += field
            return
        }

        // Balances first so their amounts are not mistaken for the transaction amount.
        s = BALANCE.replace(s) { "{BAL}" }
        if (parsed != null) {
            parsed.referenceId?.let { ref -> s = s.replace(ref, "{REF}") }
        }
        s = DATE.replace(s) { "{DATE}" }
        s = AMOUNT.replace(s) { "{AMT}" }
        s = MASKED_ACCT.replace(s) { "{ACCT}" }
        parsed?.accountLast4?.let { l4 ->
            s = Regex("(?i)((?:card|a/c|account)\\s+(?:ending\\s+)?)" + Regex.escape(l4) + "\\b").replace(s) { it.groupValues[1] + "{ACCT}" }
        }
        s = TransactionParser.VPA.replace(s) { "{VPA}" }
        val merchant = parsed?.merchantDisplay
        if (merchant != null && !TransactionParser.isVpa(merchant)) {
            s = s.replace(merchant, "{MERCHANT}")
        }
        s = Regex("\\b\\d{6,}\\b").replace(s) { "{NUM}" }
        s = Regex("\\b\\d{10,}\\b").replace(s) { "{NUM}" }

        // Compile skeleton to regex with ordered capture groups.
        val tokenRx = Regex("\\{(AMT|ACCT|MERCHANT|VPA|REF|DATE|BAL|NUM)\\}")
        val sb = StringBuilder("^")
        val fieldMap = linkedMapOf<String, Int>()
        var last = 0
        var group = 0
        for (m in tokenRx.findAll(s)) {
            sb.append(literalToRegex(s.substring(last, m.range.first)))
            val token = m.groupValues[1]
            val capture = when (token) {
                "AMT" -> "(?:(?:Rs\\.?|INR|₹)\\s*)?([\\d,]+(?:\\.\\d{1,2})?)"
                "ACCT" -> "([xX*.]*\\d{2,6})"
                "MERCHANT" -> "(.+?)"
                "VPA" -> "([A-Za-z0-9._*\\-]+@[A-Za-z][A-Za-z0-9.\\-]*)"
                "REF" -> "([A-Za-z0-9/]{6,})"
                "DATE" -> "(.+?)"
                "BAL" -> "(?:.*?)"
                else -> "(?:\\d+)"
            }
            if (token in setOf("AMT", "ACCT", "MERCHANT", "VPA", "REF", "DATE")) {
                group++
                val key = token.lowercase()
                if (!fieldMap.containsKey(key)) fieldMap[key] = group
            }
            sb.append(capture)
            last = m.range.last + 1
        }
        sb.append(literalToRegex(s.substring(last)))
        sb.append("$")
        @Suppress("UNUSED_VARIABLE") val unused = ::put
        return LearnedSkeleton(skeleton = s, regex = sb.toString(), fieldMap = fieldMap)
    }

    private fun literalToRegex(lit: String): String {
        if (lit.isEmpty()) return ""
        // Whitespace is flexible; everything else is escaped literally.
        return lit.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString("\\s+") { Regex.escape(it) }
            .let { core ->
                val lead = if (lit.first().isWhitespace()) "\\s+" else ""
                val trail = if (lit.length > 1 && lit.last().isWhitespace()) "\\s+" else ""
                lead + core + trail
            }
    }

    /** Try to extract fields from a message using a previously learned skeleton regex. */
    fun match(learned: LearnedSkeleton, rawText: String): Map<String, String>? {
        val m = runCatching { Regex(learned.regex, RegexOption.IGNORE_CASE).find(TransactionParser.normalize(rawText)) }.getOrNull()
            ?: return null
        return learned.fieldMap.mapNotNull { (k, idx) ->
            runCatching { m.groups[idx]?.value }.getOrNull()?.let { k to it }
        }.toMap()
    }
}
