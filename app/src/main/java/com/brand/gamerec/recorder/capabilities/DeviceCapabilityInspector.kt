package com.brand.gamerec.recorder.capabilities

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import com.brand.gamerec.settings.AudioSourceMode
import com.brand.gamerec.settings.BitrateMode
import com.brand.gamerec.settings.RecordingOrientation
import com.brand.gamerec.settings.RecordingSettings
import com.brand.gamerec.settings.ResolutionTier
import com.brand.gamerec.settings.VideoCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class CodecCapabilityProfile(
    val codec: VideoCodec,
    val codecName: String,
    val supportedResolutions: List<ResolutionTier>,
    val supportedFps: List<Int>,
    val maxFps: Int,
    val maxSupportedWidth: Int,
    val maxSupportedHeight: Int,
    val minSupportedWidth: Int,
    val minSupportedHeight: Int,
    val minBitrateMbps: Float,
    val maxBitrateMbps: Float,
    val supportsCbr: Boolean,
    val widthAlignment: Int,
    val heightAlignment: Int
)

data class ResolutionValidationResult(
    val roundedWidth: Int,
    val roundedHeight: Int,
    val isSupported: Boolean,
    val reason: String? = null
)

data class FpsSupportInfo(
    val fps: Int,
    val encoderSupported: Boolean,
    val encoderReason: String? = null,
    val exceedsDisplayRefresh: Boolean = false,
    val displayNote: String? = null
)

data class EffectiveOutputSummary(
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateMbps: Float,
    val bitrateMode: BitrateMode,
    val codec: VideoCodec,
    val codecFallbackActive: Boolean,
    val orientation: RecordingOrientation,
    val estimatedMbPerMinute: Float,
    val displayRefreshNote: String?
) {
    val compactLabel: String
        get() = "${width}×${height} @ $fps fps • ${bitrateMbps.roundToInt()} Mbps • ${codec.label} • ${orientation.label}"

    val estimatedSizeLabel: String
        get() = String.format(Locale.US, "~%.1f MB/min", estimatedMbPerMinute)
}

data class DeviceCapabilities(
    val supportedCodecs: List<VideoCodec> = listOf(VideoCodec.H264),
    val codecProfiles: Map<VideoCodec, CodecCapabilityProfile> = emptyMap(),
    val supportedResolutions: List<ResolutionTier> = listOf(ResolutionTier.SD_480, ResolutionTier.HD_720, ResolutionTier.FHD_1080),
    val supportedFps: List<Int> = listOf(24, 30, 45, 60),
    val supportedDisplayRefreshRatesHz: List<Int> = listOf(60),
    val activeDisplayRefreshHz: Int = 60,
    val maxDisplayRefreshHz: Int = 60,
    val nativeDisplayWidthPx: Int = 1080,
    val nativeDisplayHeightPx: Int = 1920,
    val minBitrateMbps: Float = 1f,
    val maxBitrateMbps: Float = 100f,
    val supportsCbr: Boolean = true
) {
    fun resolveCodecWithFallback(requested: VideoCodec): VideoCodec {
        return if (requested in supportedCodecs) requested else VideoCodec.H264
    }

    /**
     * Returns hardware-encoder supported FPS options WITHOUT capping at display refresh rate.
     */
    fun supportedFpsFor(codec: VideoCodec, resolution: ResolutionTier): List<Int> {
        val resolvedCodec = resolveCodecWithFallback(codec)
        val profile = codecProfiles[resolvedCodec]
        return (profile?.supportedFps ?: supportedFps).ifEmpty { listOf(30, 60) }
    }

    fun isPresetSupported(codec: VideoCodec, resolution: ResolutionTier, fps: Int): Boolean {
        val resolved = resolveCodecWithFallback(codec)
        if (codec == VideoCodec.H265 && VideoCodec.H265 !in supportedCodecs) return false
        val profile = codecProfiles[resolved] ?: return resolution in supportedResolutions && fps in supportedFps
        val resOk = resolution == ResolutionTier.NATIVE || resolution == ResolutionTier.CUSTOM || resolution in profile.supportedResolutions
        return resOk && fps in profile.supportedFps
    }

    fun validateCustomResolution(codec: VideoCodec, rawWidth: Int, rawHeight: Int): ResolutionValidationResult {
        val resolvedCodec = resolveCodecWithFallback(codec)
        val profile = codecProfiles[resolvedCodec]
        val alignW = (profile?.widthAlignment ?: 2).coerceAtLeast(2)
        val alignH = (profile?.heightAlignment ?: 2).coerceAtLeast(2)
        val clampedW = rawWidth.coerceIn(128, 7680)
        val clampedH = rawHeight.coerceIn(128, 7680)
        val evenW = alignEven(clampedW, alignW)
        val evenH = alignEven(clampedH, alignH)

        if (profile == null) {
            return ResolutionValidationResult(evenW, evenH, true, null)
        }
        val minW = profile.minSupportedWidth
        val maxW = profile.maxSupportedWidth
        val minH = profile.minSupportedHeight
        val maxH = profile.maxSupportedHeight

        val fitsNormal = evenW in minW..maxW && evenH in minH..maxH
        val fitsSwapped = evenH in minW..maxW && evenW in minH..maxH
        val supported = fitsNormal || fitsSwapped
        val reason = if (!supported) {
            "${resolvedCodec.label} encoder supports ${minW}×${minH} up to ${maxW}×${maxH}"
        } else {
            null
        }
        return ResolutionValidationResult(evenW, evenH, supported, reason)
    }

    fun checkFpsSupport(codec: VideoCodec, fps: Int): FpsSupportInfo {
        val resolvedCodec = resolveCodecWithFallback(codec)
        val profile = codecProfiles[resolvedCodec]
        val maxEncoderFps = profile?.maxFps ?: (supportedFps.maxOrNull() ?: 60)
        val encoderOk = if (profile != null) {
            fps <= maxEncoderFps && (fps in profile.supportedFps || fps !in listOf(90, 120) || maxEncoderFps >= fps)
        } else {
            fps <= 60
        }
        val encoderReason = if (!encoderOk) {
            "Encoder max is $maxEncoderFps fps (${resolvedCodec.label})"
        } else {
            null
        }
        val exceedsDisplay = fps > maxDisplayRefreshHz
        val displayNote = if (exceedsDisplay) {
            "Screen max refresh rate is ${maxDisplayRefreshHz}Hz — real capture can't exceed display refresh rate."
        } else if (fps > activeDisplayRefreshHz) {
            "Current display mode is ${activeDisplayRefreshHz}Hz (max ${maxDisplayRefreshHz}Hz) — real capture tracks live display refresh."
        } else {
            null
        }
        return FpsSupportInfo(
            fps = fps,
            encoderSupported = encoderOk,
            encoderReason = encoderReason,
            exceedsDisplayRefresh = exceedsDisplay,
            displayNote = displayNote
        )
    }

    private fun alignEven(value: Int, alignment: Int): Int {
        val step = if (alignment % 2 == 0) alignment else alignment * 2
        val rounded = ((value + step / 2) / step) * step
        return rounded.coerceAtLeast(step)
    }
}

data class ResolvedVideoConfig(
    val codec: VideoCodec,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateBps: Int,
    val bitrateMode: BitrateMode,
    val keyframeIntervalSec: Int,
    val orientation: RecordingOrientation = RecordingOrientation.ORIGINAL
)

@Singleton
class DeviceCapabilityInspector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val candidateFps = listOf(24, 30, 45, 60, 90, 120)

    fun inspect(): DeviceCapabilities {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val modeRates = display?.supportedModes
            ?.map { it.refreshRate.roundToInt().coerceAtLeast(24) }
            ?.distinct()
            ?.sorted()
            ?.ifEmpty { null }
            ?: listOf(display?.refreshRate?.roundToInt()?.coerceAtLeast(24) ?: 60)

        val activeModeRate = display?.mode?.refreshRate?.roundToInt()?.coerceAtLeast(24)
            ?: modeRates.maxOrNull()
            ?: 60
        val maxRefreshHz = modeRates.maxOrNull() ?: activeModeRate

        val (nativeW, nativeH) = readNativeDisplayPixels()

        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        val profiles = mutableMapOf<VideoCodec, CodecCapabilityProfile>()

        for (codec in VideoCodec.entries) {
            val encoderInfo = findBestEncoder(codecList, codec.mimeType) ?: continue
            val caps = runCatching { encoderInfo.getCapabilitiesForType(codec.mimeType) }.getOrNull() ?: continue
            val videoCaps = caps.videoCapabilities ?: continue
            val encoderCaps = caps.encoderCapabilities

            val supportedRes = ResolutionTier.presetList
                .filter { it != ResolutionTier.NATIVE && it != ResolutionTier.CUSTOM }
                .filter { tier ->
                    videoCaps.isSizeSupported(tier.longSidePx, tier.shortSidePx) ||
                        videoCaps.isSizeSupported(tier.shortSidePx, tier.longSidePx)
                }
                .ifEmpty { listOf(ResolutionTier.SD_480, ResolutionTier.HD_720) }

            val frameRangeUpper = videoCaps.supportedFrameRates.upper.coerceIn(30, 240)
            // Read actual encoder supported FPS without artificially capping at display refresh!
            val supportedRates = candidateFps.filter { fps ->
                val rangeAllows = fps <= frameRangeUpper
                val sizeAndRateOk = videoCaps.areSizeAndRateSupported(
                    ResolutionTier.HD_720.longSidePx,
                    ResolutionTier.HD_720.shortSidePx,
                    fps.toDouble()
                ) || videoCaps.areSizeAndRateSupported(
                    ResolutionTier.HD_720.shortSidePx,
                    ResolutionTier.HD_720.longSidePx,
                    fps.toDouble()
                )
                rangeAllows || sizeAndRateOk
            }.ifEmpty { listOf(24, 30, 60) }

            val minBps = videoCaps.bitrateRange.lower.coerceAtLeast(1_000_000)
            val maxBps = videoCaps.bitrateRange.upper.coerceAtMost(100_000_000)
            val supportsCbr = encoderCaps?.isBitrateModeSupported(
                MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
            ) ?: false

            profiles[codec] = CodecCapabilityProfile(
                codec = codec,
                codecName = encoderInfo.name,
                supportedResolutions = supportedRes,
                supportedFps = supportedRates,
                maxFps = maxOf(frameRangeUpper, supportedRates.maxOrNull() ?: 60),
                maxSupportedWidth = videoCaps.supportedWidths.upper,
                maxSupportedHeight = videoCaps.supportedHeights.upper,
                minSupportedWidth = videoCaps.supportedWidths.lower.coerceAtLeast(128),
                minSupportedHeight = videoCaps.supportedHeights.lower.coerceAtLeast(128),
                minBitrateMbps = (minBps / 1_000_000f).coerceAtLeast(1f),
                maxBitrateMbps = (maxBps / 1_000_000f).coerceAtMost(100f).coerceAtLeast(25f),
                supportsCbr = supportsCbr,
                widthAlignment = videoCaps.widthAlignment.coerceAtLeast(2),
                heightAlignment = videoCaps.heightAlignment.coerceAtLeast(2)
            )

            Log.i(
                TAG,
                "Codec ${codec.label} (${encoderInfo.name}): res=${supportedRes.map { it.label }}, " +
                    "encoderFps=$supportedRates (max=$frameRangeUpper), displayModes=${modeRates}Hz, cbr=$supportsCbr"
            )
        }

        val supportedCodecs = profiles.keys.toList().ifEmpty { listOf(VideoCodec.H264) }
        val primaryProfile = profiles[VideoCodec.H264] ?: profiles.values.firstOrNull()

        return DeviceCapabilities(
            supportedCodecs = supportedCodecs,
            codecProfiles = profiles,
            supportedResolutions = profiles.values
                .flatMap { it.supportedResolutions }
                .distinct()
                .ifEmpty { listOf(ResolutionTier.SD_480, ResolutionTier.HD_720, ResolutionTier.FHD_1080) },
            supportedFps = profiles.values
                .flatMap { it.supportedFps }
                .distinct()
                .sorted()
                .ifEmpty { listOf(24, 30, 45, 60) },
            supportedDisplayRefreshRatesHz = modeRates,
            activeDisplayRefreshHz = activeModeRate,
            maxDisplayRefreshHz = maxRefreshHz,
            nativeDisplayWidthPx = nativeW,
            nativeDisplayHeightPx = nativeH,
            minBitrateMbps = primaryProfile?.minBitrateMbps ?: 1f,
            maxBitrateMbps = 100f,
            supportsCbr = profiles.values.any { it.supportsCbr }
        )
    }

    fun resolveVideoConfig(
        settings: RecordingSettings,
        capabilities: DeviceCapabilities,
        displayWidth: Int = capabilities.nativeDisplayWidthPx,
        displayHeight: Int = capabilities.nativeDisplayHeightPx
    ): ResolvedVideoConfig {
        val codec = capabilities.resolveCodecWithFallback(settings.codec)
        val profile = capabilities.codecProfiles[codec]
        val alignW = (profile?.widthAlignment ?: 2).coerceAtLeast(2)
        val alignH = (profile?.heightAlignment ?: 2).coerceAtLeast(2)

        val safeDispW = displayWidth.takeIf { it > 0 } ?: capabilities.nativeDisplayWidthPx
        val safeDispH = displayHeight.takeIf { it > 0 } ?: capabilities.nativeDisplayHeightPx
        val isDisplayLandscape = safeDispW >= safeDispH
        val targetLandscape = when (settings.orientation) {
            RecordingOrientation.ORIGINAL,
            RecordingOrientation.AUTO -> isDisplayLandscape
            RecordingOrientation.LANDSCAPE -> true
            RecordingOrientation.PORTRAIT -> false
        }

        val (alignedW, alignedH) = when (settings.resolution) {
            ResolutionTier.NATIVE -> {
                val maxDisp = maxOf(safeDispW, safeDispH)
                val minDisp = minOf(safeDispW, safeDispH)
                val rawW = if (targetLandscape) maxDisp else minDisp
                val rawH = if (targetLandscape) minDisp else maxDisp
                alignEvenDimension(rawW, alignW) to alignEvenDimension(rawH, alignH)
            }

            ResolutionTier.CUSTOM -> {
                val validation = capabilities.validateCustomResolution(
                    codec = codec,
                    rawWidth = settings.customWidth,
                    rawHeight = settings.customHeight
                )
                val maxC = maxOf(validation.roundedWidth, validation.roundedHeight)
                val minC = minOf(validation.roundedWidth, validation.roundedHeight)
                when (settings.orientation) {
                    RecordingOrientation.PORTRAIT -> minC to maxC
                    RecordingOrientation.LANDSCAPE -> maxC to minC
                    RecordingOrientation.ORIGINAL,
                    RecordingOrientation.AUTO -> {
                        if (settings.customWidth == settings.customHeight) {
                            validation.roundedWidth to validation.roundedHeight
                        } else if (isDisplayLandscape) {
                            maxC to minC
                        } else {
                            minC to maxC
                        }
                    }
                }
            }

            else -> {
                val tier = if (profile != null && settings.resolution in profile.supportedResolutions) {
                    settings.resolution
                } else {
                    profile?.supportedResolutions?.lastOrNull() ?: settings.resolution
                }
                val rawAspect = maxOf(safeDispW, safeDispH).toFloat() / minOf(safeDispW, safeDispH).toFloat().coerceAtLeast(1f)
                val shortSide = tier.shortSidePx
                val longSide = (shortSide * rawAspect).roundToInt().coerceAtMost(tier.longSidePx)
                val rawW = if (targetLandscape) longSide else shortSide
                val rawH = if (targetLandscape) shortSide else longSide
                alignEvenDimension(rawW, alignW) to alignEvenDimension(rawH, alignH)
            }
        }

        val fpsSupport = capabilities.checkFpsSupport(codec, settings.fps)
        val effectiveFps = if (fpsSupport.encoderSupported) {
            settings.fps.coerceIn(15, 120)
        } else {
            capabilities.supportedFpsFor(codec, settings.resolution)
                .filter { it <= settings.fps }
                .maxOrNull()
                ?: 60
        }

        val minMbps = profile?.minBitrateMbps ?: capabilities.minBitrateMbps
        val clampedMbps = settings.bitrateMbps.coerceIn(minMbps, 100f)
        val bitrateBps = (clampedMbps * 1_000_000f).roundToInt()

        val bitrateMode = if (settings.bitrateMode == BitrateMode.CBR && (profile?.supportsCbr != false)) {
            BitrateMode.CBR
        } else {
            BitrateMode.VBR
        }

        return ResolvedVideoConfig(
            codec = codec,
            width = alignedW,
            height = alignedH,
            fps = effectiveFps,
            bitrateBps = bitrateBps,
            bitrateMode = bitrateMode,
            keyframeIntervalSec = settings.keyframeIntervalSec.coerceIn(1, 10),
            orientation = settings.orientation
        )
    }

    fun buildEffectiveSummary(
        settings: RecordingSettings,
        capabilities: DeviceCapabilities
    ): EffectiveOutputSummary {
        val resolved = resolveVideoConfig(settings, capabilities)
        val fpsCheck = capabilities.checkFpsSupport(resolved.codec, resolved.fps)
        val audioMbps = if (settings.audioSourceMode == AudioSourceMode.NONE) 0f else 0.192f
        val videoMbps = resolved.bitrateBps / 1_000_000f
        val mbPerMinute = ((videoMbps + audioMbps) * 60f) / 8f
        return EffectiveOutputSummary(
            width = resolved.width,
            height = resolved.height,
            fps = resolved.fps,
            bitrateMbps = videoMbps,
            bitrateMode = resolved.bitrateMode,
            codec = resolved.codec,
            codecFallbackActive = resolved.codec != settings.codec,
            orientation = settings.orientation,
            estimatedMbPerMinute = mbPerMinute,
            displayRefreshNote = fpsCheck.displayNote
        )
    }

    private fun readNativeDisplayPixels(): Pair<Int, Int> {
        val wm = context.getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width().coerceAtLeast(480) to bounds.height().coerceAtLeast(480)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.getRealMetrics(metrics)
            (metrics.widthPixels.takeIf { it > 0 } ?: 1080) to
                (metrics.heightPixels.takeIf { it > 0 } ?: 1920)
        }
    }

    private fun alignEvenDimension(value: Int, alignment: Int): Int {
        val evenAlign = if (alignment % 2 == 0) alignment else alignment * 2
        val safeAlign = evenAlign.coerceAtLeast(2)
        return (((value + safeAlign / 2) / safeAlign) * safeAlign).coerceAtLeast(safeAlign)
    }

    private fun findBestEncoder(
        codecInfos: Array<MediaCodecInfo>,
        mimeType: String
    ): MediaCodecInfo? {
        val encoders = codecInfos.filter { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
        }
        return encoders.firstOrNull { info ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated
            } else {
                !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                    !info.name.startsWith("c2.android.", ignoreCase = true)
            }
        } ?: encoders.firstOrNull()
    }

    private companion object {
        const val TAG = "DeviceCapabilities"
    }
}
