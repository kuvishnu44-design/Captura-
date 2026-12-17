package com.brand.gamerec.recorder.editor

import com.brand.gamerec.settings.VideoCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class EditorTool(val label: String) {
    TRIM("Trim"),
    SPLIT("Split"),
    MERGE("Merge"),
    CROP("Crop"),
    ROTATE_FLIP("Rotate"),
    SPEED("Speed"),
    VOLUME("Volume"),
    MUTE("Mute"),
    TEXT("Text"),
    STICKER("Stickers"),
    FILTERS("Filters"),
    FADE("Fade"),
    MUSIC("Music"),
    EXTRACT_AUDIO("Audio"),
    SCREENSHOT("Frame")
}

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    RATIO_4_5("4:5", 4f / 5f)
}

@Serializable
data class EditorSegment(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val label: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs
) {
    val activeDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(250L)
}

@Serializable
data class EditorTextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val colorHex: Long = 0xFFFFFFFF,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.22f,
    val scale: Float = 1.0f,
    val hasPillBackground: Boolean = true
)

@Serializable
data class EditorStickerOverlay(
    val id: String = UUID.randomUUID().toString(),
    val emoji: String,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val scale: Float = 1.0f
)

@Serializable
data class ColorFilterConfig(
    val brightness: Float = 0f, // -0.5f .. 0.5f
    val contrast: Float = 0f,   // -0.5f .. 0.5f
    val saturation: Float = 0f  // -1.0f .. 1.0f
) {
    val isNeutral: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f
}

@Serializable
data class CropConfig(
    val preset: CropAspectPreset = CropAspectPreset.FREE,
    val leftFraction: Float = 0f,   // 0..0.8
    val topFraction: Float = 0f,    // 0..0.8
    val rightFraction: Float = 1f,  // 0.2..1
    val bottomFraction: Float = 1f  // 0.2..1
) {
    val isIdentity: Boolean
        get() = preset == CropAspectPreset.FREE &&
            leftFraction <= 0.001f &&
            topFraction <= 0.001f &&
            rightFraction >= 0.999f &&
            bottomFraction >= 0.999f
}

@Serializable
data class EditorProject(
    val recordingId: Long,
    val segments: List<EditorSegment>,
    val crop: CropConfig = CropConfig(),
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val speed: Float = 1.0f, // 0.25x .. 4.0x
    val internalVolume: Float = 1.0f, // 0f .. 2f
    val micVolume: Float = 1.0f, // 0f .. 2f
    val muted: Boolean = false,
    val textOverlays: List<EditorTextOverlay> = emptyList(),
    val stickers: List<EditorStickerOverlay> = emptyList(),
    val filter: ColorFilterConfig = ColorFilterConfig(),
    val fadeInMs: Int = 0, // 0 .. 3000
    val fadeOutMs: Int = 0, // 0 .. 3000
    val musicUri: String? = null,
    val musicLabel: String? = null,
    val musicVolume: Float = 0.7f
) {
    val rawTotalDurationMs: Long
        get() = segments.sumOf { it.activeDurationMs }.coerceAtLeast(250L)

    val effectiveDurationMs: Long
        get() = (rawTotalDurationMs / speed.coerceIn(0.25f, 4.0f)).roundToLong().coerceAtLeast(250L)

    fun toJson(): String = editorProjectJson.encodeToString(serializer(), this)

    companion object {
        private val editorProjectJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun fromJson(raw: String): Result<EditorProject> = runCatching {
            editorProjectJson.decodeFromString(serializer(), raw)
        }
    }
}

class EditorUndoRedoHistory(
    private val maxDepth: Int = 40
) {
    private val undoStack = ArrayDeque<EditorProject>()
    private val redoStack = ArrayDeque<EditorProject>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun pushState(previousState: EditorProject) {
        if (undoStack.lastOrNull() == previousState) return
        if (undoStack.size >= maxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(previousState)
        redoStack.clear()
    }

    fun undo(current: EditorProject): EditorProject? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: EditorProject): EditorProject? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}

enum class ExportResolution(val label: String, val shortSidePx: Int, val longSidePx: Int) {
    P480("480p", 480, 854),
    P720("720p", 720, 1280),
    P1080("1080p", 1080, 1920),
    P1440("1440p", 1440, 2560),
    UHD_4K("4K", 2160, 3840),
    CUSTOM("Custom", 0, 0)
}

enum class ExportPreset(val label: String, val subtitle: String) {
    SOCIAL_1080P30("Social (1080p/30)", "Balanced for Reels, Shorts & TikTok"),
    HIGH_QUALITY("High Quality", "Max clarity 60 FPS archival export"),
    SMALL_SIZE("Small Size", "Compact 720p H.265 fast upload"),
    ORIGINAL("Original", "Matches source resolution, FPS & bitrate")
}

data class ExportConfig(
    val preset: ExportPreset = ExportPreset.HIGH_QUALITY,
    val resolution: ExportResolution = ExportResolution.P1080,
    val customWidth: Int = 1920,
    val customHeight: Int = 1080,
    val fps: Int = 60,
    val isCustomFps: Boolean = false,
    val bitrateMbps: Float = 18f,
    val codec: VideoCodec = VideoCodec.H264,
    val audioBitrateKbps: Int = 192,
    val formatLabel: String = "MP4"
) {
    fun resolveOutputDimensions(sourceWidth: Int, sourceHeight: Int): Pair<Int, Int> {
        if (resolution == ExportResolution.CUSTOM) {
            return roundToEven(customWidth) to roundToEven(customHeight)
        }
        val landscape = sourceWidth >= sourceHeight
        val targetW = if (landscape) resolution.longSidePx else resolution.shortSidePx
        val targetH = if (landscape) resolution.shortSidePx else resolution.longSidePx
        return roundToEven(targetW) to roundToEven(targetH)
    }

    fun estimatedFileSizeBytes(durationMs: Long): Long {
        val sec = (durationMs.coerceAtLeast(250L) / 1000.0)
        val totalBps = (bitrateMbps * 1_000_000.0) + (audioBitrateKbps * 1_000.0)
        val codecFactor = if (codec == VideoCodec.H265) 0.92 else 1.0
        return ((totalBps * sec / 8.0) * codecFactor).roundToLong().coerceAtLeast(1024L)
    }

    companion object {
        val standardFpsChoices = listOf(24, 30, 45, 60, 90, 120)
        val audioBitrateChoicesKbps = listOf(96, 128, 192, 256, 320)

        fun roundToEven(value: Int): Int {
            val clamped = value.coerceIn(240, 4096)
            return clamped - (clamped and 1)
        }

        fun fromPreset(
            preset: ExportPreset,
            sourceWidth: Int,
            sourceHeight: Int,
            sourceFps: Int,
            sourceBitrateBps: Int,
            sourceCodecLabel: String
        ): ExportConfig {
            return when (preset) {
                ExportPreset.SOCIAL_1080P30 -> ExportConfig(
                    preset = preset,
                    resolution = ExportResolution.P1080,
                    customWidth = 1080,
                    customHeight = 1920,
                    fps = 30,
                    isCustomFps = false,
                    bitrateMbps = 10f,
                    codec = VideoCodec.H264,
                    audioBitrateKbps = 192
                )
                ExportPreset.HIGH_QUALITY -> ExportConfig(
                    preset = preset,
                    resolution = matchTierForSource(sourceWidth, sourceHeight).coerceAtLeastHeight(ExportResolution.P1080),
                    customWidth = roundToEven(sourceWidth.takeIf { it > 0 } ?: 1920),
                    customHeight = roundToEven(sourceHeight.takeIf { it > 0 } ?: 1080),
                    fps = sourceFps.coerceIn(30, 120),
                    isCustomFps = sourceFps !in standardFpsChoices,
                    bitrateMbps = 28f,
                    codec = VideoCodec.H265,
                    audioBitrateKbps = 256
                )
                ExportPreset.SMALL_SIZE -> ExportConfig(
                    preset = preset,
                    resolution = ExportResolution.P720,
                    customWidth = 1280,
                    customHeight = 720,
                    fps = 30,
                    isCustomFps = false,
                    bitrateMbps = 5f,
                    codec = VideoCodec.H265,
                    audioBitrateKbps = 128
                )
                ExportPreset.ORIGINAL -> {
                    val tier = matchTierForSource(sourceWidth, sourceHeight)
                    val srcMbps = (sourceBitrateBps / 1_000_000f).takeIf { it >= 1f } ?: 18f
                    val srcCodec = if (sourceCodecLabel.contains("265", ignoreCase = true) ||
                        sourceCodecLabel.contains("HEVC", ignoreCase = true)
                    ) VideoCodec.H265 else VideoCodec.H264
                    val clampedFps = sourceFps.coerceIn(15, 120)
                    ExportConfig(
                        preset = preset,
                        resolution = tier,
                        customWidth = roundToEven(sourceWidth.takeIf { it > 0 } ?: 1920),
                        customHeight = roundToEven(sourceHeight.takeIf { it > 0 } ?: 1080),
                        fps = clampedFps,
                        isCustomFps = clampedFps !in standardFpsChoices,
                        bitrateMbps = ((srcMbps * 10).roundToInt() / 10f).coerceIn(1f, 80f),
                        codec = srcCodec,
                        audioBitrateKbps = 192
                    )
                }
            }
        }

        private fun matchTierForSource(w: Int, h: Int): ExportResolution {
            val shortSide = minOf(w, h)
            return when {
                shortSide <= 0 -> ExportResolution.P1080
                shortSide <= 500 -> ExportResolution.P480
                shortSide <= 760 -> ExportResolution.P720
                shortSide <= 1120 -> ExportResolution.P1080
                shortSide <= 1500 -> ExportResolution.P1440
                shortSide >= 2000 -> ExportResolution.UHD_4K
                else -> ExportResolution.CUSTOM
            }
        }

        private fun ExportResolution.coerceAtLeastHeight(minTier: ExportResolution): ExportResolution {
            return if (this.shortSidePx in 1 until minTier.shortSidePx) minTier else this
        }
    }
}
