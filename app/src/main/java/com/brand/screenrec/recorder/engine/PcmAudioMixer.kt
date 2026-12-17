package com.brand.screenrec.recorder.engine

import com.brand.screenrec.settings.AudioSourceMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin 16-bit signed PCM mixer combining internal AudioPlaybackCapture and mic AudioRecord
 * streams with independent gain, saturation clamping, and continuous 5-second internal-audio
 * silence detection.
 */
class PcmAudioMixer(
    private val silenceThresholdAmplitude: Int = DEFAULT_SILENCE_THRESHOLD,
    private val silenceWarningDurationMs: Long = DEFAULT_SILENCE_DURATION_MS,
    private val sampleRateHz: Int = 48_000,
    private val channelCount: Int = 2
) {
    private var accumulatedSilentDurationMs: Double = 0.0

    var isInternalAudioSilentWarning: Boolean = false
        private set

    val currentSilentDurationMs: Long
        get() = accumulatedSilentDurationMs.roundToInt().toLong()

    fun reset() {
        accumulatedSilentDurationMs = 0.0
        isInternalAudioSilentWarning = false
    }

    /**
     * Mixes little-endian 16-bit PCM byte buffers into [outputBuffer].
     * Returns the number of valid bytes written to [outputBuffer].
     */
    fun mixPcm16(
        mode: AudioSourceMode,
        internalBytes: ByteArray?,
        internalSizeBytes: Int,
        micBytes: ByteArray?,
        micSizeBytes: Int,
        internalGain: Float,
        micGain: Float,
        outputBuffer: ByteArray,
        sampleRateOverrideHz: Int = sampleRateHz
    ): Int {
        if (mode == AudioSourceMode.NONE) return 0

        val useInternal = (mode == AudioSourceMode.INTERNAL_ONLY || mode == AudioSourceMode.BOTH) &&
            internalBytes != null && internalSizeBytes >= 2
        val useMic = (mode == AudioSourceMode.MIC_ONLY || mode == AudioSourceMode.BOTH) &&
            micBytes != null && micSizeBytes >= 2

        if (!useInternal && !useMic) return 0

        val internalSamples = if (useInternal) internalSizeBytes / 2 else 0
        val micSamples = if (useMic) micSizeBytes / 2 else 0
        val maxSamples = minOf(maxOf(internalSamples, micSamples), outputBuffer.size / 2)

        val clampedInternalGain = internalGain.coerceIn(0f, 2.0f)
        val clampedMicGain = micGain.coerceIn(0f, 2.0f)

        var maxInternalAbs = 0

        for (i in 0 until maxSamples) {
            val byteIdx = i * 2
            var mixed = 0f

            if (useInternal && i < internalSamples) {
                val rawInternal = readShortLe(internalBytes!!, byteIdx)
                val absSample = abs(rawInternal.toInt())
                if (absSample > maxInternalAbs) {
                    maxInternalAbs = absSample
                }
                mixed += rawInternal * clampedInternalGain
            }

            if (useMic && i < micSamples) {
                val rawMic = readShortLe(micBytes!!, byteIdx)
                mixed += rawMic * clampedMicGain
            }

            val saturated = mixed.roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            writeShortLe(outputBuffer, byteIdx, saturated)
        }

        if (useInternal) {
            val framesInBuffer = (internalSamples / channelCount.coerceAtLeast(1)).coerceAtLeast(1)
            val bufferDurationMs = (framesInBuffer * 1000.0) / sampleRateOverrideHz.coerceAtLeast(8_000)
            if (maxInternalAbs < silenceThresholdAmplitude) {
                accumulatedSilentDurationMs += bufferDurationMs
                if (accumulatedSilentDurationMs >= silenceWarningDurationMs) {
                    isInternalAudioSilentWarning = true
                }
            } else {
                accumulatedSilentDurationMs = 0.0
                isInternalAudioSilentWarning = false
            }
        } else {
            accumulatedSilentDurationMs = 0.0
            isInternalAudioSilentWarning = false
        }

        return maxSamples * 2
    }

    private fun readShortLe(bytes: ByteArray, offset: Int): Short {
        val lo = bytes[offset].toInt() and 0xFF
        val hi = bytes[offset + 1].toInt()
        return ((hi shl 8) or lo).toShort()
    }

    private fun writeShortLe(bytes: ByteArray, offset: Int, value: Short) {
        val intVal = value.toInt()
        bytes[offset] = (intVal and 0xFF).toByte()
        bytes[offset + 1] = ((intVal ushr 8) and 0xFF).toByte()
    }

    companion object {
        const val DEFAULT_SILENCE_THRESHOLD = 12
        const val DEFAULT_SILENCE_DURATION_MS = 5_000L
    }
}
