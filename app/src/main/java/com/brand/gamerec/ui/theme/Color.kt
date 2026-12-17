package com.brand.gamerec.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.brand.gamerec.settings.ThemeMode

// Exact Dark Surfaces
val BrandBackground = Color(0xFF07070D)
val BrandSurface = Color(0xFF0F0F18)
val BrandCardBg = Color(0xFF161622)
val BrandCardBorder = Color(0xFF262638)
val BrandDividerColor = Color(0xFF1E1E2E)

// AMOLED Background
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF08080F)
val AmoledCardBg = Color(0xFF0F0F18)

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

// Light mode tokens (kept non-purple, clean high-contrast slate)
val LightBackground = Color(0xFFF4F6FB)
val LightSurface = Color(0xFFFFFFFF)
val LightCardBg = Color(0xFFFFFFFF)
val LightCardBorder = Color(0xFFD5DCEB)
val LightDividerColor = Color(0xFFE3E8F3)
val LightTextPrimary = Color(0xFF0B0D18)
val LightTextSecondary = Color(0xFF525870)
val LightTextDisabled = Color(0xFF9AA1B5)

// Compatibility aliases for existing tests
val ObsidianBackground = BrandBackground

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
    themeMode: ThemeMode,
    accentColor: Color = BrandCyan,
    secondaryColor: Color = BrandViolet,
    systemIsDark: Boolean = true
): ColorScheme {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemIsDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED_BLACK -> true
    }

    return if (isDark) {
        val isAmoled = themeMode == ThemeMode.AMOLED_BLACK
        val bg = if (isAmoled) AmoledBackground else BrandBackground
        val surf = if (isAmoled) AmoledSurface else BrandSurface
        val card = if (isAmoled) AmoledCardBg else BrandCardBg

        darkColorScheme(
            primary = accentColor,
            onPrimary = Color(0xFF05060C),
            primaryContainer = card,
            onPrimaryContainer = accentColor,
            secondary = secondaryColor,
            onSecondary = BrandTextPrimary,
            secondaryContainer = card,
            onSecondaryContainer = secondaryColor,
            tertiary = WarningAmber,
            onTertiary = Color(0xFF07070D),
            tertiaryContainer = card,
            onTertiaryContainer = WarningAmber,
            error = RecordLiveRed,
            onError = Color.White,
            errorContainer = Color(0xFF28101A),
            onErrorContainer = Color(0xFFFFB2C1),
            background = bg,
            onBackground = BrandTextPrimary,
            surface = surf,
            onSurface = BrandTextPrimary,
            surfaceVariant = card,
            onSurfaceVariant = BrandTextSecondary,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = bg,
            surfaceContainerLow = surf,
            surfaceContainer = card,
            surfaceContainerHigh = card,
            surfaceContainerHighest = BrandCardBorder,
            outline = BrandCardBorder,
            outlineVariant = BrandDividerColor
        )
    } else {
        val lightPrimary = Color(0xFF008AA8)
        val lightSecondary = Color(0xFF5D35D8)
        lightColorScheme(
            primary = lightPrimary,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE0F7FA),
            onPrimaryContainer = lightPrimary,
            secondary = lightSecondary,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFEDE7FF),
            onSecondaryContainer = lightSecondary,
            tertiary = Color(0xFFB37400),
            onTertiary = Color.White,
            error = Color(0xFFD61F45),
            onError = Color.White,
            errorContainer = Color(0xFFFFE5EB),
            onErrorContainer = Color(0xFF910E2A),
            background = LightBackground,
            onBackground = LightTextPrimary,
            surface = LightSurface,
            onSurface = LightTextPrimary,
            surfaceVariant = LightCardBg,
            onSurfaceVariant = LightTextSecondary,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = LightBackground,
            surfaceContainerLow = LightSurface,
            surfaceContainer = LightCardBg,
            surfaceContainerHigh = Color(0xFFEDF1FA),
            surfaceContainerHighest = LightCardBorder,
            outline = LightCardBorder,
            outlineVariant = LightDividerColor
        )
    }
}
