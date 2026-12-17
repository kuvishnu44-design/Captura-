package com.brand.gamerec.recorder.engine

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
import com.brand.gamerec.recorder.capabilities.ResolvedVideoConfig
import com.brand.gamerec.settings.BitrateMode
import com.brand.gamerec.settings.RecordingOrientation
import com.brand.gamerec.settings.VideoCodec
import com.brand.gamerec.settings.WatermarkPosition
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware Surface-input MediaCodec video encoder pipeline wired to a [VirtualDisplay].
 * Passes both KEY_FRAME_RATE and KEY_CAPTURE_RATE, supports H.264/H.265 with automatic fallback,
 * real gapless pause/resume, mid-recording rotation tracking, and optional EGL recording-only
 * Facecam composition.
 */
class VideoEncoderPipeline(
    private val config: ResolvedVideoConfig,
    private val densityDpi: Int,
    private val clock: MonotonicTimestampClock,
    private val muxerCoordinator: MediaMuxerCoordinator,
    private val facecamCorner: WatermarkPosition? = null,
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

    fun start(mediaProjection: MediaProjection) {
        val encoder = createAndConfigureEncoder()
        codec = encoder
        val codecSurface = encoder.createInputSurface()
        encoderInputSurface = codecSurface
        encoder.start()

        val corner = facecamCorner
        val provider = facecamBitmapProvider
        val targetSurface = if (corner != null && provider != null) {
            runCatching {
                val compositor = EglFacecamCompositor(
                    encoderInputSurface = codecSurface,
                    outputWidth = config.width,
                    outputHeight = config.height,
                    facecamCorner = corner,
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

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "CapturaVirtualDisplay",
            config.width,
            config.height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            targetSurface,
            null,
            null
        )

        eosSignaled.set(false)
        running.set(true)
        drainThread = Thread(::drainLoop, "CapturaVideoDrain").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        Log.i(
            TAG,
            "Video pipeline started: ${activeCodec.label} ${config.width}x${config.height} " +
                "@${config.fps}fps (${config.bitrateBps / 1_000_000}Mbps ${config.bitrateMode.label}, " +
                "facecamComposited=${eglCompositor != null})"
        )
    }

    fun pause() {
        runCatching {
            eglCompositor?.setPaused(true)
            virtualDisplay?.setSurface(null)
            codec?.setParameters(Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 1)
            })
        }
        Log.i(TAG, "Video pipeline paused (VirtualDisplay surface detached)")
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
        Log.i(TAG, "Video pipeline resumed (sync frame requested)")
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
            Log.i(
                TAG,
                "VirtualDisplay resized mid-recording (${config.orientation.label}) to ${targetW}x$targetH"
            )
        }
    }

    /**
     * Step 1: Signal end-of-stream to the hardware video encoder before tearing down VirtualDisplay.
     */
    fun signalEndOfStream() {
        if (!eosSignaled.compareAndSet(false, true)) return
        Log.i(TAG, "Step 1: Signaling video encoder EOS (signalEndOfInputStream)")
        runCatching { eglCompositor?.setPaused(true) }
        runCatching { codec?.signalEndOfInputStream() }
            .onFailure { Log.w(TAG, "signalEndOfInputStream warning", it) }
    }

    /**
     * Steps 2 & 3: Wait for video encoder drain loop to observe BUFFER_FLAG_END_OF_STREAM,
     * then stop and release the video encoder codec and EGL resources.
     */
    fun drainToEosAndReleaseCodec() {
        Log.i(TAG, "Step 2: Waiting for video encoder drain until BUFFER_FLAG_END_OF_STREAM")
        running.set(false)
        runCatching { drainThread?.join(EOS_JOIN_TIMEOUT_MS) }
            .onFailure { Log.w(TAG, "Video drainThread join interrupted", it) }
        drainThread = null

        Log.i(TAG, "Step 3: Stopping and releasing video encoder codec")
        runCatching { eglCompositor?.release() }
        eglCompositor = null
        displayInputSurface = null

        runCatching { codec?.stop() }
            .onFailure { Log.w(TAG, "Video codec.stop() warning", it) }
        runCatching { codec?.release() }
            .onFailure { Log.w(TAG, "Video codec.release() warning", it) }
        codec = null

        runCatching { encoderInputSurface?.release() }
        encoderInputSurface = null
        Log.i(TAG, "Step 3: Video encoder stopped and released")
    }

    /**
     * Step 7: Detach surface and release VirtualDisplay after muxer & storage finalization.
     */
    fun releaseVirtualDisplay() {
        Log.i(TAG, "Step 7: Releasing VirtualDisplay")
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
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, config.keyframeIntervalSec)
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
                return encoder
            } catch (t: Throwable) {
                Log.w(TAG, "Encoder setup failed for ${candidate.label}, trying fallback if available", t)
                lastError = t
            }
        }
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
                    Log.w(TAG, "Step 2: Video EOS drain deadline reached without BUFFER_FLAG_END_OF_STREAM")
                    break
                }

                val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, DRAIN_TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        // Keep polling while draining EOS so BUFFER_FLAG_END_OF_STREAM is observed.
                        Unit
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        muxerCoordinator.addVideoTrack(encoder.outputFormat)
                    }
                    outputIndex >= 0 -> {
                        val outputBuffer = encoder.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && muxerCoordinator.isStarted) {
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (!isConfig && bufferInfo.size > 0) {
                                val mappedPts = clock.mapVideoPtsUs(bufferInfo.presentationTimeUs)
                                if (mappedPts != null) {
                                    bufferInfo.presentationTimeUs = mappedPts
                                    outputBuffer.position(bufferInfo.offset)
                                    outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                    muxerCoordinator.writeVideoSample(outputBuffer, bufferInfo)
                                }
                            }
                        }
                        encoder.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            eosSeen = true
                            Log.i(TAG, "Step 2: Video BUFFER_FLAG_END_OF_STREAM observed")
                            break
                        }
                    }
                }
            }
            if (!eosSeen) {
                Log.w(TAG, "Video drain loop exited before EOS (samples=${muxerCoordinator.totalVideoSamples})")
            }
        } catch (t: Throwable) {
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
