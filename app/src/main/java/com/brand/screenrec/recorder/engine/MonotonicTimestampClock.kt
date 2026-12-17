package com.brand.screenrec.recorder.engine

import android.os.SystemClock

fun interface NanoTimeSource {
    fun nanoTime(): Long
}

object SystemElapsedNanoTimeSource : NanoTimeSource {
    override fun nanoTime(): Long = SystemClock.elapsedRealtimeNanos()
}

/**
 * Shared monotonic presentation-time clock for A/V sync and gapless Pause/Resume.
 * Video output timestamps are derived from encoder bufferInfo.presentationTimeUs offset by the
 * first valid sample so the track begins at 0 us, minus any active pause duration.
 * Audio input timestamps are computed strictly from cumulative PCM frames read:
 * startUs + framesRead * 1_000_000 / sampleRate, and audio output timestamps are likewise
 * offset from the first encoded sample to start at 0 us and stay strictly monotonic per track.
 */
class MonotonicTimestampClock(
    private val timeSource: NanoTimeSource = SystemElapsedNanoTimeSource
) {
    private val lock = Any()

    private var started = false
    private var startTimeNs = 0L
    private var totalPausedNs = 0L
    private var pauseStartNs: Long? = null

    private var firstVideoRawPtsUs: Long? = null
    private var lastVideoRawPtsUs: Long? = null
    private var videoPausedOffsetUs = 0L
    private var pendingVideoPauseGapUs = 0L
    private var justResumedVideo = false
    private var lastVideoOutputPtsUs = -1L

    private var audioStartUs = 0L
    private var totalAudioFramesRead = 0L
    private var lastAudioInputPtsUs = -1L

    private val firstAudioOutputRawPtsUs = arrayOfNulls<Long>(2)
    private val lastAudioOutputPtsUs = LongArray(2) { -1L }

    val isPaused: Boolean
        get() = synchronized(lock) { pauseStartNs != null }

    fun start() {
        synchronized(lock) {
            started = true
            startTimeNs = timeSource.nanoTime()
            totalPausedNs = 0L
            pauseStartNs = null

            firstVideoRawPtsUs = null
            lastVideoRawPtsUs = null
            videoPausedOffsetUs = 0L
            pendingVideoPauseGapUs = 0L
            justResumedVideo = false
            lastVideoOutputPtsUs = -1L

            audioStartUs = 0L
            totalAudioFramesRead = 0L
            lastAudioInputPtsUs = -1L

            firstAudioOutputRawPtsUs[0] = null
            firstAudioOutputRawPtsUs[1] = null
            lastAudioOutputPtsUs[0] = -1L
            lastAudioOutputPtsUs[1] = -1L
        }
    }

    fun pause() {
        synchronized(lock) {
            if (!started || pauseStartNs != null) return
            pauseStartNs = timeSource.nanoTime()
        }
    }

    fun resume() {
        synchronized(lock) {
            val pausedAt = pauseStartNs ?: return
            val now = timeSource.nanoTime()
            val pausedDeltaNs = (now - pausedAt).coerceAtLeast(0L)
            totalPausedNs += pausedDeltaNs
            pauseStartNs = null

            pendingVideoPauseGapUs += pausedDeltaNs / 1000L
            justResumedVideo = true
        }
    }

    fun elapsedActiveMs(): Long = synchronized(lock) {
        elapsedActiveUsLocked() / 1000L
    }

    fun elapsedActiveUs(): Long = synchronized(lock) {
        elapsedActiveUsLocked()
    }

    /**
     * Maps encoder output [rawCodecPtsUs] (bufferInfo.presentationTimeUs) by offsetting with the
     * first valid frame's timestamp so video starts at 0 us, stripping paused intervals, and
     * enforcing strictly monotonic timestamps.
     */
    fun mapVideoPtsUs(rawCodecPtsUs: Long): Long? = synchronized(lock) {
        if (!started || pauseStartNs != null) return null

        val firstRaw = firstVideoRawPtsUs
        if (firstRaw == null) {
            firstVideoRawPtsUs = rawCodecPtsUs
            lastVideoRawPtsUs = rawCodecPtsUs
            pendingVideoPauseGapUs = 0L
            justResumedVideo = false
            lastVideoOutputPtsUs = 0L
            return 0L
        }

        if (justResumedVideo) {
            justResumedVideo = false
            val prevRaw = lastVideoRawPtsUs ?: rawCodecPtsUs
            val rawGapUs = (rawCodecPtsUs - prevRaw).coerceAtLeast(0L)
            val pauseDurationUs = pendingVideoPauseGapUs
            pendingVideoPauseGapUs = 0L
            if (pauseDurationUs > 0L) {
                // Subtract the pause duration when encoder clock kept running during pause;
                // if the encoder clock already paused itself, leave raw delta intact.
                if (rawGapUs >= pauseDurationUs) {
                    videoPausedOffsetUs += pauseDurationUs
                } else {
                    val residualGap = (rawGapUs - 16_667L).coerceAtLeast(0L)
                    videoPausedOffsetUs += minOf(pauseDurationUs, residualGap)
                }
            }
        }

        lastVideoRawPtsUs = rawCodecPtsUs
        val offsetCandidate = (rawCodecPtsUs - firstRaw - videoPausedOffsetUs).coerceAtLeast(0L)
        val monotonicPts = maxOf(offsetCandidate, lastVideoOutputPtsUs + 1L)
        lastVideoOutputPtsUs = monotonicPts
        return monotonicPts
    }

    /**
     * Computes input PCM timestamp from cumulative frames read:
     * startUs + framesRead * 1_000_000 / sampleRate
     */
    fun nextAudioPtsUs(sampleCount: Int, sampleRateHz: Int): Long? = synchronized(lock) {
        if (!started || pauseStartNs != null) return null
        if (sampleCount <= 0 || sampleRateHz <= 0) return null

        val calculatedPts = audioStartUs + (totalAudioFramesRead * 1_000_000L) / sampleRateHz.toLong()
        totalAudioFramesRead += sampleCount.toLong()

        val monotonicPts = maxOf(calculatedPts, lastAudioInputPtsUs + 1L)
        lastAudioInputPtsUs = monotonicPts
        return monotonicPts
    }

    /**
     * Offsets AAC encoder output [rawCodecPtsUs] (bufferInfo.presentationTimeUs) by the first
     * non-config audio sample so each audio track starts at 0 us and remains strictly monotonic.
     */
    fun mapAudioOutputPtsUs(trackSlot: Int, rawCodecPtsUs: Long): Long = synchronized(lock) {
        val slot = trackSlot.coerceIn(0, 1)
        val firstRaw = firstAudioOutputRawPtsUs[slot]
        val offsetPts = if (firstRaw == null) {
            firstAudioOutputRawPtsUs[slot] = rawCodecPtsUs
            0L
        } else {
            (rawCodecPtsUs - firstRaw).coerceAtLeast(0L)
        }
        val monotonic = maxOf(offsetPts, lastAudioOutputPtsUs[slot] + 1L)
        lastAudioOutputPtsUs[slot] = monotonic
        return monotonic
    }

    private fun elapsedActiveUsLocked(): Long {
        if (!started) return 0L
        val effectiveNow = pauseStartNs ?: timeSource.nanoTime()
        return ((effectiveNow - startTimeNs - totalPausedNs).coerceAtLeast(0L)) / 1000L
    }
}
