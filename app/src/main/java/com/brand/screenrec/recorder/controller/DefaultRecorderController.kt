package com.brand.screenrec.recorder.controller

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.brand.screenrec.core.di.ApplicationScope
import com.brand.screenrec.core.di.IoDispatcher
import com.brand.screenrec.recorder.capabilities.DeviceCapabilities
import com.brand.screenrec.recorder.capabilities.DeviceCapabilityInspector
import com.brand.screenrec.recorder.service.ScreenRecordService
import com.brand.screenrec.settings.AudioSourceMode
import com.brand.screenrec.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultRecorderController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capabilityInspector: DeviceCapabilityInspector,
    private val settingsRepository: SettingsRepository,
    @ApplicationScope private val appScope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : RecorderController {

    private val _state = MutableStateFlow<RecorderState>(RecorderState.Idle)
    override val state: StateFlow<RecorderState> = _state.asStateFlow()

    private val _capabilities = MutableStateFlow(DeviceCapabilities())
    override val capabilities: StateFlow<DeviceCapabilities> = _capabilities.asStateFlow()

    private var countdownJob: Job? = null
    private var pendingProjectionData: Intent? = null

    init {
        refreshCapabilities()
    }

    override fun refreshCapabilities() {
        appScope.launch(ioDispatcher) {
            runCatching { capabilityInspector.inspect() }
                .onSuccess { _capabilities.value = it }
                .onFailure { Log.w(TAG, "Failed to inspect device codec capabilities", it) }
        }
    }

    override fun startCountdownAndRecord(resultCode: Int, projectionData: Intent) {
        val current = _state.value
        if (current !is RecorderState.Idle && current !is RecorderState.Error) {
            Log.w(TAG, "Ignoring start request while in state $current")
            return
        }

        countdownJob?.cancel()
        val tokenCopy = Intent(projectionData)
        pendingProjectionData = tokenCopy

        countdownJob = appScope.launch {
            try {
                val settings = settingsRepository.recordingSettings.first()
                val seconds = settings.countdownSeconds.coerceIn(0, 10)
                val label = settings.captureLabel

                for (remaining in seconds downTo 1) {
                    _state.value = RecorderState.Countdown(
                        secondsRemaining = remaining,
                        captureLabel = label
                    )
                    delay(1_000L)
                }

                val consumedToken = pendingProjectionData ?: return@launch
                pendingProjectionData = null

                val startIntent = ScreenRecordService.createStartIntent(
                    context = context,
                    resultCode = resultCode,
                    projectionData = consumedToken
                )
                ContextCompat.startForegroundService(context, startIntent)
            } catch (t: Throwable) {
                pendingProjectionData = null
                if (t !is kotlinx.coroutines.CancellationException) {
                    Log.e(TAG, "Countdown/launch failed", t)
                    _state.value = RecorderState.Error(
                        message = t.localizedMessage ?: "Unable to start screen recording."
                    )
                }
            }
        }
    }

    override fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        pendingProjectionData = null
        if (_state.value is RecorderState.Countdown) {
            _state.value = RecorderState.Idle
        }
    }

    override fun pause() {
        if (_state.value is RecorderState.Recording) {
            context.startService(ScreenRecordService.createPauseIntent(context))
        }
    }

    override fun resume() {
        if (_state.value is RecorderState.Paused) {
            context.startService(ScreenRecordService.createResumeIntent(context))
        }
    }

    override fun stop() {
        if (_state.value is RecorderState.Countdown) {
            cancelCountdown()
            return
        }
        if (_state.value is RecorderState.Recording || _state.value is RecorderState.Paused) {
            context.startService(ScreenRecordService.createStopIntent(context))
        }
    }

    override fun switchToMicAudio() {
        appScope.launch {
            settingsRepository.setAudioSourceMode(AudioSourceMode.MIC_ONLY)
            if (_state.value is RecorderState.Recording || _state.value is RecorderState.Paused) {
                runCatching {
                    context.startService(ScreenRecordService.createSwitchToMicIntent(context))
                }
            }
        }
    }

    override fun closeRecorderService() {
        cancelCountdown()
        runCatching {
            context.startService(ScreenRecordService.createCloseIntent(context))
        }
    }

    override fun clearError() {
        if (_state.value is RecorderState.Error) {
            _state.value = RecorderState.Idle
        }
    }

    internal fun updateState(newState: RecorderState) {
        _state.value = newState
    }

    private companion object {
        const val TAG = "RecorderController"
    }
}
