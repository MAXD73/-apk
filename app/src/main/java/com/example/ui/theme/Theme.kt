package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class KhaznatyExtendedColors(
    val isDark: Boolean,
    val cardBorder: Color,
    val subtleSurface: Color,
    val positive: Color,
    val negative: Color,
    val goldAccent: Color,
    val fxAccent: Color,
    val walletAccent: Color,
    val mutedText: Color,
)

private val DarkExtendedColors = KhaznatyExtendedColors(
    isDark = true,
    cardBorder = Slate800,
    subtleSurface = Slate850,
    positive = Emerald400,
    negative = Rose400,
    goldAccent = Amber400,
    fxAccent = Sky400,
    walletAccent = Teal500,
    mutedText = Slate400,
)

private val LightExtendedColors = KhaznatyExtendedColors(
    isDark = false,
    cardBorder = Slate200,
    subtleSurface = Slate100,
    positive = Emerald600,
    negative = Rose600,
    goldAccent = Amber600,
    fxAccent = Sky600,
    walletAccent = Teal500,
    mutedText = Slate500,
)

val LocalKhaznatyColors = staticCompositionLocalOf { DarkExtendedColors }

private val KhaznatyDarkColorScheme = darkColorScheme(
    primary = Emerald500,
    onPrimary = Color.White,
    primaryContainer = Emerald600.copy(alpha = 0.22f),
    onPrimaryContainer = Emerald400,
    secondary = Sky500,
    onSecondary = Color.White,
    secondaryContainer = Sky500.copy(alpha = 0.18f),
    onSecondaryContainer = Sky400,
    tertiary = Amber500,
    onTertiary = Slate950,
    tertiaryContainer = Amber500.copy(alpha = 0.18f),
    onTertiaryContainer = Amber400,
    background = Slate950,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate100,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate300,
    outline = Slate700,
    outlineVariant = Slate800,
    error = Rose500,
    onError = Color.White,
)

private val KhaznatyLightColorScheme = lightColorScheme(
    primary = Emerald600,
    onPrimary = Color.White,
    primaryContainer = Emerald100,
    onPrimaryContainer = Emerald600,
    secondary = Sky600,
    onSecondary = Color.White,
    secondaryContainer = Sky500.copy(alpha = 0.12f),
    onSecondaryContainer = Sky600,
    tertiary = Amber600,
    onTertiary = Color.White,
    tertiaryContainer = Amber500.copy(alpha = 0.15f),
    onTertiaryContainer = Amber600,
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    outline = Slate300,
    outlineVariant = Slate200,
    error = Rose600,
    onError = Color.White,
)

private val KhaznatyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun KhaznatyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) KhaznatyDarkColorScheme else KhaznatyLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalKhaznatyColors provides extendedColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KhaznatyTypography,
            shapes = KhaznatyShapes,
            content = content,
        )
    }
}
