package com.brand.screenrec.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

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
    content: @Composable () -> Unit
) {
    val colorScheme = buildCapturaColorScheme()
    val typography = buildCapturaTypography()

    val extendedColors = CapturaExtendedColors(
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

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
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
