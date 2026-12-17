package com.brand.screenrec.recorder.engine

import android.media.MediaCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuxerCoordinationCoreTest {

    @Test
    fun `buffers pre-start samples and flushes in ascending pts order once audio format arrives`() {
        var nowMs = 1_000L
        val core = MuxerCoordinationCore(
            expectedAudioTrackCount = 1,
            audioFormatTimeoutMs = 2_000L,
            timeProviderMs = { nowMs }
        )

        // Video format arrives first; audio slot still waiting so muxer cannot start yet
        assertFalse(core.markVideoTrackRegistered())
        assertTrue(core.videoRegistered)

        // Pre-start samples queued out of order across tracks
        assertTrue(core.queuePreStartSample(MuxerCoordinationCore.TRACK_VIDEO, byteArrayOf(1, 2), ptsUs = 16_667L, flags = 0))
        assertTrue(core.queuePreStartSample(MuxerCoordinationCore.TRACK_AUDIO_0, byteArrayOf(3, 4), ptsUs = 10_000L, flags = 0))
        assertTrue(core.queuePreStartSample(MuxerCoordinationCore.TRACK_VIDEO, byteArrayOf(5, 6), ptsUs = 0L, flags = MediaCodec.BUFFER_FLAG_KEY_FRAME))
        assertEquals(3, core.pendingSampleCount)

        // Codec config and zero-size buffers are rejected
        assertFalse(core.queuePreStartSample(MuxerCoordinationCore.TRACK_VIDEO, byteArrayOf(9, 9), ptsUs = 0L, flags = MediaCodec.BUFFER_FLAG_CODEC_CONFIG))
        assertFalse(core.queuePreStartSample(MuxerCoordinationCore.TRACK_AUDIO_0, ByteArray(0), ptsUs = 20_000L, flags = 0))
        assertEquals(3, core.pendingSampleCount)

        // Audio format arrives within 500ms -> muxer ready to start and flush sorted samples
        nowMs = 1_500L
        assertTrue(core.markAudioTrackRegistered(0))
        assertFalse(core.audioTimedOut)

        val flushed = core.markMuxerStarted()
        assertTrue(core.started)
        assertEquals(0, core.pendingSampleCount)
        assertEquals(listOf(0L, 10_000L, 16_667L), flushed.map { it.ptsUs })
        assertEquals(listOf(MuxerCoordinationCore.TRACK_VIDEO, MuxerCoordinationCore.TRACK_AUDIO_0, MuxerCoordinationCore.TRACK_VIDEO), flushed.map { it.trackSlot })
    }

    @Test
    fun `starts muxer video-only after 2 second audio format timeout and ignores late audio`() {
        var nowMs = 5_000L
        val core = MuxerCoordinationCore(
            expectedAudioTrackCount = 1,
            audioFormatTimeoutMs = 2_000L,
            timeProviderMs = { nowMs }
        )

        assertFalse(core.markVideoTrackRegistered())
        assertTrue(core.queuePreStartSample(MuxerCoordinationCore.TRACK_VIDEO, byteArrayOf(1, 2, 3), ptsUs = 0L, flags = MediaCodec.BUFFER_FLAG_KEY_FRAME))

        // Before 2 seconds, still waiting
        nowMs = 6_500L
        assertFalse(core.checkAudioTimeoutAndShouldStart())
        assertFalse(core.audioTimedOut)

        // At 2 seconds elapsed, audio times out and muxer starts video-only
        nowMs = 7_000L
        assertTrue(core.checkAudioTimeoutAndShouldStart())
        assertTrue(core.audioTimedOut)
        assertEquals(MuxerCoordinationCore.TrackSlotState.UNAVAILABLE, core.audioStates[0])

        val flushed = core.markMuxerStarted()
        assertEquals(1, flushed.size)
        assertEquals(MuxerCoordinationCore.TRACK_VIDEO, flushed.first().trackSlot)

        // Late audio format is ignored
        assertFalse(core.markAudioTrackRegistered(0))
    }

    @Test
    fun `early stop before audio timeout forces video-only readiness so captured frames are saved`() {
        var nowMs = 2_000L
        val core = MuxerCoordinationCore(
            expectedAudioTrackCount = 1,
            audioFormatTimeoutMs = 2_000L,
            timeProviderMs = { nowMs }
        )

        assertFalse(core.markVideoTrackRegistered())
        assertTrue(core.queuePreStartSample(MuxerCoordinationCore.TRACK_VIDEO, byteArrayOf(7, 8), ptsUs = 0L, flags = MediaCodec.BUFFER_FLAG_KEY_FRAME))
        nowMs = 2_400L

        assertTrue(core.forceReadyForStopIfVideoPresent())
        val flushed = core.markMuxerStarted()
        assertEquals(1, flushed.size)
    }

    @Test
    fun `nextMonotonicPts enforces strictly increasing timestamps per track`() {
        val core = MuxerCoordinationCore(expectedAudioTrackCount = 1)
        assertEquals(0L, core.nextMonotonicPts(MuxerCoordinationCore.TRACK_VIDEO, 0L))
        assertEquals(16_000L, core.nextMonotonicPts(MuxerCoordinationCore.TRACK_VIDEO, 16_000L))
        assertEquals(16_001L, core.nextMonotonicPts(MuxerCoordinationCore.TRACK_VIDEO, 16_000L))
        assertEquals(16_002L, core.nextMonotonicPts(MuxerCoordinationCore.TRACK_VIDEO, 5_000L))

        // Audio track maintains its own independent monotonic timeline
        assertEquals(0L, core.nextMonotonicPts(MuxerCoordinationCore.TRACK_AUDIO_0, 0L))
        assertEquals(21_333L, core.nextMonotonicPts(MuxerCoordinationCore.TRACK_AUDIO_0, 21_333L))
        assertEquals(21_334L, core.nextMonotonicPts(MuxerCoordinationCore.TRACK_AUDIO_0, 10_000L))
    }
}
