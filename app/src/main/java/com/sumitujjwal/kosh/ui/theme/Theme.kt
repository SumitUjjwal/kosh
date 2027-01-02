package com.sumitujjwal.kosh.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = LightPalette.forest,
    onPrimary = LightPalette.onFill,
    secondary = LightPalette.sienna,
    onSecondary = LightPalette.onFill,
    background = LightPalette.paper,
    onBackground = LightPalette.ink,
    surface = LightPalette.paper,
    onSurface = LightPalette.ink,
    surfaceVariant = LightPalette.barTrack,
    onSurfaceVariant = LightPalette.muted,
    outline = LightPalette.hairline,
    error = LightPalette.sienna,
)

private val DarkColors = darkColorScheme(
    primary = DarkPalette.forest,
    onPrimary = DarkPalette.paper,
    secondary = DarkPalette.sienna,
    onSecondary = DarkPalette.paper,
    background = DarkPalette.paper,
    onBackground = DarkPalette.ink,
    surface = DarkPalette.paper,
    onSurface = DarkPalette.ink,
    surfaceVariant = DarkPalette.barIdle,
    onSurfaceVariant = DarkPalette.muted,
    outline = DarkPalette.hairline,
    error = DarkPalette.sienna,
)

@Composable
fun KoshTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = palette.paper.toArgb()
            window.navigationBarColor = palette.paper.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    CompositionLocalProvider(LocalKoshPalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = KoshTypography,
            content = content,
        )
    }
}
