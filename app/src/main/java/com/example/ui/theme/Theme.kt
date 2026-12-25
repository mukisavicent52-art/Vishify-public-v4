package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

import androidx.compose.ui.graphics.Brush

private val VishifyDarkColorScheme = darkColorScheme(
    primary = DarkVishifyPalette.mintAccent,
    onPrimary = DarkVishifyPalette.onMint,
    primaryContainer = DarkVishifyPalette.mintContainer,
    onPrimaryContainer = DarkVishifyPalette.mintAccent,
    secondary = DarkVishifyPalette.purpleAccent,
    onSecondary = DarkVishifyPalette.onPurple,
    secondaryContainer = DarkVishifyPalette.purpleContainer,
    onSecondaryContainer = DarkVishifyPalette.purpleAccent,
    tertiary = DarkVishifyPalette.tealAccent,
    onTertiary = DarkVishifyPalette.onMint,
    tertiaryContainer = DarkVishifyPalette.deepTeal,
    onTertiaryContainer = DarkVishifyPalette.mintAccent,
    background = DarkVishifyPalette.bgPrimary,
    onBackground = DarkVishifyPalette.textPrimary,
    surface = DarkVishifyPalette.bgSecondary,
    onSurface = DarkVishifyPalette.textPrimary,
    surfaceVariant = DarkVishifyPalette.bgElevated,
    onSurfaceVariant = DarkVishifyPalette.textSecondary,
    outline = DarkVishifyPalette.glassStroke,
    outlineVariant = DarkVishifyPalette.glassStrokeStrong,
    error = DarkVishifyPalette.errorAccent,
    onError = DarkVishifyPalette.onErrorAccent
)

private val VishifyLightColorScheme = lightColorScheme(
    primary = LightVishifyPalette.mintAccent,
    onPrimary = LightVishifyPalette.onMint,
    primaryContainer = LightVishifyPalette.mintContainer,
    onPrimaryContainer = LightVishifyPalette.mintAccent,
    secondary = LightVishifyPalette.purpleAccent,
    onSecondary = LightVishifyPalette.onPurple,
    secondaryContainer = LightVishifyPalette.purpleContainer,
    onSecondaryContainer = LightVishifyPalette.purpleAccent,
    tertiary = LightVishifyPalette.tealAccent,
    onTertiary = LightVishifyPalette.onMint,
    tertiaryContainer = LightVishifyPalette.mintContainer,
    onTertiaryContainer = LightVishifyPalette.tealAccent,
    background = LightVishifyPalette.bgPrimary,
    onBackground = LightVishifyPalette.textPrimary,
    surface = LightVishifyPalette.bgSecondary,
    onSurface = LightVishifyPalette.textPrimary,
    surfaceVariant = LightVishifyPalette.bgElevated,
    onSurfaceVariant = LightVishifyPalette.textSecondary,
    outline = LightVishifyPalette.glassStroke,
    outlineVariant = LightVishifyPalette.glassStrokeStrong,
    error = LightVishifyPalette.errorAccent,
    onError = LightVishifyPalette.onErrorAccent
)

object VishifyGradients {
    fun primaryAction(): Brush = Brush.horizontalGradient(
        colors = listOf(MintAccent, BrightMint, TealAccent)
    )

    fun accentGlow(): Brush = Brush.horizontalGradient(
        colors = listOf(MintAccent, TealAccent, PurpleAccent)
    )

    fun glassCard(): Brush = Brush.verticalGradient(
        colors = listOf(
            BgSecondary.copy(alpha = 0.88f),
            BgDeepPurple.copy(alpha = if (isDarkThemeEnabled) 0.56f else 0.42f)
        )
    )

    fun cardBorder(): Brush = Brush.linearGradient(
        colors = listOf(
            TealAccent.copy(alpha = 0.45f),
            PurpleAccent.copy(alpha = 0.25f),
            MintAccent.copy(alpha = 0.30f)
        )
    )

    fun sliderTrack(): Brush = Brush.horizontalGradient(
        colors = listOf(MintAccent, BrightMint, TealAccent)
    )
}

val VishifyShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VishifyTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    if (isDarkThemeEnabled != darkTheme) {
        isDarkThemeEnabled = darkTheme
    }
    MaterialTheme(
        colorScheme = if (darkTheme) VishifyDarkColorScheme else VishifyLightColorScheme,
        typography = VishifyTypography,
        shapes = VishifyShapes,
        content = content
    )
}

