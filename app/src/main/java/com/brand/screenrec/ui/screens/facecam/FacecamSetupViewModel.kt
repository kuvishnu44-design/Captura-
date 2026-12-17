package com.brand.screenrec.ui.screens.facecam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.screenrec.core.permissions.PermissionGrantStatus
import com.brand.screenrec.core.permissions.PermissionManager
import com.brand.screenrec.core.permissions.PermissionState
import com.brand.screenrec.settings.FacecamConfig
import com.brand.screenrec.settings.FacecamCornerSnap
import com.brand.screenrec.settings.FacecamShape
import com.brand.screenrec.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FacecamSetupUiState(
    val facecamEnabled: Boolean = false,
    val config: FacecamConfig = FacecamConfig(),
    val permissionState: PermissionState = PermissionState()
) {
    val hasCameraPermission: Boolean
        get() = permissionState.camera == PermissionGrantStatus.Granted

    val hasOverlayPermission: Boolean
        get() = !permissionState.isNoOverlayMode
}

@HiltViewModel
class FacecamSetupViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val permissionManager: PermissionManager
) : ViewModel() {

    val uiState: StateFlow<FacecamSetupUiState> = combine(
        settingsRepository.recordingSettings,
        permissionManager.permissionState
    ) { recSettings, permState ->
        FacecamSetupUiState(
            facecamEnabled = recSettings.facecamEnabled,
            config = recSettings.facecamConfig,
            permissionState = permState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FacecamSetupUiState()
    )

    fun refreshPermissions() {
        permissionManager.refreshPermissions()
    }

    fun onCameraPermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        permissionManager.onRuntimePermissionResult(
            permission = android.Manifest.permission.CAMERA,
            isGranted = granted,
            shouldShowRationale = shouldShowRationale
        )
        viewModelScope.launch {
            settingsRepository.setFacecamEnabled(granted)
        }
    }

    fun setFacecamEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setFacecamEnabled(enabled)
        }
    }

    fun setShape(shape: FacecamShape) {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { it.copy(shape = shape) }
        }
    }

    fun setBorderColorHex(hex: Long) {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { it.copy(borderColorHex = hex) }
        }
    }

    fun setBorderWidthDp(widthDp: Float) {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { it.copy(borderWidthDp = widthDp) }
        }
    }

    fun setOpacity(opacity: Float) {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { it.copy(opacity = opacity) }
        }
    }

    fun setMirrored(mirrored: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { it.copy(mirrored = mirrored) }
        }
    }

    fun setSizePercent(sizePercent: Float) {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { cfg ->
                cfg.copy(sizePercent = sizePercent.coerceIn(FacecamConfig.MIN_SIZE_PERCENT, FacecamConfig.MAX_SIZE_PERCENT))
            }
        }
    }

    fun snapToCorner(
        corner: FacecamCornerSnap,
        previewWidthPx: Float,
        previewHeightPx: Float
    ) {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { cfg ->
                cfg.withSnappedCorner(
                    corner = corner,
                    previewWidth = previewWidthPx.coerceAtLeast(100f),
                    previewHeight = previewHeightPx.coerceAtLeast(100f)
                )
            }
        }
    }

    fun updateDragAndPinch(
        xPercent: Float,
        yPercent: Float,
        sizePercent: Float
    ) {
        viewModelScope.launch {
            settingsRepository.saveFacecamPositionAndSize(
                xPercent = xPercent,
                yPercent = yPercent,
                sizePercent = sizePercent,
                cornerSnap = FacecamCornerSnap.NONE
            )
        }
    }

    fun resetDefaults() {
        viewModelScope.launch {
            settingsRepository.updateFacecamConfig { FacecamConfig() }
        }
    }
}
