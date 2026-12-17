package com.brand.screenrec.overlay.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPositionMathTest {

    @Test
    fun clampPosition_keepsWindowWithinScreenAndSafeMargins() {
        val negative = OverlayPositionMath.clampPosition(
            x = -120,
            y = -50,
            windowWidthPx = 150,
            windowHeightPx = 150,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            edgeMarginPx = 16,
            topSafeMarginPx = 48,
            bottomSafeMarginPx = 48
        )
        assertEquals(OverlayPoint(16, 48), negative)

        val overflow = OverlayPositionMath.clampPosition(
            x = 2000,
            y = 2600,
            windowWidthPx = 150,
            windowHeightPx = 150,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            edgeMarginPx = 16,
            topSafeMarginPx = 48,
            bottomSafeMarginPx = 48
        )
        assertEquals(OverlayPoint(1080 - 150 - 16, 2400 - 150 - 48), overflow)
    }

    @Test
    fun snapToHorizontalEdge_snapsLeftOrRightDependingOnMidpoint() {
        val leftSnap = OverlayPositionMath.snapToHorizontalEdge(
            x = 240,
            y = 500,
            windowWidthPx = 120,
            windowHeightPx = 120,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            edgeMarginPx = 12
        )
        assertEquals(12, leftSnap.x)
        assertEquals(500, leftSnap.y)

        val rightSnap = OverlayPositionMath.snapToHorizontalEdge(
            x = 700,
            y = 500,
            windowWidthPx = 120,
            windowHeightPx = 120,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            edgeMarginPx = 12
        )
        assertEquals(1080 - 120 - 12, rightSnap.x)
        assertEquals(500, rightSnap.y)
    }

    @Test
    fun normalizedFractions_roundTripAndReclampOnOrientationChange() {
        // Portrait right-edge midpoint
        val (xFrac, yFrac) = OverlayPositionMath.toNormalizedFractions(
            x = 1080 - 140 - 12,
            y = 1200,
            windowWidthPx = 140,
            windowHeightPx = 140,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            edgeMarginPx = 12,
            topSafeMarginPx = 40,
            bottomSafeMarginPx = 40
        )
        assertEquals(1.0f, xFrac, 0.01f)
        assertTrue(yFrac in 0.4f..0.6f)

        // Restore into Landscape bounds (2400 x 1080)
        val landscapePoint = OverlayPositionMath.fromNormalizedFractions(
            xFraction = xFrac,
            yFraction = yFrac,
            windowWidthPx = 140,
            windowHeightPx = 140,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            edgeMarginPx = 12,
            topSafeMarginPx = 40,
            bottomSafeMarginPx = 40
        )
        assertEquals(2400 - 140 - 12, landscapePoint.x)
        assertTrue(landscapePoint.y in 40..(1080 - 140 - 40))
    }

    @Test
    fun isInCloseZone_detectsBottomCenterHitRadiusAccurately() {
        val inside = OverlayPositionMath.isInCloseZone(
            x = 470,
            y = 2120,
            windowWidthPx = 140,
            windowHeightPx = 140,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            closeZoneCenterBottomOffsetPx = 200,
            closeZoneHitRadiusPx = 160f
        )
        assertTrue(inside)

        val outside = OverlayPositionMath.isInCloseZone(
            x = 100,
            y = 400,
            windowWidthPx = 140,
            windowHeightPx = 140,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            closeZoneCenterBottomOffsetPx = 200,
            closeZoneHitRadiusPx = 160f
        )
        assertFalse(outside)
    }
}
