package com.brand.screenrec.recorder.engine

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer

/**
 * Thread-safe coordinator around [MediaMuxer] supporting 0, 1, or 2 independent audio tracks
 * synchronized with the video track:
 * - Adds video track immediately on INFO_OUTPUT_FORMAT_CHANGED.
 * - Adds enabled audio tracks only if their format arrives within 2 seconds; otherwise starts video-only.
 * - Buffers encoded samples arriving before muxer.start() and flushes them in timestamp order on start.
 * - Skips BUFFER_FLAG_CODEC_CONFIG and zero-size buffers and enforces per-track monotonic PTS.
 */
class MediaMuxerCoordinator(
    outputPath: String,
    expectAudioTrack: Boolean = true,
    expectedAudioTrackCount: Int = if (expectAudioTrack) 1 else 0
) {
    private val lock = Any()
    private val muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

    private var videoTrackIndex = -1
    private val audioTrackIndices = IntArray(2) { -1 }

    private val core = MuxerCoordinationCore(
        expectedAudioTrackCount = expectedAudioTrackCount,
        audioFormatTimeoutMs = AUDIO_FORMAT_TIMEOUT_MS,
        timeProviderMs = { SystemClock.elapsedRealtime() }
    )

    data class MuxerStopResult(
        val wasStarted: Boolean,
        val videoSampleCount: Long,
        val audioSampleCount: Long = 0L,
        val error: Throwable? = null
    ) {
        val hasFrames: Boolean get() = wasStarted && videoSampleCount > 0L
    }

    val isStarted: Boolean
        get() = synchronized(lock) { core.started }

    val totalVideoSamples: Long
        get() = synchronized(lock) { core.videoSamplesWritten }

    val totalAudioSamples: Long
        get() = synchronized(lock) { core.totalAudioSamplesWritten }

    val wasAudioTimedOut: Boolean
        get() = synchronized(lock) { core.audioTimedOut }

    fun setOrientationHint(degrees: Int) {
        synchronized(lock) {
            if (!core.started && !core.stopped) {
                runCatching { muxer.setOrientationHint(degrees) }
            }
        }
    }

    fun addVideoTrack(format: MediaFormat): Int = synchronized(lock) {
        if (core.stopped) return -1
        if (videoTrackIndex == -1) {
            videoTrackIndex = muxer.addTrack(format)
            Log.i(TAG, "Added video track #$videoTrackIndex ($format)")
            if (core.markVideoTrackRegistered()) {
                startMuxerAndFlushLocked()
            }
        }
        videoTrackIndex
    }

    fun addAudioTrack(format: MediaFormat, trackSlot: Int = 0): Int = synchronized(lock) {
        val slot = trackSlot.coerceIn(0, 1)
        if (!core.canAcceptAudioFormat(slot)) {
            if (core.audioTimedOut || core.started) {
                Log.w(TAG, "Ignoring late audio track slot=$slot format after muxer start/timeout")
            }
            return -1
        }
        if (audioTrackIndices[slot] == -1) {
            audioTrackIndices[slot] = muxer.addTrack(format)
            Log.i(TAG, "Added audio track slot=$slot -> #${audioTrackIndices[slot]} ($format)")
            if (core.markAudioTrackRegistered(slot)) {
                startMuxerAndFlushLocked()
            }
        }
        audioTrackIndices[slot]
    }

    fun markAudioTrackUnavailable(trackSlot: Int = 0) {
        synchronized(lock) {
            val slot = trackSlot.coerceIn(0, 1)
            val shouldStart = core.markAudioSlotUnavailable(slot)
            Log.w(TAG, "Audio track slot=$slot marked unavailable")
            if (shouldStart) {
                startMuxerAndFlushLocked()
            }
        }
    }

    fun markAudioUnavailable() {
        synchronized(lock) {
            val shouldStart = core.markAllAudioUnavailable()
            Log.w(TAG, "All audio tracks marked unavailable")
            if (shouldStart) {
                startMuxerAndFlushLocked()
            }
        }
    }

    fun checkAudioTimeout() {
        synchronized(lock) {
            if (!core.started && !core.stopped && core.checkAudioTimeoutAndShouldStart()) {
                Log.w(TAG, "Audio format did not arrive within ${AUDIO_FORMAT_TIMEOUT_MS}ms; starting video-only muxer")
                startMuxerAndFlushLocked()
            }
        }
    }

    fun writeVideoSample(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        synchronized(lock) {
            if (core.stopped) return
            if (core.isIgnorableBuffer(info.size, info.flags)) return

            if (!core.started && core.checkAudioTimeoutAndShouldStart()) {
                Log.w(TAG, "Audio format timeout reached; starting video-only muxer")
                startMuxerAndFlushLocked()
            }

            if (!core.started) {
                val bytes = copyBufferBytes(buffer, info)
                core.queuePreStartSample(
                    trackSlot = MuxerCoordinationCore.TRACK_VIDEO,
                    bytes = bytes,
                    ptsUs = info.presentationTimeUs,
                    flags = info.flags
                )
                return
            }

            if (videoTrackIndex == -1) return
            writeDirectVideoSampleLocked(buffer, info)
        }
    }

    fun writeAudioSample(buffer: ByteBuffer, info: MediaCodec.BufferInfo, trackSlot: Int = 0) {
        synchronized(lock) {
            val slot = trackSlot.coerceIn(0, 1)
            if (core.stopped) return
            if (core.isIgnorableBuffer(info.size, info.flags)) return

            if (!core.started) {
                val bytes = copyBufferBytes(buffer, info)
                core.queuePreStartSample(
                    trackSlot = slot,
                    bytes = bytes,
                    ptsUs = info.presentationTimeUs,
                    flags = info.flags
                )
                return
            }

            val trackIdx = audioTrackIndices[slot]
            if (trackIdx == -1) return
            writeDirectAudioSampleLocked(slot, trackIdx, buffer, info)
        }
    }

    fun stopAndReleaseWithResult(): MuxerStopResult = synchronized(lock) {
        if (core.stopped) {
            return MuxerStopResult(
                wasStarted = core.videoSamplesWritten > 0L,
                videoSampleCount = core.videoSamplesWritten,
                audioSampleCount = core.totalAudioSamplesWritten,
                error = null
            )
        }

        var stopError: Throwable? = null

        // If stopping before audio format timeout expired, start video-only and flush buffered frames
        if (!core.started && core.forceReadyForStopIfVideoPresent()) {
            runCatching {
                Log.w(TAG, "Stopping before audio readiness; starting video-only muxer and flushing ${core.pendingSampleCount} buffered frame(s)")
                startMuxerAndFlushLocked()
            }.onFailure { err ->
                stopError = err
                Log.e(TAG, "Failed starting muxer during early stop", err)
            }
        }

        val startedBeforeStop = core.started
        val vCount = core.videoSamplesWritten
        val aCount = core.totalAudioSamplesWritten
        core.markStopped()

        try {
            if (startedBeforeStop) {
                Log.i(TAG, "Stopping MediaMuxer (videoSamples=$vCount, audioSamples=$aCount)")
                muxer.stop()
                Log.i(TAG, "MediaMuxer stopped cleanly")
            } else {
                Log.w(TAG, "MediaMuxer was never started (videoSamples=$vCount, audioSamples=$aCount); skipping muxer.stop()")
            }
        } catch (t: Throwable) {
            if (stopError == null) stopError = t
            Log.e(TAG, "MediaMuxer stop() failed", t)
        } finally {
            try {
                muxer.release()
                Log.i(TAG, "MediaMuxer released")
            } catch (t: Throwable) {
                if (stopError == null) stopError = t
                Log.w(TAG, "MediaMuxer release() warning", t)
            }
        }

        return MuxerStopResult(
            wasStarted = startedBeforeStop,
            videoSampleCount = vCount,
            audioSampleCount = aCount,
            error = stopError
        )
    }

    fun stopAndRelease(): Boolean = stopAndReleaseWithResult().hasFrames

    private fun startMuxerAndFlushLocked() {
        if (core.started || core.stopped || videoTrackIndex == -1) return
        muxer.start()
        val pending = core.markMuxerStarted()
        val activeAudio = (if (audioTrackIndices[0] != -1) 1 else 0) +
            (if (audioTrackIndices[1] != -1) 1 else 0)
        Log.i(TAG, "MediaMuxer started (activeAudioTracks=$activeAudio, flushingPending=${pending.size})")

        val tempInfo = MediaCodec.BufferInfo()
        for (sample in pending) {
            val wrapped = ByteBuffer.wrap(sample.data)
            val monotonicPts = core.nextMonotonicPts(sample.trackSlot, sample.ptsUs)
            tempInfo.set(0, sample.data.size, monotonicPts, sample.flags)
            if (sample.trackSlot == MuxerCoordinationCore.TRACK_VIDEO) {
                muxer.writeSampleData(videoTrackIndex, wrapped, tempInfo)
                core.recordSampleWritten(MuxerCoordinationCore.TRACK_VIDEO)
            } else {
                val trackIdx = audioTrackIndices[sample.trackSlot.coerceIn(0, 1)]
                if (trackIdx != -1) {
                    muxer.writeSampleData(trackIdx, wrapped, tempInfo)
                    core.recordSampleWritten(sample.trackSlot)
                }
            }
        }
    }

    private fun writeDirectVideoSampleLocked(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        val pts = core.nextMonotonicPts(MuxerCoordinationCore.TRACK_VIDEO, info.presentationTimeUs)
        info.presentationTimeUs = pts
        muxer.writeSampleData(videoTrackIndex, buffer, info)
        core.recordSampleWritten(MuxerCoordinationCore.TRACK_VIDEO)
    }

    private fun writeDirectAudioSampleLocked(
        slot: Int,
        trackIdx: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ) {
        val pts = core.nextMonotonicPts(slot, info.presentationTimeUs)
        info.presentationTimeUs = pts
        muxer.writeSampleData(trackIdx, buffer, info)
        core.recordSampleWritten(slot)
    }

    private fun copyBufferBytes(buffer: ByteBuffer, info: MediaCodec.BufferInfo): ByteArray {
        val dup = buffer.duplicate()
        dup.position(info.offset)
        dup.limit(info.offset + info.size)
        val out = ByteArray(info.size)
        dup.get(out)
        return out
    }

    private companion object {
        const val TAG = "MediaMuxerCoord"
        const val AUDIO_FORMAT_TIMEOUT_MS = MuxerCoordinationCore.DEFAULT_AUDIO_FORMAT_TIMEOUT_MS
    }
}
