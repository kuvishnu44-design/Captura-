package com.brand.screenrec

import androidx.compose.ui.graphics.Color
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
import com.brand.screenrec.ui.theme.DmSansFamily
import com.brand.screenrec.ui.theme.JetBrainsMonoFamily
import com.brand.screenrec.ui.theme.RecordLiveRed
import com.brand.screenrec.ui.theme.SoraFamily
import com.brand.screenrec.ui.theme.SuccessEmerald
import com.brand.screenrec.ui.theme.WarningAmber
import com.brand.screenrec.ui.theme.buildCapturaColorScheme
import com.brand.screenrec.ui.theme.buildCapturaTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemeConfigUnitTest {

    @Test
    fun `exact brand palette tokens match design spec`() {
        assertEquals(Color(0xFF07070D), BrandBackground)
        assertEquals(Color(0xFF0F0F18), BrandSurface)
        assertEquals(Color(0xFF161622), BrandCardBg)
        assertEquals(Color(0xFF262638), BrandCardBorder)
        assertEquals(Color(0xFF1E1E2E), BrandDividerColor)

        assertEquals(Color(0xFF00E5FF), BrandCyan)
        assertEquals(Color(0xFF7C4DFF), BrandViolet)
        assertEquals(Color(0xFFFF2D55), RecordLiveRed)
        assertEquals(Color(0xFF00E676), SuccessEmerald)
        assertEquals(Color(0xFFFFB300), WarningAmber)

        assertEquals(Color(0xFFF5F5FA), BrandTextPrimary)
        assertEquals(Color(0xFF9A9AB0), BrandTextSecondary)
        assertEquals(Color(0xFF55556B), BrandTextDisabled)
    }

    @Test
    fun `fixed dark color scheme and studio typography resolve cleanly`() {
        val scheme = buildCapturaColorScheme()
        assertEquals(BrandBackground, scheme.background)
        assertEquals(BrandSurface, scheme.surface)
        assertEquals(BrandCyan, scheme.primary)
        assertEquals(BrandViolet, scheme.secondary)

        val typography = buildCapturaTypography()
        assertEquals(44f, typography.displayLarge.fontSize.value, 0.01f)
        assertEquals(SoraFamily, typography.displayLarge.fontFamily)
        assertEquals(SoraFamily, typography.headlineMedium.fontFamily)
        assertEquals(DmSansFamily, typography.bodyMedium.fontFamily)
        assertEquals(SoraFamily, typography.labelLarge.fontFamily)
        assertNotEquals(SoraFamily, JetBrainsMonoFamily)
    }
}
