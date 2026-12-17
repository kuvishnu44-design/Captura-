package com.brand.screenrec.recorder

import android.content.Intent
import com.brand.screenrec.recorder.capabilities.DeviceCapabilities
import com.brand.screenrec.recorder.controller.RecorderController
import com.brand.screenrec.recorder.controller.RecorderState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reusable unit-test stub for [RecorderController] supporting deterministic state transitions.
 */
class FakeRecorderController(
    initialState: RecorderState = RecorderState.Idle,
    initialCapabilities: DeviceCapabilities = DeviceCapabilities()
) : RecorderController {

    private val _state = MutableStateFlow(initialState)
    override val state: StateFlow<RecorderState> = _state.asStateFlow()

    private val _capabilities = MutableStateFlow(initialCapabilities)
    override val capabilities: StateFlow<DeviceCapabilities> = _capabilities.asStateFlow()

    var startCalls = 0
        private set

    var switchToMicCalls = 0
        private set

    var closeServiceCalls = 0
        private set

    override fun refreshCapabilities() = Unit

    override fun startCountdownAndRecord(resultCode: Int, projectionData: Intent) {
        startCalls++
        _state.value = RecorderState.Countdown(secondsRemaining = 3, captureLabel = "Screen")
    }

    override fun cancelCountdown() {
        _state.value = RecorderState.Idle
    }

    override fun pause() {
        val current = _state.value
        if (current is RecorderState.Recording) {
            _state.value = RecorderState.Paused(current.elapsedMs, current.captureLabel)
        }
    }

    override fun resume() {
        val current = _state.value
        if (current is RecorderState.Paused) {
            _state.value = RecorderState.Recording(current.elapsedMs, current.captureLabel)
        }
    }

    override fun stop() {
        _state.value = RecorderState.Idle
    }

    override fun switchToMicAudio() {
        switchToMicCalls++
    }

    override fun closeRecorderService() {
        closeServiceCalls++
        _state.value = RecorderState.Idle
    }

    override fun clearError() {
        if (_state.value is RecorderState.Error) {
            _state.value = RecorderState.Idle
        }
    }
}
