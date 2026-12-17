package com.brand.gamerec.recorder.engine

import com.brand.gamerec.settings.AudioSourceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmAudioMixerTest {

    private fun pcmBytesOf(vararg samples: Short): ByteArray {
        val out = ByteArray(samples.size * 2)
        samples.forEachIndexed { idx, s ->
            val v = s.toInt()
            out[idx * 2] = (v and 0xFF).toByte()
            out[idx * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun readSample(bytes: ByteArray, sampleIndex: Int): Short {
        val lo = bytes[sampleIndex * 2].toInt() and 0xFF
        val hi = bytes[sampleIndex * 2 + 1].toInt()
        return ((hi shl 8) or lo).toShort()
    }

    @Test
    fun `mixes internal and mic with independent gains and clamps overflow`() {
        val mixer = PcmAudioMixer()
        val internal = pcmBytesOf(10_000, 30_000, -30_000)
        val mic = pcmBytesOf(4_000, 20_000, -20_000)
        val output = ByteArray(6)

        val written = mixer.mixPcm16(
            mode = AudioSourceMode.BOTH,
            internalBytes = internal,
            internalSizeBytes = internal.size,
            micBytes = mic,
            micSizeBytes = mic.size,
            internalGain = 1.0f,
            micGain = 0.5f,
            outputBuffer = output
        )

        assertEquals(6, written)
        assertEquals(12_000.toShort(), readSample(output, 0))
        assertEquals(Short.MAX_VALUE, readSample(output, 1))
        assertEquals(Short.MIN_VALUE, readSample(output, 2))
    }

    @Test
    fun `respects source modes including NONE, INTERNAL_ONLY, and MIC_ONLY`() {
        val mixer = PcmAudioMixer()
        val internal = pcmBytesOf(5_000, -5_000)
        val mic = pcmBytesOf(1_200, -1_200)
        val output = ByteArray(4)

        assertEquals(
            0,
            mixer.mixPcm16(AudioSourceMode.NONE, internal, 4, mic, 4, 1f, 1f, output)
        )

        mixer.mixPcm16(AudioSourceMode.INTERNAL_ONLY, internal, 4, mic, 4, 1f, 1f, output)
        assertEquals(5_000.toShort(), readSample(output, 0))

        mixer.mixPcm16(AudioSourceMode.MIC_ONLY, internal, 4, mic, 4, 1f, 1f, output)
        assertEquals(1_200.toShort(), readSample(output, 0))
    }

    @Test
    fun `detects prolonged silent internal audio and clears warning when audio returns`() {
        val mixer = PcmAudioMixer(
            silenceThresholdAmplitude = 10,
            consecutiveSilentBuffersToWarn = 3
        )
        val silent = pcmBytesOf(0, 2, -1, 0)
        val loud = pcmBytesOf(2_500, -2_500, 1_500, -1_500)
        val mic = pcmBytesOf(500, 500, 500, 500)
        val output = ByteArray(8)

        repeat(2) {
            mixer.mixPcm16(AudioSourceMode.BOTH, silent, 8, mic, 8, 1f, 1f, output)
            assertFalse(mixer.isInternalAudioSilentWarning)
        }

        mixer.mixPcm16(AudioSourceMode.BOTH, silent, 8, mic, 8, 1f, 1f, output)
        assertTrue(mixer.isInternalAudioSilentWarning)

        mixer.mixPcm16(AudioSourceMode.BOTH, loud, 8, mic, 8, 1f, 1f, output)
        assertFalse(mixer.isInternalAudioSilentWarning)
    }
}
