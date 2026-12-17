package com.brand.screenrec.settings

import com.brand.screenrec.overlay.model.OverlayAction
import com.brand.screenrec.overlay.model.OverlayConfig
import com.brand.screenrec.overlay.model.OverlayExpandDirection
import com.brand.screenrec.overlay.model.OverlayHandedness
import com.brand.screenrec.overlay.model.OverlayIconStyle
import com.brand.screenrec.overlay.model.OverlayTimerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupCodecTest {

    private val codec = SettingsBackupCodec()

    @Test
    fun `encode then decode performs lossless round trip across all groups`() {
        val original = FullSettingsSnapshot(
            themeConfig = ThemeConfig(
                themeMode = ThemeMode.AMOLED_BLACK,
                accentPreset = AccentPreset.CUSTOM,
                customAccentHex = 0xFFFF5500,
                fontChoice = FontChoice.JETBRAINS_MONO,
                appIcon = AppIconOption.CRIMSON
            ),
            recordingSettings = RecordingSettings(
                codec = VideoCodec.H265,
                container = VideoContainer.MKV,
                resolution = ResolutionTier.UHD_4K,
                fps = 120,
                bitrateMbps = 48f,
                bitrateMode = BitrateMode.CBR,
                orientation = RecordingOrientation.LANDSCAPE,
                keyframeIntervalSec = 1,
                audioSourceMode = AudioSourceMode.BOTH,
                internalAudioGain = 1.4f,
                micAudioGain = 0.7f,
                noiseSuppression = false,
                audioSampleRateHz = AudioSampleRate.HZ_44100.hz,
                countdownSeconds = 5,
                filenameTemplate = "{label}_{res}_{fps}_{date}",
                captureLabel = "StudioDemo",
                separateAudioTracks = true,
                notificationCloseEnabled = true,
                autoStopLowStorageEnabled = true,
                lowStorageThresholdMb = 350,
                pauseOnIncomingCall = false,
                facecamEnabled = true,
                facecamConfig = FacecamConfig(
                    xPercent = 0.12f,
                    yPercent = 0.68f,
                    sizePercent = 0.28f,
                    shape = FacecamShape.HEXAGON,
                    borderColorHex = 0xFF39FF14,
                    borderWidthDp = 4.0f,
                    opacity = 0.85f,
                    mirrored = false,
                    cornerSnap = FacecamCornerSnap.NONE
                )
            ),
            overlayConfig = OverlayConfig(
                enabled = true,
                bubbleSizeDp = 64f,
                opacity = 0.85f,
                customAccentHex = 0xFF00F0FF,
                iconStyle = OverlayIconStyle.TACTICAL_HEX,
                buttonOrder = listOf(
                    OverlayAction.RECORD_STOP,
                    OverlayAction.PAUSE_RESUME,
                    OverlayAction.SCREENSHOT,
                    OverlayAction.HIDE,
                    OverlayAction.SETTINGS,
                    OverlayAction.CLOSE
                ),
                enabledButtons = setOf(
                    OverlayAction.RECORD_STOP,
                    OverlayAction.PAUSE_RESUME,
                    OverlayAction.SCREENSHOT,
                    OverlayAction.CLOSE
                ),
                timerStyle = OverlayTimerStyle.TEXT_ONLY,
                expandDirection = OverlayExpandDirection.HORIZONTAL,
                handedness = OverlayHandedness.LEFT,
                idleAutoHideEnabled = false,
                idleAutoHideSeconds = 12,
                hideDuringRecording = false,
                excludeFromRecording = true,
                shakeToStopEnabled = true,
                shakeSensitivityG = 2.4f,
                portraitXFraction = 0.1f,
                portraitYFraction = 0.5f,
                landscapeXFraction = 0.8f,
                landscapeYFraction = 0.25f
            ),
            watermarkConfig = WatermarkConfig(
                mode = WatermarkMode.TEXT,
                text = "@CapturaPro",
                imageUri = null,
                position = WatermarkPosition.TOP_RIGHT,
                opacity = 0.65f,
                textSizeSp = 18f
            ),
            storageSettings = StorageSettings(
                saveFolder = "Highlights",
                autoDeleteEnabled = true,
                autoDeleteDays = 45
            )
        )

        val encoded = codec.encode(original, exportedAtEpochMs = 1_750_000_000_000L)
        val decoded = codec.decode(encoded).getOrThrow()

        assertEquals(original, decoded)
    }

    @Test
    fun `decode safely clamps out of range numeric values and unknown enums`() {
        val raw = """
            {
              "schemaVersion": 2,
              "unknownFutureField": "ignored",
              "theme": {
                "themeMode": "FUTURE_MODE",
                "accentPreset": "ELECTRIC_CYAN",
                "fontChoice": "UNKNOWN_FONT",
                "appIcon": "FUTURE_ICON"
              },
              "recording": {
                "fps": 999,
                "bitrateMbps": 500.0,
                "lowStorageThresholdMb": 5
              },
              "storage": {
                "saveFolder": "  Studio / 2026 ",
                "autoDeleteDays": 9999
              }
            }
        """.trimIndent()

        val decoded = codec.decode(raw).getOrThrow()
        assertEquals(ThemeMode.DARK, decoded.themeConfig.themeMode)
        assertEquals(AccentPreset.NEON_CYBER, decoded.themeConfig.accentPreset)
        assertEquals(FontChoice.CHAKRA_PETCH, decoded.themeConfig.fontChoice)
        assertEquals(AppIconOption.DEFAULT, decoded.themeConfig.appIcon)
        assertEquals(120, decoded.recordingSettings.fps)
        assertEquals(100f, decoded.recordingSettings.bitrateMbps, 0.01f)
        assertEquals(50, decoded.recordingSettings.lowStorageThresholdMb)
        assertEquals("Studio_2026", decoded.storageSettings.saveFolder)
        assertEquals(365, decoded.storageSettings.autoDeleteDays)
    }

    @Test
    fun `decode fails cleanly on blank or malformed backup inputs`() {
        assertFalse(codec.decode("").isSuccess)
        assertFalse(codec.decode("not json at all").isSuccess)
        assertTrue(codec.decode("""{"schemaVersion": 0}""").isFailure)
    }
}
