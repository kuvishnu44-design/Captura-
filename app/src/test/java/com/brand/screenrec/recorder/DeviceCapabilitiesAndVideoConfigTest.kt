package com.brand.screenrec.recorder

import android.content.ContextWrapper
import com.brand.screenrec.recorder.capabilities.CodecCapabilityProfile
import com.brand.screenrec.recorder.capabilities.DeviceCapabilities
import com.brand.screenrec.recorder.capabilities.DeviceCapabilityInspector
import com.brand.screenrec.settings.AudioSourceMode
import com.brand.screenrec.settings.BitrateMode
import com.brand.screenrec.settings.RecordingOrientation
import com.brand.screenrec.settings.RecordingSettings
import com.brand.screenrec.settings.ResolutionTier
import com.brand.screenrec.settings.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCapabilitiesAndVideoConfigTest {

    private fun sampleCapabilities(
        maxEncoderFps: Int = 120,
        maxDisplayRefreshHz: Int = 60,
        supportedCodecs: List<VideoCodec> = listOf(VideoCodec.H264)
    ): DeviceCapabilities {
        val h264 = CodecCapabilityProfile(
            codec = VideoCodec.H264,
            codecName = "OMX.test.avc.encoder",
            supportedResolutions = listOf(
                ResolutionTier.SD_480,
                ResolutionTier.HD_720,
                ResolutionTier.FHD_1080
            ),
            supportedFps = listOf(24, 30, 45, 60, 90, 120).filter { it <= maxEncoderFps },
            maxFps = maxEncoderFps,
            maxSupportedWidth = 1920,
            maxSupportedHeight = 1080,
            minSupportedWidth = 320,
            minSupportedHeight = 240,
            minBitrateMbps = 1f,
            maxBitrateMbps = 100f,
            supportsCbr = true,
            widthAlignment = 2,
            heightAlignment = 2
        )
        return DeviceCapabilities(
            supportedCodecs = supportedCodecs,
            codecProfiles = mapOf(VideoCodec.H264 to h264),
            supportedResolutions = h264.supportedResolutions,
            supportedFps = h264.supportedFps,
            supportedDisplayRefreshRatesHz = listOf(maxDisplayRefreshHz),
            activeDisplayRefreshHz = maxDisplayRefreshHz,
            maxDisplayRefreshHz = maxDisplayRefreshHz,
            nativeDisplayWidthPx = 1080,
            nativeDisplayHeightPx = 2400,
            minBitrateMbps = 1f,
            maxBitrateMbps = 100f,
            supportsCbr = true
        )
    }

    @Test
    fun `roundToEven snaps odd dimensions up to even numbers within bounds`() {
        assertEquals(1920, RecordingSettings.roundToEven(1919))
        assertEquals(1080, RecordingSettings.roundToEven(1080))
        assertEquals(128, RecordingSettings.roundToEven(10))
        assertEquals(7680, RecordingSettings.roundToEven(9999))
    }

    @Test
    fun `validateCustomResolution aligns dimensions and rejects oversized dimensions`() {
        val caps = sampleCapabilities()
        val ok = caps.validateCustomResolution(VideoCodec.H264, 1281, 719)
        assertTrue(ok.isSupported)
        assertEquals(0, ok.roundedWidth % 2)
        assertEquals(0, ok.roundedHeight % 2)
        assertNull(ok.reason)

        val tooBig = caps.validateCustomResolution(VideoCodec.H264, 4096, 2160)
        assertFalse(tooBig.isSupported)
        assertNotNull(tooBig.reason)
    }

    @Test
    fun `checkFpsSupport allows encoder 120fps on 60hz display with warning note`() {
        val caps = sampleCapabilities(maxEncoderFps = 120, maxDisplayRefreshHz = 60)
        val fps120 = caps.checkFpsSupport(VideoCodec.H264, 120)
        assertTrue(fps120.encoderSupported)
        assertNull(fps120.encoderReason)
        assertTrue(fps120.exceedsDisplayRefresh)
        assertNotNull(fps120.displayNote)
    }

    @Test
    fun `checkFpsSupport marks unsupported encoder fps with clear reason`() {
        val caps = sampleCapabilities(maxEncoderFps = 60, maxDisplayRefreshHz = 120)
        val fps120 = caps.checkFpsSupport(VideoCodec.H264, 120)
        assertFalse(fps120.encoderSupported)
        assertNotNull(fps120.encoderReason)
        assertFalse(fps120.exceedsDisplayRefresh)
    }

    @Test
    fun `buildEffectiveSummary estimates file size per minute and reports H265 fallback`() {
        val inspector = DeviceCapabilityInspector(ContextWrapper(null))
        val caps = sampleCapabilities(supportedCodecs = listOf(VideoCodec.H264))
        val settings = RecordingSettings(
            codec = VideoCodec.H265,
            resolution = ResolutionTier.FHD_1080,
            fps = 90,
            bitrateMbps = 16f,
            bitrateMode = BitrateMode.CBR,
            orientation = RecordingOrientation.ORIGINAL,
            audioSourceMode = AudioSourceMode.NONE
        )
        val summary = inspector.buildEffectiveSummary(settings, caps)
        assertEquals(VideoCodec.H264, summary.codec)
        assertTrue(summary.codecFallbackActive)
        assertEquals(90, summary.fps)
        assertEquals(120f, summary.estimatedMbPerMinute, 0.5f)
        assertNotNull(summary.displayRefreshNote)
    }

    @Test
    fun `recommendedBitrateMbps matches automatic preset table across resolutions and fps`() {
        assertEquals(5f, RecordingSettings.recommendedBitrateMbps(ResolutionTier.HD_720, 30), 0.01f)
        assertEquals(5f, RecordingSettings.recommendedBitrateMbps(ResolutionTier.HD_720, 60), 0.01f)
        assertEquals(10f, RecordingSettings.recommendedBitrateMbps(ResolutionTier.FHD_1080, 30), 0.01f)
        assertEquals(16f, RecordingSettings.recommendedBitrateMbps(ResolutionTier.FHD_1080, 60), 0.01f)
        assertEquals(25f, RecordingSettings.recommendedBitrateMbps(ResolutionTier.QHD_1440, 60), 0.01f)
        assertEquals(50f, RecordingSettings.recommendedBitrateMbps(ResolutionTier.UHD_4K, 60), 0.01f)
    }

    @Test
    fun `buildEffectiveSummary uses auto defaults unless manual bitrate override is active`() {
        val inspector = DeviceCapabilityInspector(ContextWrapper(null))
        val caps = sampleCapabilities(supportedCodecs = listOf(VideoCodec.H264))

        val auto1080at30 = RecordingSettings(
            resolution = ResolutionTier.FHD_1080,
            fps = 30,
            bitrateMbps = 99f, // stale stored value should be overridden when auto is active
            isManualBitrateOverride = false
        )
        assertEquals(10f, inspector.buildEffectiveSummary(auto1080at30, caps).bitrateMbps, 0.01f)

        val manualOverride = RecordingSettings(
            resolution = ResolutionTier.FHD_1080,
            fps = 30,
            bitrateMbps = 42f,
            isManualBitrateOverride = true
        )
        assertEquals(42f, inspector.buildEffectiveSummary(manualOverride, caps).bitrateMbps, 0.01f)
    }
}
