package com.brand.gamerec.recorder.engine

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.nio.ByteBuffer

/**
 * Thread-safe coordinator around [MediaMuxer] supporting 0, 1, or 2 independent audio tracks
 * (e.g., separate Internal Game Audio + Mic Voice AAC tracks) synchronized with the video track.
 */
class MediaMuxerCoordinator(
    outputPath: String,
    expectAudioTrack: Boolean = true,
    expectedAudioTrackCount: Int = if (expectAudioTrack) 1 else 0
) {
    private val lock = Any()
    private val muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

    private var videoTrackIndex = -1
    private val maxAudioSlots = expectedAudioTrackCount.coerceIn(0, 2)
    private val audioTrackIndices = IntArray(2) { -1 }
    private val audioSlotUnavailable = BooleanArray(2) { slot -> slot >= maxAudioSlots }

    private var muxerStarted = false
    private var muxerStopped = false
    private var videoSampleCount = 0L

    private var lastVideoPtsWritten = -1L
    private val lastAudioPtsWritten = LongArray(2) { -1L }

    data class MuxerStopResult(
        val wasStarted: Boolean,
        val videoSampleCount: Long,
        val error: Throwable? = null
    ) {
        val hasFrames: Boolean get() = wasStarted && videoSampleCount > 0L
    }

    val isStarted: Boolean
        get() = synchronized(lock) { muxerStarted }

    val totalVideoSamples: Long
        get() = synchronized(lock) { videoSampleCount }

    fun setOrientationHint(degrees: Int) {
        synchronized(lock) {
            if (!muxerStarted && !muxerStopped) {
                runCatching { muxer.setOrientationHint(degrees) }
            }
        }
    }

    fun addVideoTrack(format: MediaFormat): Int = synchronized(lock) {
        if (muxerStopped) return -1
        if (videoTrackIndex == -1) {
            videoTrackIndex = muxer.addTrack(format)
            Log.i(TAG, "Added video track #$videoTrackIndex ($format)")
            tryStartLocked()
        }
        videoTrackIndex
    }

    fun addAudioTrack(format: MediaFormat, trackSlot: Int = 0): Int = synchronized(lock) {
        val slot = trackSlot.coerceIn(0, 1)
        if (muxerStopped || audioSlotUnavailable[slot]) return -1
        if (audioTrackIndices[slot] == -1) {
            audioTrackIndices[slot] = muxer.addTrack(format)
            Log.i(TAG, "Added audio track slot=$slot -> #${audioTrackIndices[slot]} ($format)")
            tryStartLocked()
        }
        audioTrackIndices[slot]
    }

    fun markAudioTrackUnavailable(trackSlot: Int = 0) {
        synchronized(lock) {
            val slot = trackSlot.coerceIn(0, 1)
            if (!audioSlotUnavailable[slot]) {
                audioSlotUnavailable[slot] = true
                Log.w(TAG, "Audio track slot=$slot marked unavailable")
                tryStartLocked()
            }
        }
    }

    fun markAudioUnavailable() {
        synchronized(lock) {
            audioSlotUnavailable[0] = true
            audioSlotUnavailable[1] = true
            tryStartLocked()
        }
    }

    fun writeVideoSample(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        synchronized(lock) {
            if (!muxerStarted || muxerStopped || videoTrackIndex == -1) return
            if (info.size <= 0) return
            if (info.presentationTimeUs <= lastVideoPtsWritten) {
                info.presentationTimeUs = lastVideoPtsWritten + 1L
            }
            lastVideoPtsWritten = info.presentationTimeUs
            muxer.writeSampleData(videoTrackIndex, buffer, info)
            videoSampleCount++
        }
    }

    fun writeAudioSample(buffer: ByteBuffer, info: MediaCodec.BufferInfo, trackSlot: Int = 0) {
        synchronized(lock) {
            val slot = trackSlot.coerceIn(0, 1)
            val trackIdx = audioTrackIndices[slot]
            if (!muxerStarted || muxerStopped || trackIdx == -1) return
            if (info.size <= 0) return
            if (info.presentationTimeUs <= lastAudioPtsWritten[slot]) {
                info.presentationTimeUs = lastAudioPtsWritten[slot] + 1L
            }
            lastAudioPtsWritten[slot] = info.presentationTimeUs
            muxer.writeSampleData(trackIdx, buffer, info)
        }
    }

    fun stopAndReleaseWithResult(): MuxerStopResult = synchronized(lock) {
        if (muxerStopped) {
            return MuxerStopResult(
                wasStarted = videoSampleCount > 0L,
                videoSampleCount = videoSampleCount,
                error = null
            )
        }
        muxerStopped = true
        val startedBeforeStop = muxerStarted
        var stopError: Throwable? = null

        try {
            if (startedBeforeStop) {
                Log.i(TAG, "Step 4: Stopping MediaMuxer (videoSamples=$videoSampleCount)")
                muxer.stop()
                Log.i(TAG, "Step 4: MediaMuxer stopped cleanly")
            } else {
                Log.w(TAG, "Step 4: MediaMuxer was never started (videoSamples=$videoSampleCount); skipping muxer.stop()")
            }
        } catch (t: Throwable) {
            stopError = t
            Log.e(TAG, "Step 4: MediaMuxer stop() failed", t)
        } finally {
            muxerStarted = false
            try {
                muxer.release()
                Log.i(TAG, "Step 4: MediaMuxer released")
            } catch (t: Throwable) {
                if (stopError == null) stopError = t
                Log.w(TAG, "Step 4: MediaMuxer release() warning", t)
            }
        }

        return MuxerStopResult(
            wasStarted = startedBeforeStop,
            videoSampleCount = videoSampleCount,
            error = stopError
        )
    }

    fun stopAndRelease(): Boolean = stopAndReleaseWithResult().hasFrames

    private fun tryStartLocked() {
        if (muxerStarted || muxerStopped) return
        val videoReady = videoTrackIndex != -1
        val slot0Ready = audioSlotUnavailable[0] || audioTrackIndices[0] != -1
        val slot1Ready = audioSlotUnavailable[1] || audioTrackIndices[1] != -1
        if (videoReady && slot0Ready && slot1Ready) {
            muxer.start()
            muxerStarted = true
            val activeCount = (if (audioTrackIndices[0] != -1) 1 else 0) +
                (if (audioTrackIndices[1] != -1) 1 else 0)
            Log.i(TAG, "MediaMuxer started (activeAudioTracks=$activeCount)")
        }
    }

    private companion object {
        const val TAG = "MediaMuxerCoord"
    }
}
