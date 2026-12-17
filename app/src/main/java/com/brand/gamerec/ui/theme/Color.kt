package com.brand.gamerec.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.settings.ThemeMode

// Obsidian Dark surfaces
val ObsidianBackground = Color(0xFF07090F)
val ObsidianSurface = Color(0xFF0E121D)
val ObsidianSurfaceContainerLow = Color(0xFF0B0E17)
val ObsidianSurfaceContainer = Color(0xFF121725)
val ObsidianSurfaceContainerHigh = Color(0xFF192033)
val ObsidianSurfaceContainerHighest = Color(0xFF212A42)
val ObsidianOutline = Color(0xFF2B354F)
val ObsidianOutlineVariant = Color(0xFF1D2437)

// AMOLED Black surfaces
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF050608)
val AmoledSurfaceContainerLow = Color(0xFF080A0F)
val AmoledSurfaceContainer = Color(0xFF0D1018)
val AmoledSurfaceContainerHigh = Color(0xFF141925)
val AmoledSurfaceContainerHighest = Color(0xFF1C2333)
val AmoledOutline = Color(0xFF232B3E)
val AmoledOutlineVariant = Color(0xFF161C29)

// Studio Light surfaces
val LightBackground = Color(0xFFF3F6FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF8FAFE)
val LightSurfaceContainer = Color(0xFFEDF1F9)
val LightSurfaceContainerHigh = Color(0xFFE2E8F4)
val LightSurfaceContainerHighest = Color(0xFFD7DFEE)
val LightOutline = Color(0xFFBAC5DA)
val LightOutlineVariant = Color(0xFFD7E0EF)

// Text & Semantic tokens
val DarkOnSurface = Color(0xFFF3F6FF)
val DarkOnSurfaceVariant = Color(0xFF9AA5BE)
val LightOnSurface = Color(0xFF0C111E)
val LightOnSurfaceVariant = Color(0xFF4B5670)

val RecordLiveRed = Color(0xFFFF2E55)
val SuccessEmerald = Color(0xFF10E88A)
val WarningAmber = Color(0xFFFFB800)

@Immutable
data class CapturaExtendedColors(
    val recordLive: Color,
    val success: Color,
    val warning: Color,
    val secondaryAccent: Color,
    val accentGradient: List<Color>,
    val accentGlow: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val glowHalo: Color,
    val cardBorder: Color,
    val isDark: Boolean
)

fun buildCapturaColorScheme(
    themeMode: ThemeMode,
    accentColor: Color,
    secondaryColor: Color = AccentPreset.NEON_CYBER.secondaryColor,
    systemIsDark: Boolean = true
): ColorScheme {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemIsDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED_BLACK -> true
    }
    val onAccent = if (accentColor.luminance() > 0.52f) Color(0xFF060911) else Color(0xFFFFFFFF)
    val onSecondary = if (secondaryColor.luminance() > 0.52f) Color(0xFF060911) else Color(0xFFFFFFFF)

    return if (isDark) {
        val isAmoled = themeMode == ThemeMode.AMOLED_BLACK
        val bg = if (isAmoled) AmoledBackground else ObsidianBackground
        val surface = if (isAmoled) AmoledSurface else ObsidianSurface
        val containerLow = if (isAmoled) AmoledSurfaceContainerLow else ObsidianSurfaceContainerLow
        val container = if (isAmoled) AmoledSurfaceContainer else ObsidianSurfaceContainer
        val containerHigh = if (isAmoled) AmoledSurfaceContainerHigh else ObsidianSurfaceContainerHigh
        val containerHighest = if (isAmoled) AmoledSurfaceContainerHighest else ObsidianSurfaceContainerHighest
        val outline = if (isAmoled) AmoledOutline else ObsidianOutline
        val outlineVariant = if (isAmoled) AmoledOutlineVariant else ObsidianOutlineVariant

        darkColorScheme(
            primary = accentColor,
            onPrimary = onAccent,
            primaryContainer = accentColor.copy(alpha = 0.16f),
            onPrimaryContainer = accentColor,
            secondary = secondaryColor,
            onSecondary = onSecondary,
            secondaryContainer = secondaryColor.copy(alpha = 0.16f),
            onSecondaryContainer = secondaryColor,
            tertiary = WarningAmber,
            onTertiary = Color(0xFF140E00),
            tertiaryContainer = WarningAmber.copy(alpha = 0.16f),
            onTertiaryContainer = WarningAmber,
            error = RecordLiveRed,
            onError = Color.White,
            errorContainer = RecordLiveRed.copy(alpha = 0.18f),
            onErrorContainer = Color(0xFFFFB3C0),
            background = bg,
            onBackground = DarkOnSurface,
            surface = surface,
            onSurface = DarkOnSurface,
            surfaceVariant = containerHigh,
            onSurfaceVariant = DarkOnSurfaceVariant,
            surfaceContainerLowest = bg,
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            outline = outline,
            outlineVariant = outlineVariant
        )
    } else {
        // Darken very bright neon accents slightly on light mode for crisp WCAG contrast
        val lightAccent = Color(
            red = (accentColor.red * 0.78f).coerceIn(0f, 1f),
            green = (accentColor.green * 0.78f).coerceIn(0f, 1f),
            blue = (accentColor.blue * 0.78f).coerceIn(0f, 1f),
            alpha = 1f
        )
        val lightSecondary = Color(
            red = (secondaryColor.red * 0.76f).coerceIn(0f, 1f),
            green = (secondaryColor.green * 0.76f).coerceIn(0f, 1f),
            blue = (secondaryColor.blue * 0.76f).coerceIn(0f, 1f),
            alpha = 1f
        )
        val onLightAccent = if (lightAccent.luminance() > 0.55f) Color(0xFF0A0E18) else Color.White
        val onLightSecondary = if (lightSecondary.luminance() > 0.55f) Color(0xFF0A0E18) else Color.White

        lightColorScheme(
            primary = lightAccent,
            onPrimary = onLightAccent,
            primaryContainer = lightAccent.copy(alpha = 0.14f),
            onPrimaryContainer = lightAccent,
            secondary = lightSecondary,
            onSecondary = onLightSecondary,
            secondaryContainer = lightSecondary.copy(alpha = 0.14f),
            onSecondaryContainer = lightSecondary,
            tertiary = Color(0xFFD98200),
            onTertiary = Color.White,
            error = Color(0xFFD91E43),
            onError = Color.White,
            background = LightBackground,
            onBackground = LightOnSurface,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceContainerHigh,
            onSurfaceVariant = LightOnSurfaceVariant,
            surfaceContainerLowest = LightSurface,
            surfaceContainerLow = LightSurfaceContainerLow,
            surfaceContainer = LightSurfaceContainer,
            surfaceContainerHigh = LightSurfaceContainerHigh,
            surfaceContainerHighest = LightSurfaceContainerHighest,
            outline = LightOutline,
            outlineVariant = LightOutlineVariant
        )
    }
}
