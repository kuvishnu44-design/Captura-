package com.brand.gamerec.recorder.editor

import com.brand.gamerec.settings.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorModelsTest {

    private fun sampleProject(
        speed: Float = 1.0f,
        durationMs: Long = 10_000L
    ): EditorProject = EditorProject(
        recordingId = 42L,
        segments = listOf(
            EditorSegment(
                id = "seg-1",
                uri = "content://media/external/video/media/42",
                label = "Match Highlight",
                sourceDurationMs = durationMs,
                trimStartMs = 0L,
                trimEndMs = durationMs
            )
        ),
        speed = speed
    )

    @Test
    fun `effectiveDurationMs scales accurately with trim and playback speed`() {
        val twoSecondTrimmed = EditorProject(
            recordingId = 1L,
            segments = listOf(
                EditorSegment(
                    id = "s1",
                    uri = "content://video/1",
                    label = "Clip 1",
                    sourceDurationMs = 12_000L,
                    trimStartMs = 2_000L,
                    trimEndMs = 8_000L
                ),
                EditorSegment(
                    id = "s2",
                    uri = "content://video/2",
                    label = "Clip 2",
                    sourceDurationMs = 4_000L,
                    trimStartMs = 0L,
                    trimEndMs = 2_000L
                )
            ),
            speed = 2.0f
        )

        assertEquals(8_000L, twoSecondTrimmed.rawTotalDurationMs)
        assertEquals(4_000L, twoSecondTrimmed.effectiveDurationMs)

        val slowMo = twoSecondTrimmed.copy(speed = 0.25f)
        assertEquals(32_000L, slowMo.effectiveDurationMs)
    }

    @Test
    fun `editor project json round trip preserves all overlays filters crop and music`() {
        val original = sampleProject(speed = 1.5f).copy(
            crop = CropConfig(
                preset = CropAspectPreset.RATIO_9_16,
                leftFraction = 0.2f,
                topFraction = 0.0f,
                rightFraction = 0.8f,
                bottomFraction = 1.0f
            ),
            rotationDegrees = 90,
            flipHorizontal = true,
            flipVertical = false,
            internalVolume = 1.4f,
            micVolume = 0.6f,
            muted = false,
            textOverlays = listOf(
                EditorTextOverlay(
                    id = "txt-1",
                    text = "CLUTCH 1v4",
                    colorHex = 0xFF00F0FF,
                    xFraction = 0.35f,
                    yFraction = 0.18f,
                    scale = 1.3f,
                    hasPillBackground = true
                )
            ),
            stickers = listOf(
                EditorStickerOverlay(
                    id = "stk-1",
                    emoji = "🔥",
                    xFraction = 0.7f,
                    yFraction = 0.65f,
                    scale = 1.5f
                )
            ),
            filter = ColorFilterConfig(brightness = 0.15f, contrast = 0.2f, saturation = 0.4f),
            fadeInMs = 800,
            fadeOutMs = 1200,
            musicUri = "content://media/external/audio/media/99",
            musicLabel = "Synthwave.mp3",
            musicVolume = 0.45f
        )

        val json = original.toJson()
        val decoded = EditorProject.fromJson(json).getOrNull()

        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `undo redo history pushes restores clears redo on branch and caps depth`() {
        val history = EditorUndoRedoHistory(maxDepth = 3)
        val p0 = sampleProject(speed = 1.0f)
        val p1 = p0.copy(rotationDegrees = 90)
        val p2 = p1.copy(flipHorizontal = true)
        val p3 = p2.copy(muted = true)
        val p4 = p3.copy(speed = 2.0f)

        history.pushState(p0)
        history.pushState(p1)
        history.pushState(p2)
        history.pushState(p3) // Evicts p0 because maxDepth = 3

        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        val u1 = history.undo(p4)
        assertEquals(p3, u1)
        assertTrue(history.canRedo)

        val u2 = history.undo(u1!!)
        assertEquals(p2, u2)

        val r1 = history.redo(u2!!)
        assertEquals(p3, r1)

        // New edit clears redo stack
        val branched = r1!!.copy(fadeInMs = 500)
        history.pushState(r1)
        assertFalse(history.canRedo)
        assertNull(history.redo(branched))

        // Only 3 items max kept before clearing (p1, p2, p3)
        assertEquals(p3, history.undo(branched))
        assertEquals(p2, history.undo(p3))
        assertEquals(p1, history.undo(p2))
        assertNull(history.undo(p1))
    }

    @Test
    fun `export presets produce valid resolutions fps codecs and estimated file size`() {
        val social = ExportConfig.fromPreset(
            preset = ExportPreset.SOCIAL_1080P30,
            sourceWidth = 1080,
            sourceHeight = 2400,
            sourceFps = 60,
            sourceBitrateBps = 20_000_000,
            sourceCodecLabel = "H.264"
        )
        assertEquals(ExportResolution.P1080, social.resolution)
        assertEquals(30, social.fps)
        assertEquals(VideoCodec.H264, social.codec)
        assertEquals(1080 to 1920, social.resolveOutputDimensions(1080, 2400))

        val highQuality = ExportConfig.fromPreset(
            preset = ExportPreset.HIGH_QUALITY,
            sourceWidth = 2560,
            sourceHeight = 1440,
            sourceFps = 90,
            sourceBitrateBps = 30_000_000,
            sourceCodecLabel = "H.265"
        )
        assertEquals(ExportResolution.P1440, highQuality.resolution)
        assertEquals(90, highQuality.fps)
        assertEquals(VideoCodec.H265, highQuality.codec)
        assertEquals(2560 to 1440, highQuality.resolveOutputDimensions(2560, 1440))

        val small = ExportConfig.fromPreset(
            preset = ExportPreset.SMALL_SIZE,
            sourceWidth = 1920,
            sourceHeight = 1080,
            sourceFps = 60,
            sourceBitrateBps = 18_000_000,
            sourceCodecLabel = "H.264"
        )
        assertEquals(ExportResolution.P720, small.resolution)
        assertEquals(VideoCodec.H265, small.codec)
        assertEquals(1280 to 720, small.resolveOutputDimensions(1920, 1080))

        val original = ExportConfig.fromPreset(
            preset = ExportPreset.ORIGINAL,
            sourceWidth = 1920,
            sourceHeight = 1080,
            sourceFps = 60,
            sourceBitrateBps = 24_000_000,
            sourceCodecLabel = "HEVC / H.265"
        )
        assertEquals(ExportResolution.P1080, original.resolution)
        assertEquals(24f, original.bitrateMbps, 0.05f)
        assertEquals(VideoCodec.H265, original.codec)

        // Custom odd dimensions round down to even values for codec compatibility
        val customOdd = social.copy(
            resolution = ExportResolution.CUSTOM,
            customWidth = 1081,
            customHeight = 1919
        )
        assertEquals(1080 to 1918, customOdd.resolveOutputDimensions(1080, 1920))

        assertTrue(
            highQuality.estimatedFileSizeBytes(10_000L) > small.estimatedFileSizeBytes(10_000L)
        )
    }
}
