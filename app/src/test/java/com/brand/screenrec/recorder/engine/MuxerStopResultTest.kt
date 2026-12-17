package com.brand.screenrec.recorder.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuxerStopResultTest {

    @Test
    fun `hasFrames is false when muxer never started or zero video samples recorded`() {
        val unstartedZero = MediaMuxerCoordinator.MuxerStopResult(
            wasStarted = false,
            videoSampleCount = 0L
        )
        val startedZero = MediaMuxerCoordinator.MuxerStopResult(
            wasStarted = true,
            videoSampleCount = 0L
        )
        val unstartedNonZero = MediaMuxerCoordinator.MuxerStopResult(
            wasStarted = false,
            videoSampleCount = 5L
        )

        assertFalse(unstartedZero.hasFrames)
        assertFalse(startedZero.hasFrames)
        assertFalse(unstartedNonZero.hasFrames)
    }

    @Test
    fun `hasFrames is true when muxer started and captured video frames`() {
        val valid = MediaMuxerCoordinator.MuxerStopResult(
            wasStarted = true,
            videoSampleCount = 120L
        )
        assertTrue(valid.hasFrames)
    }
}
