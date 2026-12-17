package com.brand.screenrec

import androidx.compose.ui.graphics.Color
import com.brand.screenrec.settings.AccentPreset
import com.brand.screenrec.settings.FontChoice
import com.brand.screenrec.settings.ThemeConfig
import com.brand.screenrec.settings.ThemeMode
import com.brand.screenrec.ui.theme.AmoledBackground
import com.brand.screenrec.ui.theme.BrandBackground
import com.brand.screenrec.ui.theme.BrandCardBg
import com.brand.screenrec.ui.theme.BrandCardBorder
import com.brand.screenrec.ui.theme.BrandCyan
import com.brand.screenrec.ui.theme.BrandDividerColor
import com.brand.screenrec.ui.theme.BrandSurface
import com.brand.screenrec.ui.theme.BrandTextDisabled
import com.brand.screenrec.ui.theme.BrandTextPrimary
import com.brand.screenrec.ui.theme.BrandTextSecondary
import com.brand.screenrec.ui.theme.BrandViolet
import com.brand.screenrec.ui.theme.ChakraPetchFamily
import com.brand.screenrec.ui.theme.DmSansFamily
import com.brand.screenrec.ui.theme.JetBrainsMonoFamily
import com.brand.screenrec.ui.theme.LightBackground
import com.brand.screenrec.ui.theme.ObsidianBackground
import com.brand.screenrec.ui.theme.OrbitronFamily
import com.brand.screenrec.ui.theme.RajdhaniFamily
import com.brand.screenrec.ui.theme.RecordLiveRed
import com.brand.screenrec.ui.theme.SoraFamily
import com.brand.screenrec.ui.theme.SuccessEmerald
import com.brand.screenrec.ui.theme.WarningAmber
import com.brand.screenrec.ui.theme.buildCapturaColorScheme
import com.brand.screenrec.ui.theme.buildCapturaTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeConfigUnitTest {

    @Test
    fun `exact brand palette tokens match design spec`() {
        assertEquals(Color(0xFF07070D), BrandBackground)
        assertEquals(Color(0xFF0F0F18), BrandSurface)
        assertEquals(Color(0xFF161622), BrandCardBg)
        assertEquals(Color(0xFF262638), BrandCardBorder)
        assertEquals(Color(0xFF1E1E2E), BrandDividerColor)
        assertEquals(Color(0xFF000000), AmoledBackground)

        assertEquals(Color(0xFF00E5FF), BrandCyan)
        assertEquals(Color(0xFF7C4DFF), BrandViolet)
        assertEquals(Color(0xFFFF2D55), RecordLiveRed)
        assertEquals(Color(0xFF00E676), SuccessEmerald)
        assertEquals(Color(0xFFFFB300), WarningAmber)

        assertEquals(Color(0xFFF5F5FA), BrandTextPrimary)
        assertEquals(Color(0xFF9A9AB0), BrandTextSecondary)
        assertEquals(Color(0xFF55556B), BrandTextDisabled)

        val defaultConfig = ThemeConfig()
        assertEquals(FontChoice.SORA, defaultConfig.fontChoice)
        assertEquals(AccentPreset.NEON_CYBER, defaultConfig.accentPreset)
        assertEquals(ThemeMode.DARK, defaultConfig.themeMode)

        val defaultType = buildCapturaTypography(defaultConfig.fontChoice)
        assertEquals(SoraFamily, defaultType.headlineMedium.fontFamily)
        assertEquals(DmSansFamily, defaultType.bodyMedium.fontFamily)
        assertEquals(SoraFamily, defaultType.labelLarge.fontFamily)
    }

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
    fun `eight studio theme presets and typography choices resolve cleanly`() {
        val nonCustomPresets = AccentPreset.entries.filter { it != AccentPreset.CUSTOM }
        assertEquals(8, nonCustomPresets.size)
        assertTrue(AccentPreset.STEALTH_AMOLED.prefersAmoled)
        assertEquals(AccentPreset.NEON_CYBER, AccentPreset.fromStoredName("ELECTRIC_CYAN"))
        assertEquals(AccentPreset.TOXIC_GREEN, AccentPreset.fromStoredName("ACID_LIME"))

        val soraType = buildCapturaTypography(FontChoice.SORA)
        val orbitronType = buildCapturaTypography(FontChoice.ORBITRON)
        val chakraType = buildCapturaTypography(FontChoice.CHAKRA_PETCH)
        assertEquals(44f, soraType.displayLarge.fontSize.value, 0.01f)
        assertEquals(44f, orbitronType.displayLarge.fontSize.value, 0.01f)
        assertEquals(44f, chakraType.displayLarge.fontSize.value, 0.01f)
        assertEquals(SoraFamily, soraType.displayLarge.fontFamily)
        assertEquals(OrbitronFamily, orbitronType.displayLarge.fontFamily)
        assertEquals(ChakraPetchFamily, chakraType.displayLarge.fontFamily)
        assertNotEquals(RajdhaniFamily, JetBrainsMonoFamily)
    }
}
