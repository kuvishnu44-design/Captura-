package com.brand.gamerec.ui.screens.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.gamerec.core.permissions.PermissionGrantStatus
import com.brand.gamerec.core.permissions.PermissionManager
import com.brand.gamerec.core.permissions.PermissionState
import com.brand.gamerec.core.permissions.PermissionStep
import com.brand.gamerec.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PermissionStepUiState {
    data class StepActive(
        val step: PermissionStep,
        val status: PermissionGrantStatus,
        val stepIndex: Int,
        val totalSteps: Int,
        val permissionState: PermissionState
    ) : PermissionStepUiState

    data class AllSet(
        val totalSteps: Int,
        val permissionState: PermissionState
    ) : PermissionStepUiState
}

@HiltViewModel
class PermissionViewModel @Inject constructor(
    val permissionManager: PermissionManager,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val currentStepCursor = MutableStateFlow(0)

    val uiState: StateFlow<PermissionStepUiState> = combine(
        permissionManager.permissionState,
        currentStepCursor
    ) { state, cursor ->
        val visibleSteps = visibleStepsFor(state)
        val total = visibleSteps.size
        val clampedIndex = cursor.coerceIn(0, total)

        if (clampedIndex >= total) {
            PermissionStepUiState.AllSet(
                totalSteps = total,
                permissionState = state
            )
        } else {
            val step = visibleSteps[clampedIndex]
            PermissionStepUiState.StepActive(
                step = step,
                status = state.statusFor(step),
                stepIndex = clampedIndex,
                totalSteps = total,
                permissionState = state
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildInitialState(permissionManager.permissionState.value)
    )

    init {
        jumpToFirstPendingStep()
    }

    fun onResume() {
        permissionManager.refreshPermissions()
        advanceIfCurrentStepCompleted()
    }

    fun onRuntimePermissionResult(
        permission: String,
        isGranted: Boolean,
        shouldShowRationale: Boolean
    ) {
        permissionManager.onRuntimePermissionResult(
            permission = permission,
            isGranted = isGranted,
            shouldShowRationale = shouldShowRationale
        )
        advanceIfCurrentStepCompleted()
    }

    fun skipStep(step: PermissionStep) {
        if (step.isOptional) {
            permissionManager.markStepSkipped(step)
            advanceToNextStep()
        }
    }

    fun advanceToNextStep() {
        val visible = visibleStepsFor(permissionManager.permissionState.value)
        val next = (currentStepCursor.value + 1).coerceAtMost(visible.size)
        currentStepCursor.value = next
    }

    fun jumpToStep(index: Int) {
        val visible = visibleStepsFor(permissionManager.permissionState.value)
        currentStepCursor.value = index.coerceIn(0, visible.size)
    }

    fun jumpToFirstPendingStep() {
        val state = permissionManager.permissionState.value
        val visible = visibleStepsFor(state)
        val firstPendingIdx = visible.indexOfFirst { !state.isStepCompleted(it) }
        currentStepCursor.value = if (firstPendingIdx == -1) visible.size else firstPendingIdx
    }

    fun completePermissionsSetup() {
        viewModelScope.launch {
            settingsRepository.setPermissionsSetupDone(true)
        }
    }

    private fun advanceIfCurrentStepCompleted() {
        val state = permissionManager.permissionState.value
        val visible = visibleStepsFor(state)
        val idx = currentStepCursor.value
        if (idx in visible.indices && state.isStepCompleted(visible[idx])) {
            val nextPending = visible.drop(idx + 1).indexOfFirst { !state.isStepCompleted(it) }
            currentStepCursor.value = if (nextPending == -1) {
                visible.size
            } else {
                idx + 1 + nextPending
            }
        }
    }

    /**
     * Exclude SYSTEM_ALERT_WINDOW from mandatory onboarding steps so devices without overlay
     * support (or users who prefer No-Overlay Mode) are never blocked or nagged.
     */
    private fun visibleStepsFor(state: PermissionState): List<PermissionStep> =
        PermissionStep.entries.filter { step ->
            step != PermissionStep.SYSTEM_ALERT_WINDOW &&
                state.statusFor(step) != PermissionGrantStatus.NotRequired
        }

    private fun buildInitialState(state: PermissionState): PermissionStepUiState {
        val visible = visibleStepsFor(state)
        val firstPendingIdx = visible.indexOfFirst { !state.isStepCompleted(it) }
        return if (firstPendingIdx == -1) {
            PermissionStepUiState.AllSet(
                totalSteps = visible.size,
                permissionState = state
            )
        } else {
            val step = visible[firstPendingIdx]
            PermissionStepUiState.StepActive(
                step = step,
                status = state.statusFor(step),
                stepIndex = firstPendingIdx,
                totalSteps = visible.size,
                permissionState = state
            )
        }
    }
}
