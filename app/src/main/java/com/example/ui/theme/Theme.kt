package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

private val LightColors = lightColorScheme(
    primary = LeafLightPrimary,
    onPrimary = LeafLightOnPrimary,
    primaryContainer = LeafLightSecondaryBg,
    onPrimaryContainer = LeafLightPrimary,
    secondary = LeafLightPrimary,
    onSecondary = LeafLightOnPrimary,
    secondaryContainer = LeafLightSecondaryBg,
    onSecondaryContainer = LeafLightText,
    tertiary = LeafLightPrimary,
    onTertiary = LeafLightOnPrimary,
    background = LeafLightBackground,
    onBackground = LeafLightText,
    surface = LeafLightSurface,
    onSurface = LeafLightText,
    surfaceVariant = LeafLightSecondaryBg,
    onSurfaceVariant = LeafLightTextSecondary,
    surfaceContainerLowest = LeafLightSurface,
    surfaceContainerLow = LeafLightBackground,
    surfaceContainer = LeafLightSecondaryBg,
    surfaceContainerHigh = LeafLightSurfaceHigh,
    surfaceContainerHighest = LeafLightOutline,
    outline = LeafLightOutline,
    outlineVariant = LeafLightDivider,
    error = AlertSoftRed,
    onError = Color.White,
    errorContainer = AlertSoftRedContainerLight,
    onErrorContainer = AlertSoftRed
)

private val DarkColors = darkColorScheme(
    primary = LeafDarkPrimary,
    onPrimary = LeafDarkOnPrimary,
    primaryContainer = LeafDarkSecondaryBg,
    onPrimaryContainer = LeafDarkPrimary,
    secondary = LeafDarkPrimary,
    onSecondary = LeafDarkOnPrimary,
    secondaryContainer = LeafDarkSecondaryBg,
    onSecondaryContainer = LeafDarkText,
    tertiary = LeafDarkPrimary,
    onTertiary = LeafDarkOnPrimary,
    background = LeafDarkBackground,
    onBackground = LeafDarkText,
    surface = LeafDarkSurface,
    onSurface = LeafDarkText,
    surfaceVariant = LeafDarkSecondaryBg,
    onSurfaceVariant = LeafDarkTextSecondary,
    surfaceContainerLowest = LeafDarkBackground,
    surfaceContainerLow = LeafDarkSurface,
    surfaceContainer = LeafDarkSecondaryBg,
    surfaceContainerHigh = LeafDarkSurfaceHigh,
    surfaceContainerHighest = LeafDarkOutline,
    outline = LeafDarkOutline,
    outlineVariant = LeafDarkDivider,
    error = AlertSoftRed,
    onError = Color(0xFF280C0A),
    errorContainer = AlertSoftRedContainerDark,
    onErrorContainer = AlertSoftRed
)

val SaugeShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Immutable
data class SaugeSemanticColors(
    val missed: Color,
    val missedContainer: Color,
    val skipped: Color,
    val skippedContainer: Color,
    val gradientTop: Color,
    val isDark: Boolean
)

val LocalSaugeColors = staticCompositionLocalOf {
    SaugeSemanticColors(
        missed = AlertSoftRed,
        missedContainer = AlertSoftRedContainerLight,
        skipped = LeafLightTextSecondary,
        skippedContainer = LeafLightSecondaryBg,
        gradientTop = LeafLightGradientTop,
        isDark = false
    )
}

@Composable
fun SaugeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColors else LightColors
    val semanticColors = if (darkTheme) {
        SaugeSemanticColors(
            missed = AlertSoftRed,
            missedContainer = AlertSoftRedContainerDark,
            skipped = LeafDarkTextSecondary,
            skippedContainer = LeafDarkSecondaryBg,
            gradientTop = LeafDarkGradientTop,
            isDark = true
        )
    } else {
        SaugeSemanticColors(
            missed = AlertSoftRed,
            missedContainer = AlertSoftRedContainerLight,
            skipped = LeafLightTextSecondary,
            skippedContainer = LeafLightSecondaryBg,
            gradientTop = LeafLightGradientTop,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalSaugeColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SaugeTypography,
            shapes = SaugeShapes,
            content = content
        )
    }
}
