package com.brand.screenrec.recorder.engine

import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Bundle
import android.util.Log
import android.view.Surface
import com.brand.screenrec.recorder.capabilities.ResolvedVideoConfig
import com.brand.screenrec.settings.BitrateMode
import com.brand.screenrec.settings.FacecamConfig
import com.brand.screenrec.settings.RecordingOrientation
import com.brand.screenrec.settings.VideoCodec
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware Surface-input MediaCodec video encoder pipeline wired to a [VirtualDisplay].
 * Enforces constant frame rate, KEY_REPEAT_PREVIOUS_FRAME_AFTER for static screens,
 * KEY_I_FRAME_INTERVAL = 1, KEY_BITRATE_MODE = VBR (default), COLOR_FormatSurface,
 * pre-start sample buffering via [MediaMuxerCoordinator], and rich zero-frame diagnostics.
 */
class VideoEncoderPipeline(
    private val config: ResolvedVideoConfig,
    private val densityDpi: Int,
    private val clock: MonotonicTimestampClock,
    private val muxerCoordinator: MediaMuxerCoordinator,
    private val facecamConfig: FacecamConfig? = null,
    private val facecamBitmapProvider: (() -> Bitmap?)? = null,
    private val onPipelineError: (Throwable) -> Unit
) {
    private var codec: MediaCodec? = null
    private var encoderInputSurface: Surface? = null
    private var displayInputSurface: Surface? = null
    private var eglCompositor: EglFacecamCompositor? = null
    private var virtualDisplay: VirtualDisplay? = null

    private val running = AtomicBoolean(false)
    private val eosSignaled = AtomicBoolean(false)
    private var drainThread: Thread? = null

    var activeCodec: VideoCodec = config.codec
        private set

    var videoCodecName: String = config.codec.mimeType
        private set

    @Volatile
    var virtualDisplayCreated: Boolean = false
        private set

    @Volatile
    var videoFormatChanged: Boolean = false
        private set

    @Volatile
    var rawEncoderSamplesSeen: Long = 0L
        private set

    @Volatile
    var lastPipelineError: Throwable? = null
        private set

    fun start(mediaProjection: MediaProjection) {
        val encoder = createAndConfigureEncoder()
        codec = encoder
        val codecSurface = encoder.createInputSurface()
        encoderInputSurface = codecSurface
        encoder.start()

        val fc = facecamConfig
        val provider = facecamBitmapProvider
        val targetSurface = if (fc != null && provider != null) {
            runCatching {
                val compositor = EglFacecamCompositor(
                    encoderInputSurface = codecSurface,
                    outputWidth = config.width,
                    outputHeight = config.height,
                    initialFacecamConfig = fc,
                    targetFps = config.fps,
                    facecamBitmapProvider = provider
                )
                eglCompositor = compositor
                compositor.startAndGetInputSurface()
            }.onFailure { err ->
                Log.w(TAG, "EGL facecam compositor unavailable; falling back to direct surface", err)
                eglCompositor = null
            }.getOrDefault(codecSurface)
        } else {
            codecSurface
        }
        displayInputSurface = targetSurface

        val createdDisplay = mediaProjection.createVirtualDisplay(
            "CapturaVirtualDisplay",
            config.width,
            config.height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            targetSurface,
            null,
            null
        )
        virtualDisplay = createdDisplay
        virtualDisplayCreated = createdDisplay != null

        eosSignaled.set(false)
        running.set(true)
        drainThread = Thread(::drainLoop, "CapturaVideoDrain").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        Log.i(
            TAG,
            "Video pipeline started: codec=$videoCodecName (${activeCodec.label}) ${config.width}x${config.height} " +
                "@${config.fps}fps iFrame=${config.keyframeIntervalSec.coerceAtLeast(1)}s " +
                "(${config.bitrateBps / 1_000_000}Mbps ${config.bitrateMode.label}, " +
                "virtualDisplayCreated=$virtualDisplayCreated, facecamComposited=${eglCompositor != null})"
        )
    }

    fun updateFacecamConfig(config: FacecamConfig) {
        eglCompositor?.updateFacecamConfig(config)
    }

    fun pause() {
        runCatching {
            eglCompositor?.setPaused(true)
            virtualDisplay?.setSurface(null)
            codec?.setParameters(Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 1)
            })
        }
    }

    fun resume() {
        runCatching {
            codec?.setParameters(Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 0)
                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
            })
            eglCompositor?.setPaused(false)
            virtualDisplay?.setSurface(displayInputSurface)
        }
    }

    fun resizeDisplay(newWidth: Int, newHeight: Int, newDensityDpi: Int) {
        val display = virtualDisplay ?: return
        runCatching {
            val isLandscape = newWidth >= newHeight
            val targetLandscape = when (config.orientation) {
                RecordingOrientation.PORTRAIT -> false
                RecordingOrientation.LANDSCAPE -> true
                RecordingOrientation.ORIGINAL,
                RecordingOrientation.AUTO -> isLandscape
            }
            val longSide = maxOf(config.width, config.height)
            val shortSide = minOf(config.width, config.height)
            val targetW = if (targetLandscape) longSide else shortSide
            val targetH = if (targetLandscape) shortSide else longSide

            eglCompositor?.updateSourceSize(targetW, targetH)
            display.resize(targetW, targetH, newDensityDpi)
        }
    }

    fun signalEndOfStream() {
        if (!eosSignaled.compareAndSet(false, true)) return
        Log.i(TAG, "Signaling video encoder EOS (signalEndOfInputStream)")
        runCatching { eglCompositor?.setPaused(true) }
        runCatching { codec?.signalEndOfInputStream() }
            .onFailure { Log.w(TAG, "signalEndOfInputStream warning", it) }
    }

    fun drainToEosAndReleaseCodec() {
        Log.i(TAG, "Waiting for video encoder drain until BUFFER_FLAG_END_OF_STREAM")
        running.set(false)
        runCatching { drainThread?.join(EOS_JOIN_TIMEOUT_MS) }
            .onFailure { Log.w(TAG, "Video drainThread join interrupted", it) }
        drainThread = null

        runCatching { eglCompositor?.release() }
        eglCompositor = null
        displayInputSurface = null

        try {
            codec?.stop()
        } catch (t: Throwable) {
            Log.w(TAG, "Video codec.stop() warning", t)
        } finally {
            runCatching { codec?.release() }
            codec = null
            runCatching { encoderInputSurface?.release() }
            encoderInputSurface = null
        }
    }

    fun releaseVirtualDisplay() {
        runCatching {
            virtualDisplay?.setSurface(null)
            virtualDisplay?.release()
        }.onFailure { Log.w(TAG, "VirtualDisplay release warning", it) }
        virtualDisplay = null
    }

    fun stopAndRelease() {
        signalEndOfStream()
        drainToEosAndReleaseCodec()
        releaseVirtualDisplay()
    }

    private fun createAndConfigureEncoder(): MediaCodec {
        val candidates = if (config.codec == VideoCodec.H265) {
            listOf(VideoCodec.H265, VideoCodec.H264)
        } else {
            listOf(VideoCodec.H264)
        }

        val iFrameSec = config.keyframeIntervalSec.coerceAtLeast(1)
        val repeatAfterUs = (1_000_000L / config.fps.coerceAtLeast(15)).coerceAtLeast(1_000L)
        var lastError: Throwable? = null
        for (candidate in candidates) {
            try {
                val format = MediaFormat.createVideoFormat(
                    candidate.mimeType,
                    config.width,
                    config.height
                ).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, config.bitrateBps)
                    setInteger(MediaFormat.KEY_FRAME_RATE, config.fps)
                    setInteger(MediaFormat.KEY_CAPTURE_RATE, config.fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, iFrameSec)
                    setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, repeatAfterUs)
                    val modeInt = if (config.bitrateMode == BitrateMode.CBR) {
                        MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
                    } else {
                        MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
                    }
                    setInteger(MediaFormat.KEY_BITRATE_MODE, modeInt)
                }

                val encoder = MediaCodec.createEncoderByType(candidate.mimeType)
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                activeCodec = candidate
                videoCodecName = runCatching { encoder.codecInfo.name }.getOrElse { candidate.mimeType }
                return encoder
            } catch (t: Throwable) {
                Log.w(TAG, "Encoder setup failed for ${candidate.label}, trying fallback if available", t)
                lastError = t
            }
        }
        lastPipelineError = lastError
        throw lastError ?: IllegalStateException("No compatible hardware video encoder found.")
    }

    private fun drainLoop() {
        val encoder = codec ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var eosSeen = false
        var eosDeadlineNs = 0L

        try {
            while (true) {
                val isFinishing = !running.get() || eosSignaled.get()
                if (isFinishing && eosDeadlineNs == 0L) {
                    eosDeadlineNs = System.nanoTime() + EOS_DRAIN_DEADLINE_NS
                }
                if (isFinishing && System.nanoTime() > eosDeadlineNs) {
                    Log.w(TAG, "Video EOS drain deadline reached without BUFFER_FLAG_END_OF_STREAM")
                    break
                }

                val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, DRAIN_TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        muxerCoordinator.checkAudioTimeout()
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        videoFormatChanged = true
                        muxerCoordinator.addVideoTrack(encoder.outputFormat)
                    }
                    outputIndex >= 0 -> {
                        muxerCoordinator.checkAudioTimeout()
                        val outputBuffer = encoder.getOutputBuffer(outputIndex)
                        val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (outputBuffer != null && !isConfig && bufferInfo.size > 0) {
                            rawEncoderSamplesSeen++
                            val mappedPts = clock.mapVideoPtsUs(bufferInfo.presentationTimeUs)
                            if (mappedPts != null) {
                                bufferInfo.presentationTimeUs = mappedPts
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                muxerCoordinator.writeVideoSample(outputBuffer, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            eosSeen = true
                            Log.i(TAG, "Video BUFFER_FLAG_END_OF_STREAM observed")
                            break
                        }
                    }
                }
            }
            if (!eosSeen) {
                Log.w(TAG, "Video drain loop exited before EOS (samples=${muxerCoordinator.totalVideoSamples})")
            }
        } catch (t: Throwable) {
            lastPipelineError = t
            if (running.get() && !eosSignaled.get()) {
                Log.e(TAG, "Video drain loop error", t)
                onPipelineError(t)
            } else {
                Log.w(TAG, "Video drain loop exception during shutdown", t)
            }
        }
    }

    private companion object {
        const val TAG = "VideoEncoderPipeline"
        const val DRAIN_TIMEOUT_US = 10_000L
        const val EOS_JOIN_TIMEOUT_MS = 5_000L
        const val EOS_DRAIN_DEADLINE_NS = 4_500_000_000L
    }
}
