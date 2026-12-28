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
            0xFFE57373, 0xFFFFB74D, 0xFFFFF176, 0xFF81C784, 0xFF4DD0E1,
            0xFF64B5F6, 0xFF9575CD, 0xFFF06292, 0xFFA1887F, 0xFF90A4AE,
        )

        private val builtInColors: Map<Category, Long> = mapOf(
            Category.FOOD to 0xFFFFB74D,
            Category.GROCERIES to 0xFF81C784,
            Category.TRAVEL to 0xFF64B5F6,
            Category.SHOPPING to 0xFFF06292,
            Category.BILLS to 0xFFFFF176,
            Category.HEALTH to 0xFFE57373,
            Category.ENTERTAINMENT to 0xFF9575CD,
            Category.PERSONAL_CARE to 0xFF4DD0E1,
            Category.RENT to 0xFFA1887F,
            Category.EDUCATION to 0xFF90A4AE,
            Category.TRANSFER to 0xFF78909C,
            Category.INCOME to 0xFF66BB6A,
            Category.OTHER to 0xFFB0BEC5,
        )

        val builtIns: List<CategoryOption> = Category.entries.map {
            CategoryOption(it.id, it.label, it.emoji, builtInColors[it] ?: 0xFFB0BEC5, custom = false)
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
