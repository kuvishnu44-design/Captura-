package com.brand.screenrec.settings

import com.brand.screenrec.overlay.model.OverlayAction
import com.brand.screenrec.overlay.model.OverlayConfig
import com.brand.screenrec.overlay.model.OverlayExpandDirection
import com.brand.screenrec.overlay.model.OverlayHandedness
import com.brand.screenrec.overlay.model.OverlayIconStyle
import com.brand.screenrec.overlay.model.OverlayTimerStyle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SettingsBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appName: String = "Captura",
    val exportedAtEpochMs: Long = 0L,
    val theme: ThemeBackupDto = ThemeBackupDto(),
    val recording: RecordingBackupDto = RecordingBackupDto(),
    val storage: StorageBackupDto = StorageBackupDto(),
    val watermark: WatermarkBackupDto = WatermarkBackupDto(),
    val overlay: OverlayBackupDto = OverlayBackupDto()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

@Serializable
data class ThemeBackupDto(
    val themeMode: String = ThemeMode.DARK.name,
    val accentPreset: String = AccentPreset.NEON_CYBER.name,
    val customAccentHex: Long = AccentPreset.NEON_CYBER.colorHex,
    val customSecondaryHex: Long = AccentPreset.NEON_CYBER.secondaryHex,
    val fontChoice: String = FontChoice.CHAKRA_PETCH.name,
    val appIcon: String = AppIconOption.DEFAULT.name
)

@Serializable
data class FacecamBackupDto(
    val xPercent: Float = 0.74f,
    val yPercent: Float = 0.04f,
    val sizePercent: Float = 0.22f,
    val shape: String = FacecamShape.CIRCLE.name,
    val borderColorHex: Long = 0xFF00E5FF,
    val borderWidthDp: Float = 2.5f,
    val opacity: Float = 1.0f,
    val mirrored: Boolean = true,
    val cornerSnap: String = FacecamCornerSnap.TOP_RIGHT.name
)

@Serializable
data class RecordingBackupDto(
    val codec: String = VideoCodec.H264.name,
    val container: String = VideoContainer.MP4.name,
    val resolution: String = ResolutionTier.FHD_1080.name,
    val customWidth: Int = 1920,
    val customHeight: Int = 1080,
    val fps: Int = 60,
    val bitrateMbps: Float = 20f,
    val bitrateMode: String = BitrateMode.VBR.name,
    val orientation: String = RecordingOrientation.ORIGINAL.name,
    val keyframeIntervalSec: Int = 1,
    val audioSourceMode: String = AudioSourceMode.BOTH.name,
    val internalAudioGain: Float = 1.0f,
    val micAudioGain: Float = 0.85f,
    val noiseSuppression: Boolean = true,
    val audioSampleRateHz: Int = AudioSampleRate.HZ_48000.hz,
    val countdownSeconds: Int = 3,
    val filenameTemplate: String = FilenameTemplateParser.DEFAULT_TEMPLATE,
    val captureLabel: String = "Screen",
    val separateAudioTracks: Boolean = true,
    val notificationCloseEnabled: Boolean = true,
    val standbyNotificationEnabled: Boolean = false,
    val autoStopLowStorageEnabled: Boolean = true,
    val lowStorageThresholdMb: Int = 100,
    val pauseOnIncomingCall: Boolean = true,
    val facecamEnabled: Boolean = false,
    val facecamConfig: FacecamBackupDto = FacecamBackupDto()
)

@Serializable
data class StorageBackupDto(
    val saveFolder: String = "Captura",
    val autoDeleteEnabled: Boolean = false,
    val autoDeleteDays: Int = 30
)

@Serializable
data class WatermarkBackupDto(
    val mode: String = WatermarkMode.NONE.name,
    val text: String = "",
    val imageUri: String? = null,
    val position: String = WatermarkPosition.BOTTOM_RIGHT.name,
    val opacity: Float = 0.75f,
    val textSizeSp: Float = 14f
)

@Serializable
data class OverlayBackupDto(
    val enabled: Boolean = false,
    val bubbleSizeDp: Float = 58f,
    val opacity: Float = 0.92f,
    val customAccentHex: Long? = null,
    val iconStyle: String = OverlayIconStyle.NEON_RING.name,
    val buttonOrder: List<String> = OverlayAction.entries.map { it.name },
    val enabledButtons: List<String> = OverlayAction.entries.map { it.name },
    val timerStyle: String = OverlayTimerStyle.PILL.name,
    val expandDirection: String = OverlayExpandDirection.RADIAL.name,
    val handedness: String = OverlayHandedness.RIGHT.name,
    val idleAutoHideEnabled: Boolean = true,
    val idleAutoHideSeconds: Int = 5,
    val hideDuringRecording: Boolean = false,
    val excludeFromRecording: Boolean = true,
    val shakeToStopEnabled: Boolean = false,
    val shakeSensitivityG: Float = 1.8f,
    val portraitXFraction: Float = 1.0f,
    val portraitYFraction: Float = 0.35f,
    val landscapeXFraction: Float = 1.0f,
    val landscapeYFraction: Float = 0.30f
)

@Singleton
class SettingsBackupCodec @Inject constructor() {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun encode(
        snapshot: FullSettingsSnapshot,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): String {
        val fc = snapshot.recordingSettings.facecamConfig
        val payload = SettingsBackupPayload(
            schemaVersion = SettingsBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtEpochMs = exportedAtEpochMs,
            theme = ThemeBackupDto(
                themeMode = snapshot.themeConfig.themeMode.name,
                accentPreset = snapshot.themeConfig.accentPreset.name,
                customAccentHex = snapshot.themeConfig.customAccentHex,
                customSecondaryHex = snapshot.themeConfig.customSecondaryHex,
                fontChoice = snapshot.themeConfig.fontChoice.name,
                appIcon = snapshot.themeConfig.appIcon.name
            ),
            recording = RecordingBackupDto(
                codec = snapshot.recordingSettings.codec.name,
                container = snapshot.recordingSettings.container.name,
                resolution = snapshot.recordingSettings.resolution.name,
                customWidth = snapshot.recordingSettings.customWidth,
                customHeight = snapshot.recordingSettings.customHeight,
                fps = snapshot.recordingSettings.fps,
                bitrateMbps = snapshot.recordingSettings.bitrateMbps,
                bitrateMode = snapshot.recordingSettings.bitrateMode.name,
                orientation = snapshot.recordingSettings.orientation.name,
                keyframeIntervalSec = snapshot.recordingSettings.keyframeIntervalSec,
                audioSourceMode = snapshot.recordingSettings.audioSourceMode.name,
                internalAudioGain = snapshot.recordingSettings.internalAudioGain,
                micAudioGain = snapshot.recordingSettings.micAudioGain,
                noiseSuppression = snapshot.recordingSettings.noiseSuppression,
                audioSampleRateHz = snapshot.recordingSettings.audioSampleRateHz,
                countdownSeconds = snapshot.recordingSettings.countdownSeconds,
                filenameTemplate = snapshot.recordingSettings.filenameTemplate,
                captureLabel = snapshot.recordingSettings.captureLabel,
                separateAudioTracks = snapshot.recordingSettings.separateAudioTracks,
                notificationCloseEnabled = snapshot.recordingSettings.notificationCloseEnabled,
                standbyNotificationEnabled = snapshot.recordingSettings.standbyNotificationEnabled,
                autoStopLowStorageEnabled = snapshot.recordingSettings.autoStopLowStorageEnabled,
                lowStorageThresholdMb = snapshot.recordingSettings.lowStorageThresholdMb,
                pauseOnIncomingCall = snapshot.recordingSettings.pauseOnIncomingCall,
                facecamEnabled = snapshot.recordingSettings.facecamEnabled,
                facecamConfig = FacecamBackupDto(
                    xPercent = fc.xPercent,
                    yPercent = fc.yPercent,
                    sizePercent = fc.sizePercent,
                    shape = fc.shape.name,
                    borderColorHex = fc.borderColorHex,
                    borderWidthDp = fc.borderWidthDp,
                    opacity = fc.opacity,
                    mirrored = fc.mirrored,
                    cornerSnap = fc.cornerSnap.name
                )
            ),
            storage = StorageBackupDto(
                saveFolder = snapshot.storageSettings.saveFolder,
                autoDeleteEnabled = snapshot.storageSettings.autoDeleteEnabled,
                autoDeleteDays = snapshot.storageSettings.autoDeleteDays
            ),
            watermark = WatermarkBackupDto(
                mode = snapshot.watermarkConfig.mode.name,
                text = snapshot.watermarkConfig.text,
                imageUri = snapshot.watermarkConfig.imageUri,
                position = snapshot.watermarkConfig.position.name,
                opacity = snapshot.watermarkConfig.opacity,
                textSizeSp = snapshot.watermarkConfig.textSizeSp
            ),
            overlay = OverlayBackupDto(
                enabled = snapshot.overlayConfig.enabled,
                bubbleSizeDp = snapshot.overlayConfig.bubbleSizeDp,
                opacity = snapshot.overlayConfig.opacity,
                customAccentHex = snapshot.overlayConfig.customAccentHex,
                iconStyle = snapshot.overlayConfig.iconStyle.name,
                buttonOrder = snapshot.overlayConfig.buttonOrder.map { it.name },
                enabledButtons = snapshot.overlayConfig.enabledButtons.map { it.name },
                timerStyle = snapshot.overlayConfig.timerStyle.name,
                expandDirection = snapshot.overlayConfig.expandDirection.name,
                handedness = snapshot.overlayConfig.handedness.name,
                idleAutoHideEnabled = snapshot.overlayConfig.idleAutoHideEnabled,
                idleAutoHideSeconds = snapshot.overlayConfig.idleAutoHideSeconds,
                hideDuringRecording = snapshot.overlayConfig.hideDuringRecording,
                excludeFromRecording = snapshot.overlayConfig.excludeFromRecording,
                shakeToStopEnabled = snapshot.overlayConfig.shakeToStopEnabled,
                shakeSensitivityG = snapshot.overlayConfig.shakeSensitivityG,
                portraitXFraction = snapshot.overlayConfig.portraitXFraction,
                portraitYFraction = snapshot.overlayConfig.portraitYFraction,
                landscapeXFraction = snapshot.overlayConfig.landscapeXFraction,
                landscapeYFraction = snapshot.overlayConfig.landscapeYFraction
            )
        )
        return json.encodeToString(SettingsBackupPayload.serializer(), payload)
    }

    fun decode(rawJson: String): Result<FullSettingsSnapshot> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotBlank()) { "Backup JSON is empty." }
        require(trimmed.startsWith("{")) { "Backup must be a valid JSON object." }

        val payload = json.decodeFromString(SettingsBackupPayload.serializer(), trimmed)
        require(payload.schemaVersion >= 1) { "Unsupported backup schema version: ${payload.schemaVersion}" }

        val preset = AccentPreset.fromStoredName(payload.theme.accentPreset)
        val theme = ThemeConfig(
            themeMode = enumOrDefault(payload.theme.themeMode, ThemeMode.DARK),
            accentPreset = preset,
            customAccentHex = payload.theme.customAccentHex,
            customSecondaryHex = payload.theme.customSecondaryHex,
            fontChoice = enumOrDefault(payload.theme.fontChoice, FontChoice.CHAKRA_PETCH),
            appIcon = enumOrDefault(payload.theme.appIcon, AppIconOption.DEFAULT)
        )

        val fcDto = payload.recording.facecamConfig
        val facecamConfig = FacecamConfig(
            xPercent = fcDto.xPercent.coerceIn(0f, 1f),
            yPercent = fcDto.yPercent.coerceIn(0f, 1f),
            sizePercent = fcDto.sizePercent.coerceIn(FacecamConfig.MIN_SIZE_PERCENT, FacecamConfig.MAX_SIZE_PERCENT),
            shape = enumOrDefault(fcDto.shape, FacecamShape.CIRCLE),
            borderColorHex = fcDto.borderColorHex,
            borderWidthDp = fcDto.borderWidthDp.coerceIn(0f, 8f),
            opacity = fcDto.opacity.coerceIn(0.25f, 1f),
            mirrored = fcDto.mirrored,
            cornerSnap = enumOrDefault(fcDto.cornerSnap, FacecamCornerSnap.TOP_RIGHT)
        )

        val recording = RecordingSettings(
            codec = enumOrDefault(payload.recording.codec, VideoCodec.H264),
            container = enumOrDefault(payload.recording.container, VideoContainer.MP4),
            resolution = enumOrDefault(payload.recording.resolution, ResolutionTier.FHD_1080),
            customWidth = RecordingSettings.roundToEven(payload.recording.customWidth),
            customHeight = RecordingSettings.roundToEven(payload.recording.customHeight),
            fps = payload.recording.fps.coerceIn(15, 120),
            bitrateMbps = payload.recording.bitrateMbps.coerceIn(1f, 100f),
            bitrateMode = enumOrDefault(payload.recording.bitrateMode, BitrateMode.VBR),
            orientation = enumOrDefault(payload.recording.orientation, RecordingOrientation.ORIGINAL),
            keyframeIntervalSec = payload.recording.keyframeIntervalSec.coerceIn(1, 10),
            audioSourceMode = enumOrDefault(payload.recording.audioSourceMode, AudioSourceMode.BOTH),
            internalAudioGain = payload.recording.internalAudioGain.coerceIn(0f, 2f),
            micAudioGain = payload.recording.micAudioGain.coerceIn(0f, 2f),
            noiseSuppression = payload.recording.noiseSuppression,
            audioSampleRateHz = if (payload.recording.audioSampleRateHz == AudioSampleRate.HZ_44100.hz) {
                AudioSampleRate.HZ_44100.hz
            } else {
                AudioSampleRate.HZ_48000.hz
            },
            countdownSeconds = payload.recording.countdownSeconds.coerceIn(0, 10),
            filenameTemplate = payload.recording.filenameTemplate.ifBlank { FilenameTemplateParser.DEFAULT_TEMPLATE },
            captureLabel = payload.recording.captureLabel.ifBlank { "Screen" },
            separateAudioTracks = payload.recording.separateAudioTracks,
            notificationCloseEnabled = payload.recording.notificationCloseEnabled,
            standbyNotificationEnabled = payload.recording.standbyNotificationEnabled,
            autoStopLowStorageEnabled = payload.recording.autoStopLowStorageEnabled,
            lowStorageThresholdMb = payload.recording.lowStorageThresholdMb.coerceIn(50, 2000),
            pauseOnIncomingCall = payload.recording.pauseOnIncomingCall,
            facecamEnabled = payload.recording.facecamEnabled,
            facecamConfig = facecamConfig
        )

        val storage = StorageSettings(
            saveFolder = FilenameTemplateParser.sanitizeSegment(payload.storage.saveFolder, "Captura"),
            autoDeleteEnabled = payload.storage.autoDeleteEnabled,
            autoDeleteDays = payload.storage.autoDeleteDays.coerceIn(1, 365)
        )

        val watermark = WatermarkConfig(
            mode = enumOrDefault(payload.watermark.mode, WatermarkMode.NONE),
            text = payload.watermark.text,
            imageUri = payload.watermark.imageUri,
            position = enumOrDefault(payload.watermark.position, WatermarkPosition.BOTTOM_RIGHT),
            opacity = payload.watermark.opacity.coerceIn(0.1f, 1f),
            textSizeSp = payload.watermark.textSizeSp.coerceIn(10f, 32f)
        )

        val parsedOrder = payload.overlay.buttonOrder
            .mapNotNull { token -> OverlayAction.entries.firstOrNull { it.name == token } }
            .let { list ->
                val missing = OverlayAction.entries.filter { it !in list }
                (list + missing).distinct()
            }

        val parsedEnabled = payload.overlay.enabledButtons
            .mapNotNull { token -> OverlayAction.entries.firstOrNull { it.name == token } }
            .toSet()
            .ifEmpty { OverlayAction.entries.toSet() }

        val overlay = OverlayConfig(
            enabled = payload.overlay.enabled,
            bubbleSizeDp = payload.overlay.bubbleSizeDp.coerceIn(44f, 84f),
            opacity = payload.overlay.opacity.coerceIn(0.3f, 1f),
            customAccentHex = payload.overlay.customAccentHex,
            iconStyle = enumOrDefault(payload.overlay.iconStyle, OverlayIconStyle.NEON_RING),
            buttonOrder = parsedOrder,
            enabledButtons = parsedEnabled,
            timerStyle = enumOrDefault(payload.overlay.timerStyle, OverlayTimerStyle.PILL),
            expandDirection = enumOrDefault(payload.overlay.expandDirection, OverlayExpandDirection.RADIAL),
            handedness = enumOrDefault(payload.overlay.handedness, OverlayHandedness.RIGHT),
            idleAutoHideEnabled = payload.overlay.idleAutoHideEnabled,
            idleAutoHideSeconds = payload.overlay.idleAutoHideSeconds.coerceIn(2, 20),
            hideDuringRecording = payload.overlay.hideDuringRecording,
            excludeFromRecording = payload.overlay.excludeFromRecording,
            shakeToStopEnabled = payload.overlay.shakeToStopEnabled,
            shakeSensitivityG = payload.overlay.shakeSensitivityG.coerceIn(1.1f, 3.5f),
            portraitXFraction = payload.overlay.portraitXFraction.coerceIn(0f, 1f),
            portraitYFraction = payload.overlay.portraitYFraction.coerceIn(0f, 1f),
            landscapeXFraction = payload.overlay.landscapeXFraction.coerceIn(0f, 1f),
            landscapeYFraction = payload.overlay.landscapeYFraction.coerceIn(0f, 1f)
        )

        FullSettingsSnapshot(
            themeConfig = theme,
            recordingSettings = recording,
            overlayConfig = overlay,
            watermarkConfig = watermark,
            storageSettings = storage
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return enumValues<T>().firstOrNull { it.name == name } ?: default
    }
}
