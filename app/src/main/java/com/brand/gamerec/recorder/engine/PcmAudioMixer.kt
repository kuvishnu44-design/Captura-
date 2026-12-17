package com.brand.gamerec.recorder.engine

import com.brand.gamerec.settings.AudioSourceMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin 16-bit signed PCM mixer combining internal AudioPlaybackCapture and mic AudioRecord
 * streams with independent gain, saturation clamping, and internal audio silence/block detection.
 */
class PcmAudioMixer(
    private val silenceThresholdAmplitude: Int = DEFAULT_SILENCE_THRESHOLD,
    private val consecutiveSilentBuffersToWarn: Int = DEFAULT_SILENT_STREAK_FOR_WARNING
) {
    private var silentInternalStreak = 0

    var isInternalAudioSilentWarning: Boolean = false
        private set

    fun reset() {
        silentInternalStreak = 0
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
        outputBuffer: ByteArray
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
            if (maxInternalAbs < silenceThresholdAmplitude) {
                silentInternalStreak++
                if (silentInternalStreak >= consecutiveSilentBuffersToWarn) {
                    isInternalAudioSilentWarning = true
                }
            } else {
                silentInternalStreak = 0
                isInternalAudioSilentWarning = false
            }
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
        const val DEFAULT_SILENT_STREAK_FOR_WARNING = 150
    }
}
