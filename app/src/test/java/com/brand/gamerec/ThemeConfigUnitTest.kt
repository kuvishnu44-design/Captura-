package com.brand.gamerec

import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.settings.FontChoice
import com.brand.gamerec.settings.ThemeConfig
import com.brand.gamerec.settings.ThemeMode
import com.brand.gamerec.ui.theme.AmoledBackground
import com.brand.gamerec.ui.theme.LightBackground
import com.brand.gamerec.ui.theme.ObsidianBackground
import com.brand.gamerec.ui.theme.buildCapturaColorScheme
import com.brand.gamerec.ui.theme.buildCapturaTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeConfigUnitTest {

    @Test
    fun `amoled mode uses pure black background`() {
        val scheme = buildCapturaColorScheme(
            themeMode = ThemeMode.AMOLED_BLACK,
            accentColor = AccentPreset.NEON_CYBER.color
        )
        assertEquals(AmoledBackground, scheme.background)
    }

    @Test
    fun `obsidian dark mode uses obsidian background`() {
        val scheme = buildCapturaColorScheme(
            themeMode = ThemeMode.DARK,
            accentColor = AccentPreset.TOXIC_GREEN.color
        )
        assertEquals(ObsidianBackground, scheme.background)
    }

    @Test
    fun `light mode uses light background`() {
        val scheme = buildCapturaColorScheme(
            themeMode = ThemeMode.LIGHT,
            accentColor = AccentPreset.PURPLE_HAZE.color
        )
        assertEquals(LightBackground, scheme.background)
    }

    @Test
    fun `system mode follows dark and light system flags`() {
        val darkSystem = buildCapturaColorScheme(
            themeMode = ThemeMode.SYSTEM,
            accentColor = AccentPreset.ICE_BLUE.color,
            systemIsDark = true
        )
        val lightSystem = buildCapturaColorScheme(
            themeMode = ThemeMode.SYSTEM,
            accentColor = AccentPreset.ICE_BLUE.color,
            systemIsDark = false
        )
        assertEquals(ObsidianBackground, darkSystem.background)
        assertEquals(LightBackground, lightSystem.background)
    }

    @Test
    fun `custom dual accent hex overrides primary and secondary preset colors`() {
        val customPrimary = 0xFFFF00AA
        val customSecondary = 0xFF00E5FF
        val config = ThemeConfig(
            themeMode = ThemeMode.DARK,
            accentPreset = AccentPreset.CUSTOM,
            customAccentHex = customPrimary,
            customSecondaryHex = customSecondary,
            fontChoice = FontChoice.ORBITRON
        )
        assertEquals(customPrimary, config.activeAccentColor.value.toLong() ushr 32)
        assertEquals(customSecondary, config.activeSecondaryColor.value.toLong() ushr 32)
    }

    @Test
    fun `eight studio theme presets and gaming typography choices resolve cleanly`() {
        val nonCustomPresets = AccentPreset.entries.filter { it != AccentPreset.CUSTOM }
        assertEquals(8, nonCustomPresets.size)
        assertTrue(AccentPreset.STEALTH_AMOLED.prefersAmoled)
        assertEquals(AccentPreset.NEON_CYBER, AccentPreset.fromStoredName("ELECTRIC_CYAN"))
        assertEquals(AccentPreset.TOXIC_GREEN, AccentPreset.fromStoredName("ACID_LIME"))

        val orbitronType = buildCapturaTypography(FontChoice.ORBITRON)
        val chakraType = buildCapturaTypography(FontChoice.CHAKRA_PETCH)
        assertEquals(44f, orbitronType.displayLarge.fontSize.value, 0.01f)
        assertEquals(44f, chakraType.displayLarge.fontSize.value, 0.01f)
        assertEquals(com.brand.gamerec.ui.theme.OrbitronFamily, orbitronType.displayLarge.fontFamily)
        assertEquals(com.brand.gamerec.ui.theme.ChakraPetchFamily, chakraType.displayLarge.fontFamily)
    }
}
