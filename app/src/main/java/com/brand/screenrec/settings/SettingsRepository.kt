package com.brand.screenrec.settings

import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.brand.screenrec.overlay.model.OverlayAction
import com.brand.screenrec.overlay.model.OverlayConfig
import com.brand.screenrec.overlay.model.OverlayExpandDirection
import com.brand.screenrec.overlay.model.OverlayHandedness
import com.brand.screenrec.overlay.model.OverlayIconStyle
import com.brand.screenrec.overlay.model.OverlayTimerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    AMOLED_BLACK("AMOLED"),
    DARK("Obsidian"),
    LIGHT("Light")
}

enum class AccentPreset(
    val label: String,
    val colorHex: Long,
    val secondaryHex: Long,
    val prefersAmoled: Boolean = false
) {
    NEON_CYBER("Neon Cyber", 0xFF00E5FF, 0xFF7C4DFF),
    TOXIC_GREEN("Toxic Green", 0xFF39FF14, 0xFF00E5A3),
    CRIMSON_PULSE("Crimson Pulse", 0xFFFF2A55, 0xFFFF7A00),
    SUNSET_GRADIENT("Sunset Gradient", 0xFFFF6B35, 0xFFFF2E93),
    ICE_BLUE("Ice Blue", 0xFF38BDF8, 0xFF818CF8),
    PURPLE_HAZE("Purple Haze", 0xFFA855F7, 0xFFEC4899),
    GOLD_ELITE("Gold Elite", 0xFFFFC300, 0xFFFF7700),
    STEALTH_AMOLED("Stealth AMOLED", 0xFF22D3EE, 0xFF64748B, prefersAmoled = true),
    CUSTOM("Custom Dual", 0xFF00E5FF, 0xFF7C4DFF);

    val color: Color get() = Color(colorHex)
    val secondaryColor: Color get() = Color(secondaryHex)

    companion object {
        fun fromStoredName(raw: String?): AccentPreset {
            if (raw.isNullOrBlank()) return NEON_CYBER
            return entries.firstOrNull { it.name == raw } ?: when (raw) {
                "ELECTRIC_CYAN" -> NEON_CYBER
                "ACID_LIME" -> TOXIC_GREEN
                "NEON_CRIMSON", "CRIMSON_ESPORTS" -> CRIMSON_PULSE
                "CYBER_VIOLET" -> PURPLE_HAZE
                "SOLAR_AMBER" -> GOLD_ELITE
                "PLASMA_BLUE" -> ICE_BLUE
                else -> NEON_CYBER
            }
        }
    }
}

enum class FontChoice(val label: String) {
    SORA("Sora Studio"),
    PLUS_JAKARTA_SANS("Jakarta Clean"),
    SPACE_GROTESK("Space Grotesk"),
    CHAKRA_PETCH("Chakra Petch"),
    RAJDHANI("Rajdhani"),
    ORBITRON("Orbitron"),
    JETBRAINS_MONO("JetBrains Mono")
}

enum class AppIconOption(
    val id: String,
    val label: String,
    val aliasClassName: String,
    val previewHex: Long
) {
    DEFAULT(
        id = "default",
        label = "Cyber Cyan",
        aliasClassName = "com.brand.screenrec.MainActivityAliasDefault",
        previewHex = 0xFF00F0FF
    ),
    STEALTH(
        id = "stealth",
        label = "Obsidian Stealth",
        aliasClassName = "com.brand.screenrec.MainActivityAliasStealth",
        previewHex = 0xFF1E293B
    ),
    CRIMSON(
        id = "crimson",
        label = "Pulse Crimson",
        aliasClassName = "com.brand.screenrec.MainActivityAliasCrimson",
        previewHex = 0xFFFF2A6D
    ),
    GOLD(
        id = "gold",
        label = "Apex Gold",
        aliasClassName = "com.brand.screenrec.MainActivityAliasGold",
        previewHex = 0xFFFFB800
    )
}

enum class VideoCodec(val mimeType: String, val label: String) {
    H264("video/avc", "H.264"),
    H265("video/hevc", "H.265")
}

enum class VideoContainer(val extension: String, val label: String, val summary: String) {
    MP4("mp4", "MP4", "Standard MPEG-4 container (universal compatibility)"),
    MKV("mkv", "MKV", "Matroska-named container for desktop NLE workflows"),
    WEBM("webm", "WebM", "Web-friendly container extension")
}

enum class ResolutionTier(val label: String, val shortSidePx: Int, val longSidePx: Int) {
    SD_480("480p", 480, 854),
    HD_720("720p", 720, 1280),
    FHD_1080("1080p", 1080, 1920),
    QHD_1440("1440p", 1440, 2560),
    UHD_4K("4K", 2160, 3840),
    NATIVE("Native", 0, 0),
    CUSTOM("Custom", 0, 0);

    companion object {
        val presetList: List<ResolutionTier> = listOf(SD_480, HD_720, FHD_1080, QHD_1440, UHD_4K, NATIVE, CUSTOM)
    }
}

enum class BitrateMode(val label: String) {
    VBR("VBR"),
    CBR("CBR")
}

enum class RecordingOrientation(val label: String) {
    ORIGINAL("Original"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    AUTO("Auto")
}

enum class AudioSourceMode(val label: String) {
    INTERNAL_ONLY("Internal Audio"),
    MIC_ONLY("Mic Only"),
    BOTH("Internal + Mic"),
    NONE("Muted")
}

enum class AudioSampleRate(val hz: Int, val label: String) {
    HZ_44100(44_100, "44.1 kHz"),
    HZ_48000(48_000, "48.0 kHz")
}

enum class WatermarkMode(val label: String) {
    NONE("None"),
    TEXT("Text"),
    IMAGE("Image")
}

enum class WatermarkPosition(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right")
}

data class WatermarkConfig(
    val mode: WatermarkMode = WatermarkMode.NONE,
    val text: String = "",
    val imageUri: String? = null,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val opacity: Float = 0.75f,
    val textSizeSp: Float = 14f
)

data class StorageSettings(
    val saveFolder: String = "Captura",
    val autoDeleteEnabled: Boolean = false,
    val autoDeleteDays: Int = 30
)

data class ThemeConfig(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.NEON_CYBER,
    val customAccentHex: Long = AccentPreset.NEON_CYBER.colorHex,
    val customSecondaryHex: Long = AccentPreset.NEON_CYBER.secondaryHex,
    val fontChoice: FontChoice = FontChoice.SORA,
    val appIcon: AppIconOption = AppIconOption.DEFAULT
) {
    val activeAccentColor: Color
        get() = if (accentPreset == AccentPreset.CUSTOM) Color(customAccentHex) else accentPreset.color

    val activeSecondaryColor: Color
        get() = if (accentPreset == AccentPreset.CUSTOM) Color(customSecondaryHex) else accentPreset.secondaryColor
}

data class RecordingSettings(
    val codec: VideoCodec = VideoCodec.H264,
    val container: VideoContainer = VideoContainer.MP4,
    val resolution: ResolutionTier = ResolutionTier.FHD_1080,
    val customWidth: Int = 1920,
    val customHeight: Int = 1080,
    val fps: Int = 60,
    val bitrateMbps: Float = 20f,
    val bitrateMode: BitrateMode = BitrateMode.VBR,
    val orientation: RecordingOrientation = RecordingOrientation.ORIGINAL,
    val keyframeIntervalSec: Int = 1,
    val audioSourceMode: AudioSourceMode = AudioSourceMode.BOTH,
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
    val facecamConfig: FacecamConfig = FacecamConfig()
) {
    val resolvedResolutionLabel: String
        get() = if (resolution == ResolutionTier.CUSTOM) {
            "${roundToEven(customWidth)}x${roundToEven(customHeight)}"
        } else {
            resolution.label
        }

    companion object {
        fun roundToEven(value: Int): Int {
            val clamped = value.coerceIn(128, 7680)
            return (clamped + (clamped and 1))
        }
    }
}

data class FullSettingsSnapshot(
    val themeConfig: ThemeConfig = ThemeConfig(),
    val recordingSettings: RecordingSettings = RecordingSettings(),
    val overlayConfig: OverlayConfig = OverlayConfig(),
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    val storageSettings: StorageSettings = StorageSettings()
)

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_ACCENT_HEX = longPreferencesKey("custom_accent_hex")
        val CUSTOM_SECONDARY_HEX = longPreferencesKey("custom_secondary_hex")
        val FONT_CHOICE = stringPreferencesKey("font_choice")
        val APP_ICON = stringPreferencesKey("app_icon_option")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val PERMISSIONS_SETUP_DONE = booleanPreferencesKey("permissions_setup_done")

        val VIDEO_CODEC = stringPreferencesKey("video_codec")
        val VIDEO_CONTAINER = stringPreferencesKey("video_container")
        val RESOLUTION_TIER = stringPreferencesKey("resolution_tier")
        val CUSTOM_WIDTH = intPreferencesKey("custom_video_width")
        val CUSTOM_HEIGHT = intPreferencesKey("custom_video_height")
        val TARGET_FPS = intPreferencesKey("target_fps")
        val BITRATE_MBPS = floatPreferencesKey("bitrate_mbps")
        val BITRATE_MODE = stringPreferencesKey("bitrate_mode")
        val ORIENTATION = stringPreferencesKey("recording_orientation")
        val KEYFRAME_INTERVAL = intPreferencesKey("keyframe_interval_sec")
        val AUDIO_SOURCE_MODE = stringPreferencesKey("audio_source_mode")
        val INTERNAL_AUDIO_GAIN = floatPreferencesKey("internal_audio_gain")
        val MIC_AUDIO_GAIN = floatPreferencesKey("mic_audio_gain")
        val NOISE_SUPPRESSION = booleanPreferencesKey("noise_suppression")
        val AUDIO_SAMPLE_RATE_HZ = intPreferencesKey("audio_sample_rate_hz")
        val COUNTDOWN_SECONDS = intPreferencesKey("countdown_seconds")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val CAPTURE_LABEL = stringPreferencesKey("capture_label")
        val SEPARATE_AUDIO_TRACKS = booleanPreferencesKey("separate_audio_tracks")
        val NOTIFICATION_CLOSE_ENABLED = booleanPreferencesKey("notification_close_enabled")
        val STANDBY_NOTIFICATION_ENABLED = booleanPreferencesKey("standby_notification_enabled")
        val AUTO_STOP_LOW_STORAGE = booleanPreferencesKey("auto_stop_low_storage")
        val LOW_STORAGE_THRESHOLD_MB = intPreferencesKey("low_storage_threshold_mb")
        val PAUSE_ON_INCOMING_CALL = booleanPreferencesKey("pause_on_incoming_call")
        val FACECAM_ENABLED = booleanPreferencesKey("facecam_enabled")

        // Facecam percentage & styling config
        val FACECAM_X_PERCENT = floatPreferencesKey("facecam_x_percent")
        val FACECAM_Y_PERCENT = floatPreferencesKey("facecam_y_percent")
        val FACECAM_SIZE_PERCENT = floatPreferencesKey("facecam_size_percent")
        val FACECAM_SHAPE = stringPreferencesKey("facecam_shape")
        val FACECAM_BORDER_COLOR = longPreferencesKey("facecam_border_color")
        val FACECAM_BORDER_WIDTH_DP = floatPreferencesKey("facecam_border_width_dp")
        val FACECAM_OPACITY = floatPreferencesKey("facecam_opacity")
        val FACECAM_MIRRORED = booleanPreferencesKey("facecam_mirrored")
        val FACECAM_CORNER_SNAP = stringPreferencesKey("facecam_corner_snap")

        val LIBRARY_GRID_MODE = booleanPreferencesKey("library_grid_mode")

        // Storage
        val SAVE_FOLDER = stringPreferencesKey("storage_save_folder")
        val AUTO_DELETE_ENABLED = booleanPreferencesKey("storage_auto_delete_enabled")
        val AUTO_DELETE_DAYS = intPreferencesKey("storage_auto_delete_days")

        // Optional User-Controlled Watermark (default NONE, never forced)
        val WATERMARK_MODE = stringPreferencesKey("watermark_mode")
        val WATERMARK_TEXT = stringPreferencesKey("watermark_text")
        val WATERMARK_IMAGE_URI = stringPreferencesKey("watermark_image_uri")
        val WATERMARK_POSITION = stringPreferencesKey("watermark_position")
        val WATERMARK_OPACITY = floatPreferencesKey("watermark_opacity")
        val WATERMARK_TEXT_SIZE_SP = floatPreferencesKey("watermark_text_size_sp")

        // Overlay & Stop Methods
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val OVERLAY_BUBBLE_SIZE = floatPreferencesKey("overlay_bubble_size")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_ACCENT_HEX = longPreferencesKey("overlay_accent_hex")
        val OVERLAY_ICON_STYLE = stringPreferencesKey("overlay_icon_style")
        val OVERLAY_BUTTON_ORDER = stringPreferencesKey("overlay_button_order")
        val OVERLAY_ENABLED_BUTTONS = stringPreferencesKey("overlay_enabled_buttons")
        val OVERLAY_TIMER_STYLE = stringPreferencesKey("overlay_timer_style")
        val OVERLAY_EXPAND_DIRECTION = stringPreferencesKey("overlay_expand_direction")
        val OVERLAY_HANDEDNESS = stringPreferencesKey("overlay_handedness")
        val OVERLAY_IDLE_HIDE_ENABLED = booleanPreferencesKey("overlay_idle_hide_enabled")
        val OVERLAY_IDLE_HIDE_SECONDS = intPreferencesKey("overlay_idle_hide_seconds")
        val OVERLAY_HIDE_DURING_RECORDING = booleanPreferencesKey("overlay_hide_during_recording")
        val OVERLAY_EXCLUDE_FROM_RECORDING = booleanPreferencesKey("overlay_exclude_from_recording")
        val SHAKE_TO_STOP_ENABLED = booleanPreferencesKey("shake_to_stop_enabled")
        val SHAKE_SENSITIVITY_G = floatPreferencesKey("shake_sensitivity_g")
        val OVERLAY_PORTRAIT_X = floatPreferencesKey("overlay_portrait_x")
        val OVERLAY_PORTRAIT_Y = floatPreferencesKey("overlay_portrait_y")
        val OVERLAY_LANDSCAPE_X = floatPreferencesKey("overlay_landscape_x")
        val OVERLAY_LANDSCAPE_Y = floatPreferencesKey("overlay_landscape_y")
    }

    val themeConfig: Flow<ThemeConfig> = dataStore.data.map { parseThemeConfig(it) }

    val recordingSettings: Flow<RecordingSettings> = dataStore.data.map { parseRecordingSettings(it) }

    val overlayConfig: Flow<OverlayConfig> = dataStore.data.map { parseOverlayConfig(it) }

    val watermarkConfig: Flow<WatermarkConfig> = dataStore.data.map { parseWatermarkConfig(it) }

    val storageSettings: Flow<StorageSettings> = dataStore.data.map { parseStorageSettings(it) }

    val fullSnapshot: Flow<FullSettingsSnapshot> = dataStore.data.map { prefs ->
        FullSettingsSnapshot(
            themeConfig = parseThemeConfig(prefs),
            recordingSettings = parseRecordingSettings(prefs),
            overlayConfig = parseOverlayConfig(prefs),
            watermarkConfig = parseWatermarkConfig(prefs),
            storageSettings = parseStorageSettings(prefs)
        )
    }

    val onboardingDone: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DONE] ?: false
    }

    val permissionsSetupDone: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.PERMISSIONS_SETUP_DONE] ?: false
    }

    val libraryGridMode: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.LIBRARY_GRID_MODE] ?: true
    }

    suspend fun getFullSnapshotNow(): FullSettingsSnapshot = fullSnapshot.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        dataStore.edit {
            it[Keys.ACCENT_PRESET] = preset.name
            if (preset != AccentPreset.CUSTOM) {
                it[Keys.CUSTOM_ACCENT_HEX] = preset.colorHex
                it[Keys.CUSTOM_SECONDARY_HEX] = preset.secondaryHex
                if (preset.prefersAmoled) {
                    it[Keys.THEME_MODE] = ThemeMode.AMOLED_BLACK.name
                } else if (it[Keys.THEME_MODE] == ThemeMode.AMOLED_BLACK.name) {
                    it[Keys.THEME_MODE] = ThemeMode.DARK.name
                }
            }
        }
    }

    suspend fun setCustomAccentHex(colorHex: Long) {
        dataStore.edit {
            it[Keys.ACCENT_PRESET] = AccentPreset.CUSTOM.name
            it[Keys.CUSTOM_ACCENT_HEX] = colorHex
        }
    }

    suspend fun setCustomSecondaryHex(colorHex: Long) {
        dataStore.edit {
            it[Keys.ACCENT_PRESET] = AccentPreset.CUSTOM.name
            it[Keys.CUSTOM_SECONDARY_HEX] = colorHex
        }
    }

    suspend fun setFontChoice(fontChoice: FontChoice) {
        dataStore.edit { it[Keys.FONT_CHOICE] = fontChoice.name }
    }

    suspend fun setAppIconOption(iconOption: AppIconOption) {
        dataStore.edit { it[Keys.APP_ICON] = iconOption.name }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setPermissionsSetupDone(done: Boolean) {
        dataStore.edit { it[Keys.PERMISSIONS_SETUP_DONE] = done }
    }

    suspend fun applyQuickPreset(
        resolution: ResolutionTier,
        fps: Int,
        bitrateMbps: Float,
        codec: VideoCodec
    ) {
        dataStore.edit {
            it[Keys.RESOLUTION_TIER] = resolution.name
            it[Keys.TARGET_FPS] = fps.coerceIn(15, 120)
            it[Keys.BITRATE_MBPS] = bitrateMbps.coerceIn(1f, 100f)
            it[Keys.VIDEO_CODEC] = codec.name
        }
    }

    suspend fun setResolutionTier(resolution: ResolutionTier) {
        dataStore.edit { it[Keys.RESOLUTION_TIER] = resolution.name }
    }

    suspend fun setCustomResolution(width: Int, height: Int) {
        val evenW = RecordingSettings.roundToEven(width)
        val evenH = RecordingSettings.roundToEven(height)
        dataStore.edit {
            it[Keys.RESOLUTION_TIER] = ResolutionTier.CUSTOM.name
            it[Keys.CUSTOM_WIDTH] = evenW
            it[Keys.CUSTOM_HEIGHT] = evenH
        }
    }

    suspend fun setTargetFps(fps: Int) {
        dataStore.edit { it[Keys.TARGET_FPS] = fps.coerceIn(15, 120) }
    }

    suspend fun setBitrateMbps(mbps: Float) {
        dataStore.edit { it[Keys.BITRATE_MBPS] = mbps.coerceIn(1f, 100f) }
    }

    suspend fun setBitrateMode(mode: BitrateMode) {
        dataStore.edit { it[Keys.BITRATE_MODE] = mode.name }
    }

    suspend fun setVideoCodec(codec: VideoCodec) {
        dataStore.edit { it[Keys.VIDEO_CODEC] = codec.name }
    }

    suspend fun setVideoContainer(container: VideoContainer) {
        dataStore.edit { it[Keys.VIDEO_CONTAINER] = container.name }
    }

    suspend fun setOrientation(orientation: RecordingOrientation) {
        dataStore.edit { it[Keys.ORIENTATION] = orientation.name }
    }

    suspend fun setKeyframeIntervalSec(seconds: Int) {
        dataStore.edit { it[Keys.KEYFRAME_INTERVAL] = seconds.coerceIn(1, 10) }
    }

    suspend fun setAudioSourceMode(mode: AudioSourceMode) {
        dataStore.edit { it[Keys.AUDIO_SOURCE_MODE] = mode.name }
    }

    suspend fun setInternalAudioGain(gain: Float) {
        dataStore.edit { it[Keys.INTERNAL_AUDIO_GAIN] = gain.coerceIn(0f, 2f) }
    }

    suspend fun setMicAudioGain(gain: Float) {
        dataStore.edit { it[Keys.MIC_AUDIO_GAIN] = gain.coerceIn(0f, 2f) }
    }

    suspend fun setNoiseSuppression(enabled: Boolean) {
        dataStore.edit { it[Keys.NOISE_SUPPRESSION] = enabled }
    }

    suspend fun setAudioSampleRateHz(sampleRateHz: Int) {
        val safeRate = if (sampleRateHz == AudioSampleRate.HZ_44100.hz) {
            AudioSampleRate.HZ_44100.hz
        } else {
            AudioSampleRate.HZ_48000.hz
        }
        dataStore.edit { it[Keys.AUDIO_SAMPLE_RATE_HZ] = safeRate }
    }

    suspend fun setCountdownSeconds(seconds: Int) {
        dataStore.edit { it[Keys.COUNTDOWN_SECONDS] = seconds.coerceIn(0, 10) }
    }

    suspend fun setFilenameTemplate(template: String) {
        dataStore.edit {
            it[Keys.FILENAME_TEMPLATE] = template.ifBlank { FilenameTemplateParser.DEFAULT_TEMPLATE }
        }
    }

    suspend fun setCaptureLabel(label: String) {
        dataStore.edit { it[Keys.CAPTURE_LABEL] = label.ifBlank { "Screen" } }
    }

    suspend fun setSeparateAudioTracks(enabled: Boolean) {
        dataStore.edit { it[Keys.SEPARATE_AUDIO_TRACKS] = enabled }
    }

    suspend fun setNotificationCloseEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATION_CLOSE_ENABLED] = enabled }
    }

    suspend fun setStandbyNotificationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.STANDBY_NOTIFICATION_ENABLED] = enabled }
    }

    suspend fun setAutoStopLowStorage(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_STOP_LOW_STORAGE] = enabled }
    }

    suspend fun setLowStorageThresholdMb(mb: Int) {
        dataStore.edit { it[Keys.LOW_STORAGE_THRESHOLD_MB] = mb.coerceIn(50, 2000) }
    }

    suspend fun setPauseOnIncomingCall(enabled: Boolean) {
        dataStore.edit { it[Keys.PAUSE_ON_INCOMING_CALL] = enabled }
    }

    suspend fun setFacecamEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.FACECAM_ENABLED] = enabled }
    }

    suspend fun updateFacecamConfig(transform: (FacecamConfig) -> FacecamConfig) {
        dataStore.edit { prefs ->
            val current = parseFacecamConfig(prefs)
            writeFacecamToMutablePrefs(prefs, transform(current).clamped())
        }
    }

    suspend fun saveFacecamPositionAndSize(
        xPercent: Float,
        yPercent: Float,
        sizePercent: Float,
        cornerSnap: FacecamCornerSnap
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.FACECAM_X_PERCENT] = xPercent.coerceIn(0f, 1f)
            prefs[Keys.FACECAM_Y_PERCENT] = yPercent.coerceIn(0f, 1f)
            prefs[Keys.FACECAM_SIZE_PERCENT] = sizePercent.coerceIn(
                FacecamConfig.MIN_SIZE_PERCENT,
                FacecamConfig.MAX_SIZE_PERCENT
            )
            prefs[Keys.FACECAM_CORNER_SNAP] = cornerSnap.name
        }
    }

    suspend fun setSaveFolder(folderName: String) {
        val clean = FilenameTemplateParser.sanitizeSegment(folderName, fallback = "Captura")
        dataStore.edit { it[Keys.SAVE_FOLDER] = clean }
    }

    suspend fun setAutoDeleteEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_DELETE_ENABLED] = enabled }
    }

    suspend fun setAutoDeleteDays(days: Int) {
        dataStore.edit { it[Keys.AUTO_DELETE_DAYS] = days.coerceIn(1, 365) }
    }

    suspend fun updateWatermarkConfig(transform: (WatermarkConfig) -> WatermarkConfig) {
        val current = watermarkConfig.first()
        saveWatermarkConfig(transform(current))
    }

    suspend fun setLibraryGridMode(isGrid: Boolean) {
        dataStore.edit { it[Keys.LIBRARY_GRID_MODE] = isGrid }
    }

    suspend fun setOverlayEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.OVERLAY_ENABLED] = enabled }
    }

    suspend fun updateOverlayConfig(transform: (OverlayConfig) -> OverlayConfig) {
        val current = overlayConfigFlowSnapshot()
        saveOverlayConfig(transform(current))
    }

    suspend fun saveOverlayPosition(isLandscape: Boolean, xFraction: Float, yFraction: Float) {
        dataStore.edit { prefs ->
            if (isLandscape) {
                prefs[Keys.OVERLAY_LANDSCAPE_X] = xFraction.coerceIn(0f, 1f)
                prefs[Keys.OVERLAY_LANDSCAPE_Y] = yFraction.coerceIn(0f, 1f)
            } else {
                prefs[Keys.OVERLAY_PORTRAIT_X] = xFraction.coerceIn(0f, 1f)
                prefs[Keys.OVERLAY_PORTRAIT_Y] = yFraction.coerceIn(0f, 1f)
            }
        }
    }

    suspend fun resetOverlayDefaults(keepEnabled: Boolean) {
        saveOverlayConfig(OverlayConfig(enabled = keepEnabled))
    }

    suspend fun restoreFromSnapshot(snapshot: FullSettingsSnapshot) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = snapshot.themeConfig.themeMode.name
            prefs[Keys.ACCENT_PRESET] = snapshot.themeConfig.accentPreset.name
            prefs[Keys.CUSTOM_ACCENT_HEX] = snapshot.themeConfig.customAccentHex
            prefs[Keys.CUSTOM_SECONDARY_HEX] = snapshot.themeConfig.customSecondaryHex
            prefs[Keys.FONT_CHOICE] = snapshot.themeConfig.fontChoice.name
            prefs[Keys.APP_ICON] = snapshot.themeConfig.appIcon.name

            val rec = snapshot.recordingSettings
            prefs[Keys.VIDEO_CODEC] = rec.codec.name
            prefs[Keys.VIDEO_CONTAINER] = rec.container.name
            prefs[Keys.RESOLUTION_TIER] = rec.resolution.name
            prefs[Keys.CUSTOM_WIDTH] = RecordingSettings.roundToEven(rec.customWidth)
            prefs[Keys.CUSTOM_HEIGHT] = RecordingSettings.roundToEven(rec.customHeight)
            prefs[Keys.TARGET_FPS] = rec.fps.coerceIn(15, 120)
            prefs[Keys.BITRATE_MBPS] = rec.bitrateMbps.coerceIn(1f, 100f)
            prefs[Keys.BITRATE_MODE] = rec.bitrateMode.name
            prefs[Keys.ORIENTATION] = rec.orientation.name
            prefs[Keys.KEYFRAME_INTERVAL] = rec.keyframeIntervalSec.coerceIn(1, 10)
            prefs[Keys.AUDIO_SOURCE_MODE] = rec.audioSourceMode.name
            prefs[Keys.INTERNAL_AUDIO_GAIN] = rec.internalAudioGain.coerceIn(0f, 2f)
            prefs[Keys.MIC_AUDIO_GAIN] = rec.micAudioGain.coerceIn(0f, 2f)
            prefs[Keys.NOISE_SUPPRESSION] = rec.noiseSuppression
            prefs[Keys.AUDIO_SAMPLE_RATE_HZ] = if (rec.audioSampleRateHz == AudioSampleRate.HZ_44100.hz) {
                AudioSampleRate.HZ_44100.hz
            } else {
                AudioSampleRate.HZ_48000.hz
            }
            prefs[Keys.COUNTDOWN_SECONDS] = rec.countdownSeconds.coerceIn(0, 10)
            prefs[Keys.FILENAME_TEMPLATE] = rec.filenameTemplate.ifBlank { FilenameTemplateParser.DEFAULT_TEMPLATE }
            prefs[Keys.CAPTURE_LABEL] = rec.captureLabel.ifBlank { "Screen" }
            prefs[Keys.SEPARATE_AUDIO_TRACKS] = rec.separateAudioTracks
            prefs[Keys.NOTIFICATION_CLOSE_ENABLED] = rec.notificationCloseEnabled
            prefs[Keys.STANDBY_NOTIFICATION_ENABLED] = rec.standbyNotificationEnabled
            prefs[Keys.AUTO_STOP_LOW_STORAGE] = rec.autoStopLowStorageEnabled
            prefs[Keys.LOW_STORAGE_THRESHOLD_MB] = rec.lowStorageThresholdMb.coerceIn(50, 2000)
            prefs[Keys.PAUSE_ON_INCOMING_CALL] = rec.pauseOnIncomingCall
            prefs[Keys.FACECAM_ENABLED] = rec.facecamEnabled
            writeFacecamToMutablePrefs(prefs, rec.facecamConfig.clamped())

            val storage = snapshot.storageSettings
            prefs[Keys.SAVE_FOLDER] = FilenameTemplateParser.sanitizeSegment(storage.saveFolder, "Captura")
            prefs[Keys.AUTO_DELETE_ENABLED] = storage.autoDeleteEnabled
            prefs[Keys.AUTO_DELETE_DAYS] = storage.autoDeleteDays.coerceIn(1, 365)

            val wm = snapshot.watermarkConfig
            prefs[Keys.WATERMARK_MODE] = wm.mode.name
            prefs[Keys.WATERMARK_TEXT] = wm.text
            if (wm.imageUri != null) prefs[Keys.WATERMARK_IMAGE_URI] = wm.imageUri else prefs.remove(Keys.WATERMARK_IMAGE_URI)
            prefs[Keys.WATERMARK_POSITION] = wm.position.name
            prefs[Keys.WATERMARK_OPACITY] = wm.opacity.coerceIn(0.1f, 1f)
            prefs[Keys.WATERMARK_TEXT_SIZE_SP] = wm.textSizeSp.coerceIn(10f, 32f)

            writeOverlayToMutablePrefs(prefs, snapshot.overlayConfig)
        }
    }

    suspend fun resetAllSettings(preserveOnboarding: Boolean = true) {
        val wasOnboarded = onboardingDone.first()
        val wasPermsDone = permissionsSetupDone.first()
        dataStore.edit { prefs ->
            prefs.clear()
            if (preserveOnboarding) {
                prefs[Keys.ONBOARDING_DONE] = wasOnboarded
                prefs[Keys.PERMISSIONS_SETUP_DONE] = wasPermsDone
            }
        }
    }

    private fun parseThemeConfig(prefs: Preferences): ThemeConfig {
        val mode = prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.DARK

        val preset = AccentPreset.fromStoredName(prefs[Keys.ACCENT_PRESET])
        val customHex = prefs[Keys.CUSTOM_ACCENT_HEX] ?: preset.colorHex
        val customSecHex = prefs[Keys.CUSTOM_SECONDARY_HEX] ?: preset.secondaryHex

        val font = prefs[Keys.FONT_CHOICE]?.let { name ->
            FontChoice.entries.firstOrNull { it.name == name }
        } ?: FontChoice.SORA

        val appIcon = prefs[Keys.APP_ICON]?.let { name ->
            AppIconOption.entries.firstOrNull { it.name == name }
        } ?: AppIconOption.DEFAULT

        return ThemeConfig(
            themeMode = mode,
            accentPreset = preset,
            customAccentHex = customHex,
            customSecondaryHex = customSecHex,
            fontChoice = font,
            appIcon = appIcon
        )
    }

    private fun parseFacecamConfig(prefs: Preferences): FacecamConfig {
        val shape = prefs[Keys.FACECAM_SHAPE]?.let { name ->
            FacecamShape.entries.firstOrNull { it.name == name }
        } ?: FacecamShape.CIRCLE
        val cornerSnap = prefs[Keys.FACECAM_CORNER_SNAP]?.let { name ->
            FacecamCornerSnap.entries.firstOrNull { it.name == name }
        } ?: FacecamCornerSnap.TOP_RIGHT

        return FacecamConfig(
            xPercent = (prefs[Keys.FACECAM_X_PERCENT] ?: 0.74f).coerceIn(0f, 1f),
            yPercent = (prefs[Keys.FACECAM_Y_PERCENT] ?: 0.04f).coerceIn(0f, 1f),
            sizePercent = (prefs[Keys.FACECAM_SIZE_PERCENT] ?: 0.22f)
                .coerceIn(FacecamConfig.MIN_SIZE_PERCENT, FacecamConfig.MAX_SIZE_PERCENT),
            shape = shape,
            borderColorHex = prefs[Keys.FACECAM_BORDER_COLOR] ?: 0xFF00E5FF,
            borderWidthDp = (prefs[Keys.FACECAM_BORDER_WIDTH_DP] ?: 2.5f).coerceIn(0f, 8f),
            opacity = (prefs[Keys.FACECAM_OPACITY] ?: 1.0f).coerceIn(0.25f, 1f),
            mirrored = prefs[Keys.FACECAM_MIRRORED] ?: true,
            cornerSnap = cornerSnap
        )
    }

    private fun writeFacecamToMutablePrefs(prefs: MutablePreferences, fc: FacecamConfig) {
        prefs[Keys.FACECAM_X_PERCENT] = fc.xPercent.coerceIn(0f, 1f)
        prefs[Keys.FACECAM_Y_PERCENT] = fc.yPercent.coerceIn(0f, 1f)
        prefs[Keys.FACECAM_SIZE_PERCENT] = fc.sizePercent.coerceIn(
            FacecamConfig.MIN_SIZE_PERCENT,
            FacecamConfig.MAX_SIZE_PERCENT
        )
        prefs[Keys.FACECAM_SHAPE] = fc.shape.name
        prefs[Keys.FACECAM_BORDER_COLOR] = fc.borderColorHex
        prefs[Keys.FACECAM_BORDER_WIDTH_DP] = fc.borderWidthDp.coerceIn(0f, 8f)
        prefs[Keys.FACECAM_OPACITY] = fc.opacity.coerceIn(0.25f, 1f)
        prefs[Keys.FACECAM_MIRRORED] = fc.mirrored
        prefs[Keys.FACECAM_CORNER_SNAP] = fc.cornerSnap.name
    }

    private fun parseRecordingSettings(prefs: Preferences): RecordingSettings {
        val rawTemplate = prefs[Keys.FILENAME_TEMPLATE]
        val cleanTemplate = when {
            rawTemplate.isNullOrBlank() -> FilenameTemplateParser.DEFAULT_TEMPLATE
            rawTemplate.contains("{game}", ignoreCase = true) -> FilenameTemplateParser.DEFAULT_TEMPLATE
            else -> rawTemplate
        }
        return RecordingSettings(
            codec = prefs[Keys.VIDEO_CODEC]?.let { name ->
                VideoCodec.entries.firstOrNull { it.name == name }
            } ?: VideoCodec.H264,
            container = prefs[Keys.VIDEO_CONTAINER]?.let { name ->
                VideoContainer.entries.firstOrNull { it.name == name }
            } ?: VideoContainer.MP4,
            resolution = prefs[Keys.RESOLUTION_TIER]?.let { name ->
                ResolutionTier.entries.firstOrNull { it.name == name }
            } ?: ResolutionTier.FHD_1080,
            customWidth = RecordingSettings.roundToEven(prefs[Keys.CUSTOM_WIDTH] ?: 1920),
            customHeight = RecordingSettings.roundToEven(prefs[Keys.CUSTOM_HEIGHT] ?: 1080),
            fps = (prefs[Keys.TARGET_FPS] ?: 60).coerceIn(15, 120),
            bitrateMbps = (prefs[Keys.BITRATE_MBPS] ?: 20f).coerceIn(1f, 100f),
            bitrateMode = prefs[Keys.BITRATE_MODE]?.let { name ->
                BitrateMode.entries.firstOrNull { it.name == name }
            } ?: BitrateMode.VBR,
            orientation = prefs[Keys.ORIENTATION]?.let { name ->
                RecordingOrientation.entries.firstOrNull { it.name == name }
            } ?: RecordingOrientation.ORIGINAL,
            keyframeIntervalSec = (prefs[Keys.KEYFRAME_INTERVAL] ?: 1).coerceIn(1, 10),
            audioSourceMode = prefs[Keys.AUDIO_SOURCE_MODE]?.let { name ->
                AudioSourceMode.entries.firstOrNull { it.name == name }
            } ?: AudioSourceMode.BOTH,
            internalAudioGain = prefs[Keys.INTERNAL_AUDIO_GAIN] ?: 1.0f,
            micAudioGain = prefs[Keys.MIC_AUDIO_GAIN] ?: 0.85f,
            noiseSuppression = prefs[Keys.NOISE_SUPPRESSION] ?: true,
            audioSampleRateHz = prefs[Keys.AUDIO_SAMPLE_RATE_HZ] ?: AudioSampleRate.HZ_48000.hz,
            countdownSeconds = prefs[Keys.COUNTDOWN_SECONDS] ?: 3,
            filenameTemplate = cleanTemplate,
            captureLabel = prefs[Keys.CAPTURE_LABEL] ?: "Screen",
            separateAudioTracks = prefs[Keys.SEPARATE_AUDIO_TRACKS] ?: true,
            notificationCloseEnabled = prefs[Keys.NOTIFICATION_CLOSE_ENABLED] ?: true,
            standbyNotificationEnabled = prefs[Keys.STANDBY_NOTIFICATION_ENABLED] ?: false,
            autoStopLowStorageEnabled = prefs[Keys.AUTO_STOP_LOW_STORAGE] ?: true,
            lowStorageThresholdMb = prefs[Keys.LOW_STORAGE_THRESHOLD_MB] ?: 100,
            pauseOnIncomingCall = prefs[Keys.PAUSE_ON_INCOMING_CALL] ?: true,
            facecamEnabled = prefs[Keys.FACECAM_ENABLED] ?: false,
            facecamConfig = parseFacecamConfig(prefs)
        )
    }

    private fun parseWatermarkConfig(prefs: Preferences): WatermarkConfig {
        return WatermarkConfig(
            mode = prefs[Keys.WATERMARK_MODE]?.let { name ->
                WatermarkMode.entries.firstOrNull { it.name == name }
            } ?: WatermarkMode.NONE,
            text = prefs[Keys.WATERMARK_TEXT] ?: "",
            imageUri = prefs[Keys.WATERMARK_IMAGE_URI],
            position = prefs[Keys.WATERMARK_POSITION]?.let { name ->
                WatermarkPosition.entries.firstOrNull { it.name == name }
            } ?: WatermarkPosition.BOTTOM_RIGHT,
            opacity = prefs[Keys.WATERMARK_OPACITY] ?: 0.75f,
            textSizeSp = prefs[Keys.WATERMARK_TEXT_SIZE_SP] ?: 14f
        )
    }

    private fun parseStorageSettings(prefs: Preferences): StorageSettings {
        return StorageSettings(
            saveFolder = prefs[Keys.SAVE_FOLDER] ?: "Captura",
            autoDeleteEnabled = prefs[Keys.AUTO_DELETE_ENABLED] ?: false,
            autoDeleteDays = prefs[Keys.AUTO_DELETE_DAYS] ?: 30
        )
    }

    private fun parseOverlayConfig(prefs: Preferences): OverlayConfig {
        val parsedOrder = prefs[Keys.OVERLAY_BUTTON_ORDER]
            ?.split(",")
            ?.mapNotNull { token -> OverlayAction.entries.firstOrNull { it.name == token } }
            ?.let { list ->
                val missing = OverlayAction.entries.filter { it !in list }
                (list + missing).distinct()
            }
            ?: OverlayAction.entries

        val parsedEnabled = prefs[Keys.OVERLAY_ENABLED_BUTTONS]
            ?.split(",")
            ?.mapNotNull { token -> OverlayAction.entries.firstOrNull { it.name == token } }
            ?.toSet()
            ?: OverlayAction.entries.toSet()

        return OverlayConfig(
            enabled = prefs[Keys.OVERLAY_ENABLED] ?: false,
            bubbleSizeDp = prefs[Keys.OVERLAY_BUBBLE_SIZE] ?: 58f,
            opacity = prefs[Keys.OVERLAY_OPACITY] ?: 0.92f,
            customAccentHex = prefs[Keys.OVERLAY_ACCENT_HEX],
            iconStyle = prefs[Keys.OVERLAY_ICON_STYLE]?.let { name ->
                OverlayIconStyle.entries.firstOrNull { it.name == name }
            } ?: OverlayIconStyle.NEON_RING,
            buttonOrder = parsedOrder,
            enabledButtons = parsedEnabled,
            timerStyle = prefs[Keys.OVERLAY_TIMER_STYLE]?.let { name ->
                OverlayTimerStyle.entries.firstOrNull { it.name == name }
            } ?: OverlayTimerStyle.PILL,
            expandDirection = prefs[Keys.OVERLAY_EXPAND_DIRECTION]?.let { name ->
                OverlayExpandDirection.entries.firstOrNull { it.name == name }
            } ?: OverlayExpandDirection.RADIAL,
            handedness = prefs[Keys.OVERLAY_HANDEDNESS]?.let { name ->
                OverlayHandedness.entries.firstOrNull { it.name == name }
            } ?: OverlayHandedness.RIGHT,
            idleAutoHideEnabled = prefs[Keys.OVERLAY_IDLE_HIDE_ENABLED] ?: true,
            idleAutoHideSeconds = prefs[Keys.OVERLAY_IDLE_HIDE_SECONDS] ?: 5,
            hideDuringRecording = prefs[Keys.OVERLAY_HIDE_DURING_RECORDING] ?: false,
            excludeFromRecording = prefs[Keys.OVERLAY_EXCLUDE_FROM_RECORDING] ?: true,
            shakeToStopEnabled = prefs[Keys.SHAKE_TO_STOP_ENABLED] ?: false,
            shakeSensitivityG = prefs[Keys.SHAKE_SENSITIVITY_G] ?: 1.8f,
            portraitXFraction = prefs[Keys.OVERLAY_PORTRAIT_X] ?: 1.0f,
            portraitYFraction = prefs[Keys.OVERLAY_PORTRAIT_Y] ?: 0.35f,
            landscapeXFraction = prefs[Keys.OVERLAY_LANDSCAPE_X] ?: 1.0f,
            landscapeYFraction = prefs[Keys.OVERLAY_LANDSCAPE_Y] ?: 0.30f
        )
    }

    private suspend fun saveWatermarkConfig(config: WatermarkConfig) {
        dataStore.edit { prefs ->
            prefs[Keys.WATERMARK_MODE] = config.mode.name
            prefs[Keys.WATERMARK_TEXT] = config.text
            if (config.imageUri != null) {
                prefs[Keys.WATERMARK_IMAGE_URI] = config.imageUri
            } else {
                prefs.remove(Keys.WATERMARK_IMAGE_URI)
            }
            prefs[Keys.WATERMARK_POSITION] = config.position.name
            prefs[Keys.WATERMARK_OPACITY] = config.opacity.coerceIn(0.1f, 1f)
            prefs[Keys.WATERMARK_TEXT_SIZE_SP] = config.textSizeSp.coerceIn(10f, 32f)
        }
    }

    private suspend fun overlayConfigFlowSnapshot(): OverlayConfig {
        var result = OverlayConfig()
        dataStore.edit { prefs ->
            result = parseOverlayConfig(prefs)
        }
        return result
    }

    private suspend fun saveOverlayConfig(config: OverlayConfig) {
        dataStore.edit { prefs ->
            writeOverlayToMutablePrefs(prefs, config)
        }
    }

    private fun writeOverlayToMutablePrefs(
        prefs: MutablePreferences,
        config: OverlayConfig
    ) {
        prefs[Keys.OVERLAY_ENABLED] = config.enabled
        prefs[Keys.OVERLAY_BUBBLE_SIZE] = config.bubbleSizeDp.coerceIn(44f, 84f)
        prefs[Keys.OVERLAY_OPACITY] = config.opacity.coerceIn(0.3f, 1f)
        if (config.customAccentHex != null) {
            prefs[Keys.OVERLAY_ACCENT_HEX] = config.customAccentHex
        } else {
            prefs.remove(Keys.OVERLAY_ACCENT_HEX)
        }
        prefs[Keys.OVERLAY_ICON_STYLE] = config.iconStyle.name
        prefs[Keys.OVERLAY_BUTTON_ORDER] = config.buttonOrder.joinToString(",") { it.name }
        prefs[Keys.OVERLAY_ENABLED_BUTTONS] = config.enabledButtons.joinToString(",") { it.name }
        prefs[Keys.OVERLAY_TIMER_STYLE] = config.timerStyle.name
        prefs[Keys.OVERLAY_EXPAND_DIRECTION] = config.expandDirection.name
        prefs[Keys.OVERLAY_HANDEDNESS] = config.handedness.name
        prefs[Keys.OVERLAY_IDLE_HIDE_ENABLED] = config.idleAutoHideEnabled
        prefs[Keys.OVERLAY_IDLE_HIDE_SECONDS] = config.idleAutoHideSeconds.coerceIn(2, 20)
        prefs[Keys.OVERLAY_HIDE_DURING_RECORDING] = config.hideDuringRecording
        prefs[Keys.OVERLAY_EXCLUDE_FROM_RECORDING] = config.excludeFromRecording
        prefs[Keys.SHAKE_TO_STOP_ENABLED] = config.shakeToStopEnabled
        prefs[Keys.SHAKE_SENSITIVITY_G] = config.shakeSensitivityG.coerceIn(1.1f, 3.5f)
        prefs[Keys.OVERLAY_PORTRAIT_X] = config.portraitXFraction.coerceIn(0f, 1f)
        prefs[Keys.OVERLAY_PORTRAIT_Y] = config.portraitYFraction.coerceIn(0f, 1f)
        prefs[Keys.OVERLAY_LANDSCAPE_X] = config.landscapeXFraction.coerceIn(0f, 1f)
        prefs[Keys.OVERLAY_LANDSCAPE_Y] = config.landscapeYFraction.coerceIn(0f, 1f)
    }
}
