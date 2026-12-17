package com.brand.screenrec.recorder.trim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrimMathTest {

    @Test
    fun clampTrimRange_handlesZeroDuration() {
        val range = TrimMath.clampTrimRange(startMs = 200L, endMs = 900L, durationMs = 0L)
        assertEquals(TrimRange(0L, 0L), range)
    }

    @Test
    fun clampTrimRange_enforcesBoundsAndMinDuration() {
        val range = TrimMath.clampTrimRange(
            startMs = -300L,
            endMs = 150L,
            durationMs = 10_000L,
            minDurationMs = 500L
        )
        assertEquals(0L, range.startMs)
        assertEquals(500L, range.endMs)
    }

    @Test
    fun clampTrimRange_clampsStartNearDurationEnd() {
        val range = TrimMath.clampTrimRange(
            startMs = 9_900L,
            endMs = 12_000L,
            durationMs = 10_000L,
            minDurationMs = 500L
        )
        assertEquals(9_500L, range.startMs)
        assertEquals(10_000L, range.endMs)
    }

    @Test
    fun findNearestKeyframeMs_prefersPrecedingWhenRequested() {
        val keyframes = listOf(0L, 2_000L, 4_000L, 6_000L)
        assertEquals(2_000L, TrimMath.findNearestKeyframeMs(3_800L, keyframes, preferPreceding = true))
        assertEquals(0L, TrimMath.findNearestKeyframeMs(500L, keyframes, preferPreceding = true))
    }

    @Test
    fun findNearestKeyframeMs_picksClosestWhenPreferPrecedingFalse() {
        val keyframes = listOf(0L, 2_000L, 4_000L, 6_000L)
        assertEquals(4_000L, TrimMath.findNearestKeyframeMs(3_600L, keyframes, preferPreceding = false))
    }

    @Test
    fun findNearestKeyframeMs_handlesEmptyList() {
        assertEquals(1_250L, TrimMath.findNearestKeyframeMs(1_250L, emptyList()))
        assertEquals(0L, TrimMath.findNearestKeyframeMs(-50L, emptyList()))
    }

    @Test
    fun snapRangeToKeyframes_snapsStartAndPreservesMinDuration() {
        val keyframes = listOf(0L, 2_000L, 4_000L, 6_000L, 8_000L)
        val snapped = TrimMath.snapRangeToKeyframes(
            startMs = 3_400L,
            endMs = 7_500L,
            keyframePositionsMs = keyframes,
            durationMs = 10_000L,
            minDurationMs = 500L
        )
        assertEquals(2_000L, snapped.startMs)
        assertEquals(7_500L, snapped.endMs)
        assertTrue(snapped.durationMs >= 500L)
    }

    @Test
    fun computeZoomWindow_fullDurationAtOneX() {
        val window = TrimMath.computeZoomWindow(focusMs = 4_000L, durationMs = 20_000L, zoomFactor = 1f)
        assertEquals(ZoomWindow(0L, 20_000L), window)
    }

    @Test
    fun computeZoomWindow_centersAndClampsAtEdges() {
        val mid = TrimMath.computeZoomWindow(focusMs = 10_000L, durationMs = 20_000L, zoomFactor = 4f)
        assertEquals(7_500L, mid.startMs)
        assertEquals(12_500L, mid.endMs)

        val leftEdge = TrimMath.computeZoomWindow(focusMs = 500L, durationMs = 20_000L, zoomFactor = 4f)
        assertEquals(0L, leftEdge.startMs)
        assertEquals(5_000L, leftEdge.endMs)

        val rightEdge = TrimMath.computeZoomWindow(focusMs = 19_800L, durationMs = 20_000L, zoomFactor = 4f)
        assertEquals(15_000L, rightEdge.startMs)
        assertEquals(20_000L, rightEdge.endMs)
    }
}
