package com.brand.screenrec.recorder.engine

import android.media.MediaCodec

/**
 * Pure-Kotlin state machine and pre-start encoded sample buffer for [MediaMuxerCoordinator].
 * Isolates muxer track readiness, 2-second audio format timeout fallback, BUFFER_FLAG_CODEC_CONFIG /
 * zero-size filtering, pre-start sample buffering, chronological flushing, and per-track monotonic PTS
 * tracking so all edge cases can be verified cleanly on the JVM.
 */
internal class MuxerCoordinationCore(
    expectedAudioTrackCount: Int,
    private val audioFormatTimeoutMs: Long = DEFAULT_AUDIO_FORMAT_TIMEOUT_MS,
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() }
) {
    enum class TrackSlotState { WAITING, REGISTERED, UNAVAILABLE }

    data class PendingSample(
        val trackSlot: Int,
        val data: ByteArray,
        val ptsUs: Long,
        val flags: Int
    )

    val maxAudioSlots: Int = expectedAudioTrackCount.coerceIn(0, 2)

    var videoRegistered: Boolean = false
        private set
    var videoFormatRegisteredAtMs: Long = -1L
        private set

    val audioStates: Array<TrackSlotState> = Array(2) { slot ->
        if (slot < maxAudioSlots) TrackSlotState.WAITING else TrackSlotState.UNAVAILABLE
    }

    var started: Boolean = false
        private set
    var stopped: Boolean = false
        private set
    var audioTimedOut: Boolean = false
        private set

    var videoSamplesWritten: Long = 0L
        private set
    val audioSamplesWritten: LongArray = LongArray(2)
    val totalAudioSamplesWritten: Long
        get() = audioSamplesWritten[0] + audioSamplesWritten[1]

    private var lastVideoPtsWritten: Long = -1L
    private val lastAudioPtsWritten: LongArray = LongArray(2) { -1L }

    private val pendingSamples = mutableListOf<PendingSample>()
    private var pendingBytesTotal: Long = 0L

    val pendingSampleCount: Int
        get() = pendingSamples.size

    fun canAcceptAudioFormat(slot: Int): Boolean {
        val safeSlot = slot.coerceIn(0, 1)
        checkAudioTimeoutInternal()
        if (stopped || started) return false
        return audioStates[safeSlot] == TrackSlotState.WAITING
    }

    fun markVideoTrackRegistered(): Boolean {
        if (stopped) return false
        if (!videoRegistered) {
            videoRegistered = true
            videoFormatRegisteredAtMs = timeProviderMs()
        }
        return canStartMuxerNow()
    }

    fun markAudioTrackRegistered(slot: Int): Boolean {
        val safeSlot = slot.coerceIn(0, 1)
        if (!canAcceptAudioFormat(safeSlot)) return false
        audioStates[safeSlot] = TrackSlotState.REGISTERED
        return canStartMuxerNow()
    }

    fun markAudioSlotUnavailable(slot: Int): Boolean {
        val safeSlot = slot.coerceIn(0, 1)
        if (stopped || started) return false
        if (audioStates[safeSlot] == TrackSlotState.WAITING) {
            audioStates[safeSlot] = TrackSlotState.UNAVAILABLE
            discardPendingSamplesForSlot(safeSlot)
        }
        return canStartMuxerNow()
    }

    fun markAllAudioUnavailable(): Boolean {
        if (stopped || started) return false
        for (slot in 0..1) {
            if (audioStates[slot] == TrackSlotState.WAITING) {
                audioStates[slot] = TrackSlotState.UNAVAILABLE
                discardPendingSamplesForSlot(slot)
            }
        }
        return canStartMuxerNow()
    }

    /**
     * Checks whether [audioFormatTimeoutMs] (default 2 seconds) has elapsed since video track format
     * arrived while any expected audio slot is still waiting. If so, marks unresolved audio slots
     * unavailable so the muxer starts with video only and never waits indefinitely for audio.
     */
    fun checkAudioTimeoutAndShouldStart(): Boolean {
        checkAudioTimeoutInternal()
        return canStartMuxerNow()
    }

    /**
     * Forces video-only start if [videoRegistered] is true and recording is stopping before audio
     * format arrived or the 2-second window elapsed.
     */
    fun forceReadyForStopIfVideoPresent(): Boolean {
        if (stopped || started || !videoRegistered) return false
        for (slot in 0..1) {
            if (audioStates[slot] == TrackSlotState.WAITING) {
                audioStates[slot] = TrackSlotState.UNAVAILABLE
                discardPendingSamplesForSlot(slot)
            }
        }
        return canStartMuxerNow()
    }

    fun canStartMuxerNow(): Boolean {
        if (started || stopped || !videoRegistered) return false
        return audioStates[0] != TrackSlotState.WAITING && audioStates[1] != TrackSlotState.WAITING
    }

    fun markMuxerStarted(): List<PendingSample> {
        started = true
        if (pendingSamples.isEmpty()) return emptyList()
        val drained = pendingSamples
            .filter { sample ->
                sample.trackSlot == TRACK_VIDEO ||
                    audioStates[sample.trackSlot.coerceIn(0, 1)] == TrackSlotState.REGISTERED
            }
            .sortedWith(compareBy<PendingSample> { it.ptsUs }.thenBy { it.trackSlot })
        pendingSamples.clear()
        pendingBytesTotal = 0L
        return drained
    }

    fun isIgnorableBuffer(size: Int, flags: Int): Boolean {
        val isConfig = (flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
        return size <= 0 || isConfig
    }

    fun queuePreStartSample(
        trackSlot: Int,
        bytes: ByteArray,
        ptsUs: Long,
        flags: Int
    ): Boolean {
        if (stopped || started) return false
        if (isIgnorableBuffer(bytes.size, flags)) return false
        if (trackSlot != TRACK_VIDEO) {
            val safeSlot = trackSlot.coerceIn(0, 1)
            if (audioStates[safeSlot] == TrackSlotState.UNAVAILABLE) return false
        }
        if (pendingBytesTotal + bytes.size > MAX_PENDING_BYTES) {
            return false
        }
        pendingSamples += PendingSample(
            trackSlot = trackSlot,
            data = bytes,
            ptsUs = ptsUs.coerceAtLeast(0L),
            flags = flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG.inv()
        )
        pendingBytesTotal += bytes.size
        return true
    }

    fun nextMonotonicPts(trackSlot: Int, candidatePtsUs: Long): Long {
        val safeCandidate = candidatePtsUs.coerceAtLeast(0L)
        return if (trackSlot == TRACK_VIDEO) {
            val pts = maxOf(safeCandidate, lastVideoPtsWritten + 1L)
            lastVideoPtsWritten = pts
            pts
        } else {
            val slot = trackSlot.coerceIn(0, 1)
            val pts = maxOf(safeCandidate, lastAudioPtsWritten[slot] + 1L)
            lastAudioPtsWritten[slot] = pts
            pts
        }
    }

    fun recordSampleWritten(trackSlot: Int) {
        if (trackSlot == TRACK_VIDEO) {
            videoSamplesWritten++
        } else {
            val slot = trackSlot.coerceIn(0, 1)
            audioSamplesWritten[slot]++
        }
    }

    fun markStopped() {
        stopped = true
        started = false
        pendingSamples.clear()
        pendingBytesTotal = 0L
    }

    private fun checkAudioTimeoutInternal() {
        if (stopped || started || !videoRegistered || videoFormatRegisteredAtMs < 0L) return
        val hasWaitingAudio = audioStates[0] == TrackSlotState.WAITING || audioStates[1] == TrackSlotState.WAITING
        if (!hasWaitingAudio) return

        val elapsed = timeProviderMs() - videoFormatRegisteredAtMs
        if (elapsed >= audioFormatTimeoutMs) {
            audioTimedOut = true
            for (slot in 0..1) {
                if (audioStates[slot] == TrackSlotState.WAITING) {
                    audioStates[slot] = TrackSlotState.UNAVAILABLE
                    discardPendingSamplesForSlot(slot)
                }
            }
        }
    }

    private fun discardPendingSamplesForSlot(slot: Int) {
        if (pendingSamples.isEmpty()) return
        val iter = pendingSamples.iterator()
        while (iter.hasNext()) {
            val sample = iter.next()
            if (sample.trackSlot == slot) {
                pendingBytesTotal = (pendingBytesTotal - sample.data.size).coerceAtLeast(0L)
                iter.remove()
            }
        }
    }

    companion object {
        const val TRACK_VIDEO = -1
        const val TRACK_AUDIO_0 = 0
        const val TRACK_AUDIO_1 = 1
        const val DEFAULT_AUDIO_FORMAT_TIMEOUT_MS = 2_000L
        const val MAX_PENDING_BYTES = 48L * 1024L * 1024L
    }
}
