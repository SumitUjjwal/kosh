package com.sumitujjwal.kosh.domain.model

/** A category as shown in pickers: either built-in or user-created. */
data class CategoryOption(
    val id: String,
    val label: String,
    val emoji: String,
    /** ARGB colour used for the swatch / dot. */
    val color: Long,
    val custom: Boolean,
)

/** Built-in + custom categories, used by pickers, insights, search and notification replies. */
class CategoryCatalog(custom: List<CategoryOption> = emptyList()) {
    val custom: List<CategoryOption> = custom
    val all: List<CategoryOption> = builtIns + custom

    /** Categories offered for spends (excludes Income). */
    val spendOptions: List<CategoryOption> = all.filter { it.id != Category.INCOME.id }

    fun byId(id: String?): CategoryOption? = id?.let { key -> all.firstOrNull { it.id == key } }

    fun label(id: String?): String = byId(id)?.let { "${it.emoji} ${it.label}" } ?: "Uncategorized"

    fun plainLabel(id: String?): String? = byId(id)?.label

    /**
     * Resolve a free-typed label (inline notification reply). Custom category names are matched
     * first (exact, case-insensitive), then built-in names and aliases.
     */
    fun resolveLabel(text: String): String? {
        val t = text.trim().lowercase()
        if (t.isEmpty()) return null
        custom.firstOrNull { it.label.lowercase() == t }?.let { return it.id }
        Category.fromLabel(text)?.let { return it.id }
        return custom.firstOrNull { it.label.lowercase().startsWith(t) }?.id
    }

    companion object {
        val palette: List<Long> = listOf(
            0xFFB85A52, 0xFFC17A3A, 0xFFA78432, 0xFF4F7F58, 0xFF3A7E7C,
            0xFF3F6F8C, 0xFF6E5684, 0xFFB05670, 0xFF8A6A58, 0xFF4E6574,
        )

        private val builtInColors: Map<Category, Long> = mapOf(
            Category.FOOD to 0xFFC17A3A,
            Category.GROCERIES to 0xFF4F7F58,
            Category.TRAVEL to 0xFF3F6F8C,
            Category.SHOPPING to 0xFFB05670,
            Category.BILLS to 0xFFA78432,
            Category.HEALTH to 0xFFB85A52,
            Category.ENTERTAINMENT to 0xFF6E5684,
            Category.PERSONAL_CARE to 0xFF3A7E7C,
            Category.RENT to 0xFF8A6A58,
            Category.EDUCATION to 0xFF4E6574,
            Category.TRANSFER to 0xFF5A6874,
            Category.INCOME to 0xFF2F6F56,
            Category.OTHER to 0xFF7A746C,
        )

        val builtIns: List<CategoryOption> = Category.entries.map {
            CategoryOption(it.id, it.label, it.emoji, builtInColors[it] ?: 0xFF7A746C, custom = false)
        }

        fun colorFor(index: Int): Long = palette[((index % palette.size) + palette.size) % palette.size]

        fun customId(name: String, now: Long): String =
            "custom_" + name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(24) + "_" + now.toString(36)

        /** Validate a new category name against existing ones. Returns an error message or null. */
        fun validateName(name: String, existing: CategoryCatalog): String? {
            val t = name.trim()
            return when {
                t.isEmpty() -> "Enter a category name"
                t.length > 30 -> "Keep it under 30 characters"
                existing.all.any { it.label.equals(t, ignoreCase = true) } -> "\"$t\" already exists"
                else -> null
            }
        }
    }
}
