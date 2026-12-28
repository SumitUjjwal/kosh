package com.sumitujjwal.kosh.domain.model

/** Built-in spending categories. Stored by [id] in the database. */
enum class Category(val id: String, val label: String, val emoji: String) {
    FOOD("food", "Food & Dining", "🍽️"),
    GROCERIES("groceries", "Groceries", "🛒"),
    TRAVEL("travel", "Travel & Transport", "🚕"),
    SHOPPING("shopping", "Shopping", "🛍️"),
    BILLS("bills", "Bills & Recharge", "🧾"),
    HEALTH("health", "Health & Medical", "💊"),
    ENTERTAINMENT("entertainment", "Entertainment", "🎬"),
    PERSONAL_CARE("personal_care", "Personal Care", "💇"),
    RENT("rent", "Rent & Housing", "🏠"),
    EDUCATION("education", "Education", "📚"),
    TRANSFER("transfer", "Transfer / Self", "🔁"),
    INCOME("income", "Income / Credit", "💰"),
    OTHER("other", "Other", "📦");

    companion object {
        fun byId(id: String?): Category? = entries.firstOrNull { it.id == id }

        /** Categories offered in quick-tag pickers (excludes income). */
        val spendCategories: List<Category> = entries.filter { it != INCOME }

        /** Resolve a free-typed label (from the inline notification reply) to a category. */
        fun fromLabel(text: String): Category? {
            val t = text.trim().lowercase()
            if (t.isEmpty()) return null
            entries.firstOrNull { it.label.lowercase() == t || it.id == t || it.name.lowercase() == t }?.let { return it }
            val aliases = mapOf(
                "food" to FOOD, "dining" to FOOD, "restaurant" to FOOD, "eat" to FOOD,
                "grocery" to GROCERIES, "groceries" to GROCERIES,
                "travel" to TRAVEL, "transport" to TRAVEL, "cab" to TRAVEL, "fuel" to TRAVEL,
                "shopping" to SHOPPING, "shop" to SHOPPING,
                "bill" to BILLS, "bills" to BILLS, "recharge" to BILLS, "utilities" to BILLS,
                "health" to HEALTH, "medical" to HEALTH, "medicine" to HEALTH,
                "entertainment" to ENTERTAINMENT, "movies" to ENTERTAINMENT,
                "salon" to PERSONAL_CARE, "personal care" to PERSONAL_CARE,
                "rent" to RENT, "education" to EDUCATION,
                "transfer" to TRANSFER, "self" to TRANSFER,
            )
            aliases[t]?.let { return it }
            return entries.firstOrNull { it.label.lowercase().startsWith(t) }
        }
    }
}
