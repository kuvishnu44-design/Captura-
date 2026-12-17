package com.brand.screenrec.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Exact Dark Surfaces
val BrandBackground = Color(0xFF07070D)
val BrandSurface = Color(0xFF0F0F18)
val BrandCardBg = Color(0xFF161622)
val BrandCardBorder = Color(0xFF262638)
val BrandDividerColor = Color(0xFF1E1E2E)

// Signature Primary Gradient & Status Colors
val BrandCyan = Color(0xFF00E5FF)
val BrandViolet = Color(0xFF7C4DFF)
val BrandPrimaryGradientColors = listOf(BrandCyan, BrandViolet)
val BrandPrimaryGradient = Brush.horizontalGradient(BrandPrimaryGradientColors)

val RecordLiveRed = Color(0xFFFF2D55)
val SuccessEmerald = Color(0xFF00E676)
val WarningAmber = Color(0xFFFFB300)

// Text Tokens
val BrandTextPrimary = Color(0xFFF5F5FA)
val BrandTextSecondary = Color(0xFF9A9AB0)
val BrandTextDisabled = Color(0xFF55556B)

@Immutable
data class CapturaExtendedColors(
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardBorder: Color,
    val divider: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val primaryGradient: Brush,
    val recordRed: Color,
    val recordLive: Color,
    val success: Color,
    val warning: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val secondaryAccent: Color,
    val accentGradient: List<Color>,
    val isDark: Boolean
)

fun buildCapturaColorScheme(
    accentColor: Color = BrandCyan,
    secondaryColor: Color = BrandViolet
): ColorScheme {
    return darkColorScheme(
        primary = accentColor,
        onPrimary = Color(0xFF05060C),
        primaryContainer = BrandCardBg,
        onPrimaryContainer = accentColor,
        secondary = secondaryColor,
        onSecondary = BrandTextPrimary,
        secondaryContainer = BrandCardBg,
        onSecondaryContainer = secondaryColor,
        tertiary = WarningAmber,
        onTertiary = Color(0xFF07070D),
        tertiaryContainer = BrandCardBg,
        onTertiaryContainer = WarningAmber,
        error = RecordLiveRed,
        onError = Color.White,
        errorContainer = Color(0xFF28101A),
        onErrorContainer = Color(0xFFFFB2C1),
        background = BrandBackground,
        onBackground = BrandTextPrimary,
        surface = BrandSurface,
        onSurface = BrandTextPrimary,
        surfaceVariant = BrandCardBg,
        onSurfaceVariant = BrandTextSecondary,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = BrandBackground,
        surfaceContainerLow = BrandSurface,
        surfaceContainer = BrandCardBg,
        surfaceContainerHigh = BrandCardBg,
        surfaceContainerHighest = BrandCardBorder,
        outline = BrandCardBorder,
        outlineVariant = BrandDividerColor
    )
}
