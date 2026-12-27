package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IBillDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = AmberInk,
    primaryContainer = AmberDeep,
    onPrimaryContainer = AmberBright,
    secondary = TextSecondary,
    onSecondary = Obsidian,
    secondaryContainer = GraphiteSurface,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldMatch,
    onTertiary = Obsidian,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldMatch,
    background = Obsidian,
    onBackground = TextPrimary,
    surface = Obsidian,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Obsidian,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = GraphiteSurface,
    surfaceContainerHighest = SlateElevated,
    outline = OutlineStrong,
    outlineVariant = OutlineSubtle,
    error = CoralError,
    onError = Obsidian,
    errorContainer = CoralErrorContainer,
    onErrorContainer = CoralError,
)

private val IBillShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun IBillLottoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IBillDarkColorScheme,
        typography = IBillTypography,
        shapes = IBillShapes,
        content = content
    )
}
