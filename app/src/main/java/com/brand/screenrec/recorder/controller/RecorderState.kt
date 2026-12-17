package com.brand.screenrec.recorder.controller

import com.brand.screenrec.recorder.capabilities.DeviceCapabilities

sealed interface RecorderState {
    data object Idle : RecorderState

    data class Countdown(
        val secondsRemaining: Int,
        val captureLabel: String
    ) : RecorderState

    data class Recording(
        val elapsedMs: Long,
        val captureLabel: String,
        val isInternalAudioSilentWarning: Boolean = false
    ) : RecorderState

    data class Paused(
        val elapsedMs: Long,
        val captureLabel: String
    ) : RecorderState

    data class Saving(
        val statusText: String = "Saving…"
    ) : RecorderState

    data class Error(
        val message: String,
        val recoverable: Boolean = true,
        val preservedRawFilePath: String? = null,
        val diagnosticLog: String? = null
    ) : RecorderState
}

interface RecorderController {
    val state: kotlinx.coroutines.flow.StateFlow<RecorderState>
    val capabilities: kotlinx.coroutines.flow.StateFlow<DeviceCapabilities>

    fun refreshCapabilities()

    /**
     * Starts the configured countdown and launches [ScreenRecordService] with the single-use
     * MediaProjection consent result.
     */
    fun startCountdownAndRecord(resultCode: Int, projectionData: android.content.Intent)

    fun cancelCountdown()

    fun pause()

    fun resume()

    fun stop()

    fun switchToMicAudio()

    fun closeRecorderService()

    fun clearError()
}
