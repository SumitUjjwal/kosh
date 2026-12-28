package com.sumitujjwal.kosh.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val KoshGold = Color(0xFFE8B44A)
val KoshTeal = Color(0xFF3DD6C3)
val KoshInk = Color(0xFF0E1116)
val KoshSurface = Color(0xFF161B22)
val KoshCard = Color(0xFF1E252E)

private val DarkColors = darkColorScheme(
    primary = KoshGold,
    onPrimary = Color(0xFF1A1200),
    secondary = KoshTeal,
    onSecondary = Color(0xFF00201C),
    background = KoshInk,
    onBackground = Color(0xFFE6E8EB),
    surface = KoshSurface,
    onSurface = Color(0xFFE6E8EB),
    surfaceVariant = KoshCard,
    onSurfaceVariant = Color(0xFFB8C0CA),
    error = Color(0xFFFF7A7A),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF8A5A00),
    secondary = Color(0xFF00796B),
)

@Composable
fun KoshTheme(darkTheme: Boolean = true || isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
