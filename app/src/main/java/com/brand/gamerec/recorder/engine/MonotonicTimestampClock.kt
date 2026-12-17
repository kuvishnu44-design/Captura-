package com.brand.gamerec.recorder.engine

import android.os.SystemClock

fun interface NanoTimeSource {
    fun nanoTime(): Long
}

object SystemElapsedNanoTimeSource : NanoTimeSource {
    override fun nanoTime(): Long = SystemClock.elapsedRealtimeNanos()
}

/**
 * Shared monotonic presentation-time clock for A/V sync and gapless Pause/Resume.
 * All time values exposed as PTS are in microseconds starting from 0.
 */
class MonotonicTimestampClock(
    private val timeSource: NanoTimeSource = SystemElapsedNanoTimeSource
) {
    private val lock = Any()

    private var started = false
    private var startTimeNs = 0L
    private var totalPausedNs = 0L
    private var pauseStartNs: Long? = null

    private var lastVideoRawPtsUs: Long? = null
    private var lastVideoOutputPtsUs = -1L

    private var lastAudioOutputPtsUs = -1L

    val isPaused: Boolean
        get() = synchronized(lock) { pauseStartNs != null }

    fun start() {
        synchronized(lock) {
            started = true
            startTimeNs = timeSource.nanoTime()
            totalPausedNs = 0L
            pauseStartNs = null
            lastVideoRawPtsUs = null
            lastVideoOutputPtsUs = -1L
            lastAudioOutputPtsUs = -1L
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
            val pausedDelta = (now - pausedAt).coerceAtLeast(0L)
            totalPausedNs += pausedDelta
            pauseStartNs = null
            // Reset raw video anchor so the pause gap is not added into the next frame delta
            lastVideoRawPtsUs = null
        }
    }

    fun elapsedActiveMs(): Long = synchronized(lock) {
        elapsedActiveUsLocked() / 1000L
    }

    fun elapsedActiveUs(): Long = synchronized(lock) {
        elapsedActiveUsLocked()
    }

    /**
     * Converts a raw encoder video frame timestamp (microseconds) to a gapless active PTS.
     * Returns null if the clock is paused (caller should drop the frame).
     */
    fun mapVideoPtsUs(rawCodecPtsUs: Long): Long? = synchronized(lock) {
        if (!started || pauseStartNs != null) return null

        val activeUs = elapsedActiveUsLocked()
        val prevRaw = lastVideoRawPtsUs
        val candidatePtsUs = if (prevRaw == null) {
            // First frame or first frame after resume: anchor directly to active wall clock
            activeUs
        } else {
            val rawDelta = (rawCodecPtsUs - prevRaw).coerceIn(1L, 500_000L)
            lastVideoOutputPtsUs + rawDelta
        }

        lastVideoRawPtsUs = rawCodecPtsUs
        val monotonicPts = maxOf(candidatePtsUs, lastVideoOutputPtsUs + 1L)
        lastVideoOutputPtsUs = monotonicPts
        return monotonicPts
    }

    /**
     * Advances and returns the next AAC audio PTS in microseconds based on sample count,
     * staying aligned with the active monotonic clock and returning null when paused.
     */
    fun nextAudioPtsUs(sampleCount: Int, sampleRateHz: Int): Long? = synchronized(lock) {
        if (!started || pauseStartNs != null) return null
        if (sampleCount <= 0 || sampleRateHz <= 0) return null

        val activeUs = elapsedActiveUsLocked()
        val durationUs = (sampleCount.toLong() * 1_000_000L) / sampleRateHz.toLong()

        val candidate = if (lastAudioOutputPtsUs < 0L) {
            activeUs
        } else {
            val sequential = lastAudioOutputPtsUs + durationUs
            // Gently resync if audio clock drifts more than 80ms behind/ahead of active clock
            if (kotlin.math.abs(activeUs - sequential) > 80_000L) {
                activeUs
            } else {
                sequential
            }
        }

        val monotonicPts = maxOf(candidate, lastAudioOutputPtsUs + 1L)
        lastAudioOutputPtsUs = monotonicPts
        return monotonicPts
    }

    private fun elapsedActiveUsLocked(): Long {
        if (!started) return 0L
        val effectiveNow = pauseStartNs ?: timeSource.nanoTime()
        return ((effectiveNow - startTimeNs - totalPausedNs).coerceAtLeast(0L)) / 1000L
    }
}
