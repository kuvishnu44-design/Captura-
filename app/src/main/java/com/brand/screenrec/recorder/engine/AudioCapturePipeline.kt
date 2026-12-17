package com.brand.screenrec.recorder.engine

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.media.projection.MediaProjection
import android.util.Log
import com.brand.screenrec.settings.AudioSourceMode
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dual-source PCM audio capture (AudioPlaybackCapture + Mic AudioRecord with optional NoiseSuppressor).
 * Uses AudioPlaybackCaptureConfiguration for USAGE_MEDIA, USAGE_GAME, and USAGE_UNKNOWN with
 * stereo PCM 16-bit at 44100 or 48000 Hz and minBufferSize * 2.
 * Passes encoded AAC samples to [MediaMuxerCoordinator] (including pre-start buffering) with
 * frame-count input PTS and zero-offset monotonic output PTS, ignoring BUFFER_FLAG_CODEC_CONFIG and zero-size buffers.
 */
class AudioCapturePipeline(
    private val mode: AudioSourceMode,
    private val internalGain: Float,
    private val micGain: Float,
    private val noiseSuppression: Boolean,
    private val hasRecordAudioPermission: Boolean,
    private val clock: MonotonicTimestampClock,
    private val muxerCoordinator: MediaMuxerCoordinator,
    private val onSilenceWarningChanged: (Boolean) -> Unit,
    private val separateTracks: Boolean = true,
    private val sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
) {
    private var internalRecord: AudioRecord? = null
    private var micRecord: AudioRecord? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    private var primaryCodec: MediaCodec? = null
    private var secondaryMicCodec: MediaCodec? = null

    private val mixer = PcmAudioMixer(
        sampleRateHz = sampleRateHz,
        channelCount = CHANNEL_COUNT
    )
    private val running = AtomicBoolean(false)
    private val liveSwitchToMicRequested = AtomicBoolean(false)
    private var audioThread: Thread? = null
    private var lastReportedWarning = false

    @Volatile
    var activeAudioTrackCount: Int = 0
        private set

    @Volatile
    var primaryCodecName: String = "Disabled"
        private set

    @Volatile
    var secondaryCodecName: String? = null
        private set

    @Volatile
    var lastAudioError: Throwable? = null
        private set

    @SuppressLint("MissingPermission")
    fun start(mediaProjection: MediaProjection) {
        if (mode == AudioSourceMode.NONE || !hasRecordAudioPermission) {
            Log.i(TAG, "Audio capture skipped (mode=$mode, perm=$hasRecordAudioPermission)")
            activeAudioTrackCount = 0
            primaryCodecName = if (mode == AudioSourceMode.NONE) "Muted" else "Permission denied"
            muxerCoordinator.markAudioUnavailable()
            return
        }

        val sampleRate = sampleRateHz
        val channelConfig = AudioFormat.CHANNEL_IN_STEREO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBufSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
            .coerceAtLeast(FRAME_BYTES * 2)

        val audioFormat = AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(sampleRate)
            .setChannelMask(channelConfig)
            .build()

        if (mode == AudioSourceMode.INTERNAL_ONLY || mode == AudioSourceMode.BOTH) {
            internalRecord = runCatching {
                val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()

                AudioRecord.Builder()
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(minBufSize * 2)
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .build()
                    .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            }.onFailure {
                lastAudioError = it
                Log.w(TAG, "AudioPlaybackCapture initialization failed", it)
            }.getOrNull()
        }

        if (mode == AudioSourceMode.MIC_ONLY || mode == AudioSourceMode.BOTH) {
            micRecord = createMicAudioRecord(audioFormat, minBufSize)
        }

        if (internalRecord == null && micRecord == null) {
            Log.w(TAG, "Neither internal nor mic AudioRecord could be initialized")
            activeAudioTrackCount = 0
            primaryCodecName = "AudioRecord unavailable"
            muxerCoordinator.markAudioUnavailable()
            return
        }

        val useDualTracks = separateTracks && internalRecord != null && micRecord != null
        val encoder0 = createAacEncoder(languageTag = if (useDualTracks) "int" else "und")
        if (encoder0 == null) {
            releaseRecords()
            activeAudioTrackCount = 0
            primaryCodecName = "AAC encoder unavailable"
            muxerCoordinator.markAudioUnavailable()
            return
        }
        primaryCodec = encoder0
        primaryCodecName = runCatching { encoder0.codecInfo.name }.getOrElse { MediaFormat.MIMETYPE_AUDIO_AAC }

        if (useDualTracks) {
            val encoder1 = createAacEncoder(languageTag = "mic")
            if (encoder1 != null) {
                secondaryMicCodec = encoder1
                secondaryCodecName = runCatching { encoder1.codecInfo.name }.getOrElse { MediaFormat.MIMETYPE_AUDIO_AAC }
                activeAudioTrackCount = 2
            } else {
                muxerCoordinator.markAudioTrackUnavailable(1)
                activeAudioTrackCount = 1
            }
        } else {
            muxerCoordinator.markAudioTrackUnavailable(1)
            activeAudioTrackCount = 1
        }

        internalRecord?.startRecording()
        micRecord?.startRecording()
        mixer.reset()
        lastReportedWarning = false

        running.set(true)
        audioThread = Thread(::captureAndEncodeLoop, "CapturaAudioMix").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        Log.i(
            TAG,
            "Audio pipeline started: mode=$mode, rate=$sampleRateHz, tracks=$activeAudioTrackCount, " +
                "codec=$primaryCodecName, internal=${internalRecord != null}, mic=${micRecord != null}"
        )
    }

    /**
     * Switches active capture to Microphone mode live during recording when internal audio
     * capture is blocked or silent.
     */
    @SuppressLint("MissingPermission")
    fun switchToMicMode() {
        if (!running.get() || !hasRecordAudioPermission) return
        liveSwitchToMicRequested.set(true)
        if (lastReportedWarning) {
            lastReportedWarning = false
            onSilenceWarningChanged(false)
        }
    }

    fun signalEndOfStream() {
        Log.i(TAG, "Signaling audio pipeline EOS")
        running.set(false)
        runCatching { internalRecord?.stop() }
        runCatching { micRecord?.stop() }
    }

    fun awaitDrainAndReleaseCodecs() {
        Log.i(TAG, "Waiting for audio encoders to drain until BUFFER_FLAG_END_OF_STREAM")
        runCatching { audioThread?.join(EOS_JOIN_TIMEOUT_MS) }
            .onFailure { Log.w(TAG, "Audio thread join interrupted", it) }
        audioThread = null

        releaseRecords()

        runCatching { primaryCodec?.stop() }
            .onFailure { Log.w(TAG, "Primary audio codec.stop() warning", it) }
        runCatching { primaryCodec?.release() }
            .onFailure { Log.w(TAG, "Primary audio codec.release() warning", it) }
        primaryCodec = null

        runCatching { secondaryMicCodec?.stop() }
            .onFailure { Log.w(TAG, "Secondary mic codec.stop() warning", it) }
        runCatching { secondaryMicCodec?.release() }
            .onFailure { Log.w(TAG, "Secondary mic codec.release() warning", it) }
        secondaryMicCodec = null

        if (lastReportedWarning) {
            onSilenceWarningChanged(false)
            lastReportedWarning = false
        }
    }

    fun stopAndRelease() {
        signalEndOfStream()
        awaitDrainAndReleaseCodecs()
    }

    @SuppressLint("MissingPermission")
    private fun createMicAudioRecord(audioFormat: AudioFormat, minBufSize: Int): AudioRecord? {
        val record = runCatching {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(minBufSize * 2)
                .build()
                .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
        }.onFailure {
            lastAudioError = it
            Log.w(TAG, "Microphone AudioRecord initialization failed", it)
        }.getOrNull()

        record?.let { r ->
            if (noiseSuppression && NoiseSuppressor.isAvailable()) {
                noiseSuppressor = runCatching {
                    NoiseSuppressor.create(r.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }
        }
        return record
    }

    private fun createAacEncoder(languageTag: String): MediaCodec? {
        val aacFormat = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            sampleRateHz,
            CHANNEL_COUNT
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AAC_BITRATE_BPS)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, FRAME_BYTES * 2)
            setString(MediaFormat.KEY_LANGUAGE, languageTag)
        }
        return runCatching {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        }.onFailure {
            lastAudioError = it
            Log.w(TAG, "AAC MediaCodec setup failed (lang=$languageTag)", it)
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun captureAndEncodeLoop() {
        val enc0 = primaryCodec ?: return
        val enc1 = secondaryMicCodec
        val internalBuf = ByteArray(FRAME_BYTES)
        val micBuf = ByteArray(FRAME_BYTES)
        val mixedBuf = ByteArray(FRAME_BYTES)
        val scaledInternalBuf = ByteArray(FRAME_BYTES)
        val scaledMicBuf = ByteArray(FRAME_BYTES)
        val info0 = MediaCodec.BufferInfo()
        val info1 = MediaCodec.BufferInfo()

        var effectiveMode = when {
            internalRecord != null && micRecord != null -> AudioSourceMode.BOTH
            internalRecord != null -> AudioSourceMode.INTERNAL_ONLY
            micRecord != null -> AudioSourceMode.MIC_ONLY
            else -> AudioSourceMode.NONE
        }

        try {
            while (running.get()) {
                if (liveSwitchToMicRequested.compareAndSet(true, false) && hasRecordAudioPermission) {
                    if (micRecord == null) {
                        val channelConfig = AudioFormat.CHANNEL_IN_STEREO
                        val encoding = AudioFormat.ENCODING_PCM_16BIT
                        val minBufSize = AudioRecord.getMinBufferSize(sampleRateHz, channelConfig, encoding)
                            .coerceAtLeast(FRAME_BYTES * 2)
                        val audioFormat = AudioFormat.Builder()
                            .setEncoding(encoding)
                            .setSampleRate(sampleRateHz)
                            .setChannelMask(channelConfig)
                            .build()
                        micRecord = createMicAudioRecord(audioFormat, minBufSize)?.also {
                            runCatching { it.startRecording() }
                        }
                    }
                    if (micRecord != null) {
                        runCatching {
                            internalRecord?.stop()
                            internalRecord?.release()
                        }
                        internalRecord = null
                        mixer.reset()
                        effectiveMode = AudioSourceMode.MIC_ONLY
                        Log.i(TAG, "Live switched audio capture to Microphone mode")
                    }
                }

                val internalRead = if (effectiveMode == AudioSourceMode.INTERNAL_ONLY || effectiveMode == AudioSourceMode.BOTH) {
                    (internalRecord?.read(internalBuf, 0, FRAME_BYTES) ?: 0).coerceAtLeast(0)
                } else 0
                val micRead = if (effectiveMode == AudioSourceMode.MIC_ONLY || effectiveMode == AudioSourceMode.BOTH) {
                    (micRecord?.read(micBuf, 0, FRAME_BYTES) ?: 0).coerceAtLeast(0)
                } else 0

                if (clock.isPaused) {
                    drainAacEncoder(enc0, info0, trackSlot = 0, endOfStream = false)
                    if (enc1 != null) {
                        drainAacEncoder(enc1, info1, trackSlot = 1, endOfStream = false)
                    }
                    continue
                }

                if (enc1 != null && effectiveMode == AudioSourceMode.BOTH) {
                    val bytes0 = mixer.mixPcm16(
                        mode = AudioSourceMode.INTERNAL_ONLY,
                        internalBytes = internalBuf,
                        internalSizeBytes = internalRead,
                        micBytes = micBuf,
                        micSizeBytes = 0,
                        internalGain = internalGain,
                        micGain = 0f,
                        outputBuffer = scaledInternalBuf,
                        sampleRateOverrideHz = sampleRateHz
                    )
                    val warning = mixer.isInternalAudioSilentWarning
                    if (warning != lastReportedWarning) {
                        lastReportedWarning = warning
                        onSilenceWarningChanged(warning)
                    }

                    val bytes1 = scaleSingleChannelBuffer(
                        input = micBuf,
                        sizeBytes = micRead,
                        gain = micGain,
                        output = scaledMicBuf
                    )

                    val sampleCount = maxOf(bytes0, bytes1) / (2 * CHANNEL_COUNT)
                    val ptsUs = if (sampleCount > 0) clock.nextAudioPtsUs(sampleCount, sampleRateHz) else null
                    if (ptsUs != null) {
                        if (bytes0 > 0) queuePcmToEncoder(enc0, scaledInternalBuf, bytes0, ptsUs)
                        if (bytes1 > 0) queuePcmToEncoder(enc1, scaledMicBuf, bytes1, ptsUs)
                    }
                    drainAacEncoder(enc0, info0, trackSlot = 0, endOfStream = false)
                    drainAacEncoder(enc1, info1, trackSlot = 1, endOfStream = false)
                } else {
                    val mixedBytes = mixer.mixPcm16(
                        mode = effectiveMode,
                        internalBytes = internalBuf,
                        internalSizeBytes = internalRead,
                        micBytes = micBuf,
                        micSizeBytes = micRead,
                        internalGain = internalGain,
                        micGain = micGain,
                        outputBuffer = mixedBuf,
                        sampleRateOverrideHz = sampleRateHz
                    )

                    val warning = mixer.isInternalAudioSilentWarning
                    if (warning != lastReportedWarning) {
                        lastReportedWarning = warning
                        onSilenceWarningChanged(warning)
                    }

                    if (mixedBytes > 0) {
                        val sampleCountPerChannel = mixedBytes / (2 * CHANNEL_COUNT)
                        val ptsUs = clock.nextAudioPtsUs(sampleCountPerChannel, sampleRateHz)
                        if (ptsUs != null) {
                            queuePcmToEncoder(enc0, mixedBuf, mixedBytes, ptsUs)
                        }
                    }
                    drainAacEncoder(enc0, info0, trackSlot = 0, endOfStream = false)
                    if (enc1 != null) {
                        drainAacEncoder(enc1, info1, trackSlot = 1, endOfStream = false)
                    }
                }
            }

            queueEos(enc0)
            drainAacEncoder(enc0, info0, trackSlot = 0, endOfStream = true)
            if (enc1 != null) {
                queueEos(enc1)
                drainAacEncoder(enc1, info1, trackSlot = 1, endOfStream = true)
            }
        } catch (t: Throwable) {
            lastAudioError = t
            Log.e(TAG, "Audio capture/encode loop failed", t)
            muxerCoordinator.markAudioUnavailable()
        }
    }

    private fun scaleSingleChannelBuffer(
        input: ByteArray,
        sizeBytes: Int,
        gain: Float,
        output: ByteArray
    ): Int {
        val sampleCount = sizeBytes / 2
        if (sampleCount <= 0) return 0
        val clampedGain = gain.coerceIn(0f, 2f)
        for (i in 0 until sampleCount) {
            val lo = input[i * 2].toInt() and 0xFF
            val hi = input[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            val scaled = (sample * clampedGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output[i * 2] = (scaled and 0xFF).toByte()
            output[i * 2 + 1] = ((scaled shr 8) and 0xFF).toByte()
        }
        return sampleCount * 2
    }

    private fun queuePcmToEncoder(encoder: MediaCodec, data: ByteArray, sizeBytes: Int, ptsUs: Long) {
        val inIndex = encoder.dequeueInputBuffer(10_000L)
        if (inIndex >= 0) {
            val inputBuf = encoder.getInputBuffer(inIndex)
            inputBuf?.clear()
            inputBuf?.put(data, 0, sizeBytes)
            encoder.queueInputBuffer(inIndex, 0, sizeBytes, ptsUs, 0)
        }
    }

    private fun queueEos(encoder: MediaCodec) {
        val eosIndex = runCatching { encoder.dequeueInputBuffer(15_000L) }.getOrDefault(-1)
        if (eosIndex >= 0) {
            runCatching {
                encoder.queueInputBuffer(
                    eosIndex,
                    0,
                    0,
                    clock.elapsedActiveUs(),
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }.onFailure { Log.w(TAG, "queueEos failed", it) }
        } else {
            Log.w(TAG, "Could not dequeue audio input buffer for EOS within 15ms")
        }
    }

    private fun drainAacEncoder(
        encoder: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        trackSlot: Int,
        endOfStream: Boolean
    ) {
        val deadlineNs = if (endOfStream) System.nanoTime() + EOS_DRAIN_DEADLINE_NS else 0L
        var formatAdded = false
        while (true) {
            if (endOfStream && System.nanoTime() > deadlineNs) {
                Log.w(TAG, "Audio trackSlot=$trackSlot EOS drain deadline reached")
                if (!formatAdded && !muxerCoordinator.isStarted) {
                    muxerCoordinator.markAudioTrackUnavailable(trackSlot)
                }
                break
            }
            val outIndex = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val registeredIdx = muxerCoordinator.addAudioTrack(encoder.outputFormat, trackSlot = trackSlot)
                    formatAdded = registeredIdx >= 0
                }
                outIndex >= 0 -> {
                    val outBuf = encoder.getOutputBuffer(outIndex)
                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    if (outBuf != null && !isConfig && bufferInfo.size > 0) {
                        bufferInfo.presentationTimeUs = clock.mapAudioOutputPtsUs(
                            trackSlot = trackSlot,
                            rawCodecPtsUs = bufferInfo.presentationTimeUs
                        )
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        muxerCoordinator.writeAudioSample(outBuf, bufferInfo, trackSlot = trackSlot)
                    }
                    encoder.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        if (endOfStream && !formatAdded && !muxerCoordinator.isStarted) {
                            muxerCoordinator.markAudioTrackUnavailable(trackSlot)
                        }
                        break
                    }
                }
                else -> break
            }
        }
    }

    private fun releaseRecords() {
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null

        runCatching {
            internalRecord?.stop()
            internalRecord?.release()
        }
        internalRecord = null

        runCatching {
            micRecord?.stop()
            micRecord?.release()
        }
        micRecord = null
    }

    private companion object {
        const val TAG = "AudioCapturePipeline"
        const val DEFAULT_SAMPLE_RATE_HZ = 48_000
        const val CHANNEL_COUNT = 2
        const val AAC_BITRATE_BPS = 128_000
        const val FRAME_BYTES = 4096
        const val EOS_JOIN_TIMEOUT_MS = 4_500L
        const val EOS_DRAIN_DEADLINE_NS = 3_500_000_000L
    }
}
