package com.sumitujjwal.kosh.domain.categorize

import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.ParsedTransaction
import com.sumitujjwal.kosh.domain.model.TxnStatus
import com.sumitujjwal.kosh.domain.parser.TransactionParser

/** A learned merchant rule (Tier 1). */
data class MerchantRule(
    val pattern: String,
    val categoryId: String,
    val displayName: String? = null,
)

data class Categorization(
    val categoryId: String?,
    val status: TxnStatus,
    val tier: Int,
    val displayName: String? = null,
)

/**
 * 3-tier offline categorizer:
 *  Tier 1 — learned merchant_rules (exact VPA / normalized merchant key, then contains).
 *  Tier 2 — built-in Indian merchant & local-shop keyword dictionary.
 *  Tier 3 — uncategorized → PENDING_REVIEW (unknown / masked VPAs, personal names).
 */
object Categorizer {

    fun categorize(p: ParsedTransaction, rules: List<MerchantRule>): Categorization {
        if (p.direction == Direction.CREDIT) {
            return Categorization(Category.INCOME.id, TxnStatus.AUTO, tier = 0)
        }
        val keys = listOfNotNull(p.merchantKey, p.merchantDisplay?.let(TransactionParser::merchantKey))
            .map(::normalize).distinct()

        // Tier 1
        for (rule in rules) {
            val rp = normalize(rule.pattern)
            if (rp.isEmpty()) continue
            if (keys.any { it == rp }) {
                return Categorization(rule.categoryId, TxnStatus.AUTO, 1, rule.displayName)
            }
        }
        for (rule in rules) {
            val rp = normalize(rule.pattern)
            if (rp.length >= 4 && keys.any { it.contains(rp) }) {
                return Categorization(rule.categoryId, TxnStatus.AUTO, 1, rule.displayName)
            }
        }

        // Tier 2 — skip fully masked VPAs; nothing meaningful to match.
        if (!p.counterpartyMasked || keys.any { k -> k.replace("*", "").substringBefore("@").any(Char::isLetter) }) {
            for (key in keys) {
                MerchantDictionary.lookup(key)?.let { (cat, name) ->
                    return Categorization(cat.id, TxnStatus.AUTO, 2, name)
                }
            }
        }

        // Tier 3
        return Categorization(null, TxnStatus.PENDING_REVIEW, 3)
    }

    fun normalize(s: String): String = s.trim().lowercase().replace(Regex("\\s+"), " ")
}

object MerchantDictionary {

    /** keyword → category. Keywords are matched against the normalized merchant key / VPA. */
    private val entries: List<Triple<String, Category, String?>> = listOf(
        // Food & dining
        t("dominos", Category.FOOD, "Domino's"), t("domino", Category.FOOD, "Domino's"),
        t("swiggy", Category.FOOD, "Swiggy"), t("zomato", Category.FOOD, "Zomato"),
        t("eatsure", Category.FOOD), t("mcdonald", Category.FOOD, "McDonald's"), t("kfc", Category.FOOD, "KFC"),
        t("starbucks", Category.FOOD), t("cafe", Category.FOOD), t("coffee", Category.FOOD),
        t("restaurant", Category.FOOD), t("biryani", Category.FOOD), t("pizza", Category.FOOD),
        t("burger", Category.FOOD), t("bakery", Category.FOOD), t("chai", Category.FOOD),
        t("tea", Category.FOOD), t("dhaba", Category.FOOD), t("kitchen", Category.FOOD),
        t("hotel", Category.FOOD), t("tiffin", Category.FOOD), t("juice", Category.FOOD),
        t("sweets", Category.FOOD), t("barbeque", Category.FOOD), t("eatclub", Category.FOOD),
        // Groceries
        t("zepto", Category.GROCERIES, "Zepto"), t("blinkit", Category.GROCERIES, "Blinkit"),
        t("grofers", Category.GROCERIES, "Blinkit"), t("instamart", Category.GROCERIES, "Swiggy Instamart"),
        t("bigbasket", Category.GROCERIES, "BigBasket"), t("bbnow", Category.GROCERIES, "BigBasket"),
        t("dmart", Category.GROCERIES, "DMart"), t("jiomart", Category.GROCERIES, "JioMart"),
        t("kirana", Category.GROCERIES), t("supermarket", Category.GROCERIES), t("grocery", Category.GROCERIES),
        t("provision", Category.GROCERIES), t("general store", Category.GROCERIES), t("vegetables", Category.GROCERIES),
        t("fruits", Category.GROCERIES), t("dairy", Category.GROCERIES), t("milk", Category.GROCERIES),
        t("licious", Category.GROCERIES), t("countrydelight", Category.GROCERIES),
        // Travel
        t("uber", Category.TRAVEL, "Uber"), t("ola", Category.TRAVEL, "Ola"), t("rapido", Category.TRAVEL, "Rapido"),
        t("namma metro", Category.TRAVEL, "Namma Metro"), t("bmrcl", Category.TRAVEL, "Namma Metro"),
        t("metro", Category.TRAVEL), t("irctc", Category.TRAVEL, "IRCTC"), t("redbus", Category.TRAVEL),
        t("makemytrip", Category.TRAVEL), t("ixigo", Category.TRAVEL), t("indigo", Category.TRAVEL),
        t("petrol", Category.TRAVEL), t("fuel", Category.TRAVEL), t("hpcl", Category.TRAVEL),
        t("bpcl", Category.TRAVEL), t("indianoil", Category.TRAVEL), t("fastag", Category.TRAVEL),
        t("parking", Category.TRAVEL), t("auto", Category.TRAVEL),
        // Shopping
        t("amazon", Category.SHOPPING, "Amazon"), t("flipkart", Category.SHOPPING, "Flipkart"),
        t("myntra", Category.SHOPPING, "Myntra"), t("ajio", Category.SHOPPING), t("meesho", Category.SHOPPING),
        t("nykaa", Category.SHOPPING), t("decathlon", Category.SHOPPING), t("croma", Category.SHOPPING),
        t("reliance retail", Category.SHOPPING), t("lifestyle", Category.SHOPPING),
        // Bills & recharges
        t("jio", Category.BILLS, "Jio"), t("airtel", Category.BILLS, "Airtel"), t("vodafone", Category.BILLS, "Vi"),
        t("bescom", Category.BILLS, "BESCOM"), t("electricity", Category.BILLS), t("recharge", Category.BILLS),
        t("broadband", Category.BILLS), t("actfibernet", Category.BILLS), t("gas", Category.BILLS),
        t("billdesk", Category.BILLS), t("tataplay", Category.BILLS),
        // Health
        t("medical", Category.HEALTH), t("pharma", Category.HEALTH), t("pharmacy", Category.HEALTH),
        t("apollo", Category.HEALTH, "Apollo"), t("1mg", Category.HEALTH), t("medplus", Category.HEALTH),
        t("hospital", Category.HEALTH), t("clinic", Category.HEALTH), t("diagnostic", Category.HEALTH),
        t("netmeds", Category.HEALTH), t("practo", Category.HEALTH),
        // Entertainment
        t("netflix", Category.ENTERTAINMENT), t("spotify", Category.ENTERTAINMENT), t("hotstar", Category.ENTERTAINMENT),
        t("bookmyshow", Category.ENTERTAINMENT), t("pvr", Category.ENTERTAINMENT), t("inox", Category.ENTERTAINMENT),
        t("youtube", Category.ENTERTAINMENT),
        // Personal care
        t("salon", Category.PERSONAL_CARE), t("barber", Category.PERSONAL_CARE), t("spa", Category.PERSONAL_CARE),
        t("unisex", Category.PERSONAL_CARE),
        // Housing / education
        t("rent", Category.RENT), t("nobroker", Category.RENT),
        t("school", Category.EDUCATION), t("tuition", Category.EDUCATION), t("udemy", Category.EDUCATION),
        t("coursera", Category.EDUCATION),
    )

    private fun t(k: String, c: Category, name: String? = null) = Triple(k, c, name)

    /**
     * Payment-aggregator handles where the VPA prefix carries the merchant
     * (e.g. `zeptomarketplac846299.rzp@rxairtel`, `...`@paytm`). The PSP suffix itself
     * (`@rxairtel`, `@ybl`) must never be treated as the merchant.
     */
    fun merchantPart(key: String): String {
        val k = key.lowercase()
        return if (k.contains("@")) k.substringBefore("@") else k
    }

    fun lookup(key: String): Pair<Category, String?>? {
        val part = merchantPart(key)
        if (part.isBlank()) return null
        val compact = part.replace(Regex("[^a-z0-9 ]"), "")
        for ((kw, cat, name) in entries) {
            val hit = if (kw.length <= 3) {
                Regex("\\b" + Regex.escape(kw) + "\\b").containsMatchIn(part)
            } else {
                part.contains(kw) || compact.contains(kw.replace(" ", ""))
            }
            if (hit) return cat to name
        }
        return null
    }
}
