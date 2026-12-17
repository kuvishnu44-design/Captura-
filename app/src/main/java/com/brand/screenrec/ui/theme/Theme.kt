package com.brand.screenrec.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.brand.screenrec.settings.ThemeConfig
import com.brand.screenrec.settings.ThemeMode

val LocalCapturaColors = staticCompositionLocalOf {
    CapturaExtendedColors(
        background = BrandBackground,
        surface = BrandSurface,
        card = BrandCardBg,
        cardBorder = BrandCardBorder,
        divider = BrandDividerColor,
        gradientStart = BrandCyan,
        gradientEnd = BrandViolet,
        primaryGradient = BrandPrimaryGradient,
        recordRed = RecordLiveRed,
        recordLive = RecordLiveRed,
        success = SuccessEmerald,
        warning = WarningAmber,
        textPrimary = BrandTextPrimary,
        textSecondary = BrandTextSecondary,
        textDisabled = BrandTextDisabled,
        secondaryAccent = BrandViolet,
        accentGradient = BrandPrimaryGradientColors,
        isDark = true
    )
}

@Composable
fun CapturaTheme(
    themeConfig: ThemeConfig = ThemeConfig(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeConfig.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED_BLACK -> true
    }

    val start = themeConfig.activeAccentColor
    val end = themeConfig.activeSecondaryColor
    val gradientColors = listOf(start, end)

    val colorScheme = buildCapturaColorScheme(
        themeMode = themeConfig.themeMode,
        accentColor = start,
        secondaryColor = end,
        systemIsDark = systemDark
    )
    val typography = buildCapturaTypography(themeConfig.fontChoice)

    val isAmoled = themeConfig.themeMode == ThemeMode.AMOLED_BLACK
    val extendedColors = CapturaExtendedColors(
        background = if (isDark) (if (isAmoled) AmoledBackground else BrandBackground) else LightBackground,
        surface = if (isDark) (if (isAmoled) AmoledSurface else BrandSurface) else LightSurface,
        card = if (isDark) (if (isAmoled) AmoledCardBg else BrandCardBg) else LightCardBg,
        cardBorder = if (isDark) BrandCardBorder else LightCardBorder,
        divider = if (isDark) BrandDividerColor else LightDividerColor,
        gradientStart = start,
        gradientEnd = end,
        primaryGradient = Brush.horizontalGradient(gradientColors),
        recordRed = RecordLiveRed,
        recordLive = RecordLiveRed,
        success = SuccessEmerald,
        warning = WarningAmber,
        textPrimary = if (isDark) BrandTextPrimary else LightTextPrimary,
        textSecondary = if (isDark) BrandTextSecondary else LightTextSecondary,
        textDisabled = if (isDark) BrandTextDisabled else LightTextDisabled,
        secondaryAccent = end,
        accentGradient = gradientColors,
        isDark = isDark
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalCapturaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = CapturaShapes,
            content = content
        )
    }
}
