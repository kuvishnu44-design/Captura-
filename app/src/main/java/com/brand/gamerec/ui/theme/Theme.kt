package com.brand.gamerec.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.settings.ThemeConfig
import com.brand.gamerec.settings.ThemeMode

val LocalCapturaColors = staticCompositionLocalOf {
    CapturaExtendedColors(
        recordLive = RecordLiveRed,
        success = SuccessEmerald,
        warning = WarningAmber,
        secondaryAccent = AccentPreset.NEON_CYBER.secondaryColor,
        accentGradient = listOf(AccentPreset.NEON_CYBER.color, AccentPreset.NEON_CYBER.secondaryColor),
        accentGlow = ObsidianSurfaceContainerHigh,
        glassSurface = ObsidianSurfaceContainer.copy(alpha = 0.72f),
        glassBorder = ObsidianOutline,
        glowHalo = AccentPreset.NEON_CYBER.color.copy(alpha = 0.25f),
        cardBorder = ObsidianOutline,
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
    val accent = themeConfig.activeAccentColor
    val secondary = themeConfig.activeSecondaryColor
    val colorScheme = buildCapturaColorScheme(
        themeMode = themeConfig.themeMode,
        accentColor = accent,
        secondaryColor = secondary,
        systemIsDark = systemDark
    )
    val typography = buildCapturaTypography(themeConfig.fontChoice)

    val extendedColors = CapturaExtendedColors(
        recordLive = RecordLiveRed,
        success = SuccessEmerald,
        warning = WarningAmber,
        secondaryAccent = colorScheme.secondary,
        accentGradient = listOf(colorScheme.primary, colorScheme.secondary),
        accentGlow = colorScheme.primary.copy(alpha = 0.24f),
        glassSurface = if (isDark) {
            colorScheme.surfaceContainer.copy(alpha = 0.76f)
        } else {
            colorScheme.surface.copy(alpha = 0.86f)
        },
        glassBorder = colorScheme.primary.copy(alpha = if (isDark) 0.34f else 0.24f),
        glowHalo = colorScheme.primary.copy(alpha = if (isDark) 0.32f else 0.18f),
        cardBorder = colorScheme.outlineVariant,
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
