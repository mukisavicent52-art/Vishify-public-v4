package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// Official VISHIFY UG Brand Palette
val VishifyMintGreen = Color(0xFF70F0C4)
val VishifyBrightMint = Color(0xFF45E6B0)
val VishifyTeal = Color(0xFF16BFA5)
val VishifyDeepTeal = Color(0xFF073F43)
val VishifyNavy = Color(0xFF10182D)
val VishifyDarkNavy = Color(0xFF080D1C)
val VishifyDeepPurple = Color(0xFF21143D)
val VishifyViolet = Color(0xFF8B5CF6)
val VishifyWhite = Color(0xFFFFFFFF)
val VishifySecondaryText = Color(0xFFB8C3D5)

data class VishifyPalette(
    val bgPrimary: Color,
    val bgSecondary: Color,
    val bgElevated: Color,
    val bgGlass: Color,
    val bgDeepPurple: Color,
    val glassStroke: Color,
    val glassStrokeStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val mintAccent: Color,
    val brightMint: Color,
    val tealAccent: Color,
    val deepTeal: Color,
    val onMint: Color,
    val mintContainer: Color,
    val purpleAccent: Color,
    val onPurple: Color,
    val purpleContainer: Color,
    val errorAccent: Color,
    val onErrorAccent: Color,
    val successAccent: Color,
    val warningAccent: Color
)

val DarkVishifyPalette = VishifyPalette(
    bgPrimary = VishifyDarkNavy,
    bgSecondary = VishifyNavy,
    bgElevated = Color(0xFF162038),
    bgGlass = Color(0xCC10182D),
    bgDeepPurple = VishifyDeepPurple,
    glassStroke = Color(0x3816BFA5),
    glassStrokeStrong = Color(0x6670F0C4),
    textPrimary = VishifyWhite,
    textSecondary = VishifySecondaryText,
    textMuted = Color(0xFF7D8BA5),
    mintAccent = VishifyMintGreen,
    brightMint = VishifyBrightMint,
    tealAccent = VishifyTeal,
    deepTeal = VishifyDeepTeal,
    onMint = Color(0xFF04221F),
    mintContainer = VishifyDeepTeal,
    purpleAccent = VishifyViolet,
    onPurple = Color(0xFFFFFFFF),
    purpleContainer = VishifyDeepPurple,
    errorAccent = Color(0xFFFF647C),
    onErrorAccent = Color(0xFF3A0611),
    successAccent = VishifyBrightMint,
    warningAccent = Color(0xFFFBBF24)
)

val LightVishifyPalette = VishifyPalette(
    bgPrimary = Color(0xFFEFF6F8),
    bgSecondary = Color(0xFFFFFFFF),
    bgElevated = Color(0xFFE1EEF0),
    bgGlass = Color(0xEBFFFFFF),
    bgDeepPurple = Color(0xFFECE6FB),
    glassStroke = Color(0x2E073F43),
    glassStrokeStrong = Color(0x5516BFA5),
    textPrimary = VishifyDarkNavy,
    textSecondary = Color(0xFF3A4B66),
    textMuted = Color(0xFF607089),
    mintAccent = Color(0xFF0E9B84),
    brightMint = Color(0xFF16BFA5),
    tealAccent = Color(0xFF073F43),
    deepTeal = Color(0xFF0A5B61),
    onMint = Color(0xFFFFFFFF),
    mintContainer = Color(0xFFD2F7EC),
    purpleAccent = Color(0xFF7C3AED),
    onPurple = Color(0xFFFFFFFF),
    purpleContainer = Color(0xFFEDE3FF),
    errorAccent = Color(0xFFD92D4B),
    onErrorAccent = Color(0xFFFFFFFF),
    successAccent = Color(0xFF0E9B84),
    warningAccent = Color(0xFFD97706)
)

var isDarkThemeEnabled by mutableStateOf(true)

private inline val activePalette: VishifyPalette
    get() = if (isDarkThemeEnabled) DarkVishifyPalette else LightVishifyPalette

val BgPrimary: Color get() = activePalette.bgPrimary
val BgSecondary: Color get() = activePalette.bgSecondary
val BgElevated: Color get() = activePalette.bgElevated
val BgGlass: Color get() = activePalette.bgGlass
val BgDeepPurple: Color get() = activePalette.bgDeepPurple
val GlassStroke: Color get() = activePalette.glassStroke
val GlassStrokeStrong: Color get() = activePalette.glassStrokeStrong

val TextPrimary: Color get() = activePalette.textPrimary
val TextSecondary: Color get() = activePalette.textSecondary
val TextMuted: Color get() = activePalette.textMuted

val MintAccent: Color get() = activePalette.mintAccent
val BrightMint: Color get() = activePalette.brightMint
val TealAccent: Color get() = activePalette.tealAccent
val DeepTeal: Color get() = activePalette.deepTeal
val OnMint: Color get() = activePalette.onMint
val MintContainer: Color get() = activePalette.mintContainer

val PurpleAccent: Color get() = activePalette.purpleAccent
val OnPurple: Color get() = activePalette.onPurple
val PurpleContainer: Color get() = activePalette.purpleContainer

val ErrorAccent: Color get() = activePalette.errorAccent
val OnErrorAccent: Color get() = activePalette.onErrorAccent
val SuccessAccent: Color get() = activePalette.successAccent
val WarningAccent: Color get() = activePalette.warningAccent
