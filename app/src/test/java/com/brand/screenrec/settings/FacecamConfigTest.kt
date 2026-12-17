package com.brand.screenrec.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FacecamConfigTest {

    @Test
    fun `clamped keeps percentages border width and opacity in valid range`() {
        val raw = FacecamConfig(
            xPercent = -0.5f,
            yPercent = 2.0f,
            sizePercent = 0.99f,
            borderWidthDp = 24f,
            opacity = 0.05f
        ).clamped()

        assertEquals(0f, raw.xPercent, 0.0001f)
        assertEquals(1f, raw.yPercent, 0.0001f)
        assertEquals(FacecamConfig.MAX_SIZE_PERCENT, raw.sizePercent, 0.0001f)
        assertEquals(8f, raw.borderWidthDp, 0.0001f)
        assertEquals(0.25f, raw.opacity, 0.0001f)
    }

    @Test
    fun `computeBoundsPx enforces aspect ratio for square shapes vs rectangle`() {
        val squareCfg = FacecamConfig(
            shape = FacecamShape.HEXAGON,
            sizePercent = 0.25f,
            cornerSnap = FacecamCornerSnap.TOP_LEFT
        )
        val sqBounds = squareCfg.computeBoundsPx(1080f, 1920f)
        assertEquals(270f, sqBounds.widthPx, 0.5f)
        assertEquals(270f, sqBounds.heightPx, 0.5f)

        val rectCfg = squareCfg.copy(shape = FacecamShape.RECTANGLE)
        val rectBounds = rectCfg.computeBoundsPx(1080f, 1920f)
        assertEquals(270f, rectBounds.widthPx, 0.5f)
        assertEquals(202.5f, rectBounds.heightPx, 0.5f)
    }

    @Test
    fun `withSnappedCorner places facecam inside margin percentages for all four corners`() {
        val base = FacecamConfig(sizePercent = 0.20f, shape = FacecamShape.CIRCLE)
        val topLeft = base.withSnappedCorner(FacecamCornerSnap.TOP_LEFT, 1000f, 2000f)
        val bottomRight = base.withSnappedCorner(FacecamCornerSnap.BOTTOM_RIGHT, 1000f, 2000f)

        assertEquals(FacecamCornerSnap.TOP_LEFT, topLeft.cornerSnap)
        assertTrue(topLeft.xPercent < 0.1f)
        assertTrue(topLeft.yPercent < 0.1f)

        assertEquals(FacecamCornerSnap.BOTTOM_RIGHT, bottomRight.cornerSnap)
        assertTrue(bottomRight.xPercent > 0.7f)
        assertTrue(bottomRight.yPercent > 0.8f)
    }
}
