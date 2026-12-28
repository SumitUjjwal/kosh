package com.sumitujjwal.kosh.ui.theme

enum class ThemePreference(val storage: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromStorage(value: String?): ThemePreference =
            entries.firstOrNull { it.storage == value } ?: SYSTEM
    }
}
