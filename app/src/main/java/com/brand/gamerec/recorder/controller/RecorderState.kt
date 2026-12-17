package com.brand.gamerec.recorder.controller

import com.brand.gamerec.recorder.capabilities.DeviceCapabilities

sealed interface RecorderState {
    data object Idle : RecorderState

    data class Countdown(
        val secondsRemaining: Int,
        val activeGameName: String
    ) : RecorderState

    data class Recording(
        val elapsedMs: Long,
        val activeGameName: String,
        val isInternalAudioSilentWarning: Boolean = false
    ) : RecorderState

    data class Paused(
        val elapsedMs: Long,
        val activeGameName: String
    ) : RecorderState

    data class Saving(
        val statusText: String = "Saving…"
    ) : RecorderState

    data class Error(
        val message: String,
        val recoverable: Boolean = true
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

    fun clearError()
}
