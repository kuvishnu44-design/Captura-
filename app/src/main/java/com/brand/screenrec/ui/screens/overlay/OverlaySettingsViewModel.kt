package com.brand.screenrec.ui.screens.overlay

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.screenrec.core.permissions.PermissionGrantStatus
import com.brand.screenrec.core.permissions.PermissionManager
import com.brand.screenrec.overlay.model.OverlayAction
import com.brand.screenrec.overlay.model.OverlayConfig
import com.brand.screenrec.overlay.model.OverlayExpandDirection
import com.brand.screenrec.overlay.model.OverlayHandedness
import com.brand.screenrec.overlay.model.OverlayIconStyle
import com.brand.screenrec.overlay.model.OverlayTimerStyle
import com.brand.screenrec.overlay.service.FloatingOverlayService
import com.brand.screenrec.settings.SettingsRepository
import com.brand.screenrec.settings.ThemeConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OverlaySettingsUiState(
    val config: OverlayConfig = OverlayConfig(),
    val themeConfig: ThemeConfig = ThemeConfig(),
    val overlayFeatureSupported: Boolean = true,
    val hasOverlayPermission: Boolean = false,
    val isNoOverlayMode: Boolean = true,
    val pendingEnableAfterPermission: Boolean = false
)

@HiltViewModel
class OverlaySettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val permissionManager: PermissionManager
) : ViewModel() {

    private val pendingEnable = MutableStateFlow(false)

    val uiState: StateFlow<OverlaySettingsUiState> = combine(
        settingsRepository.overlayConfig,
        settingsRepository.themeConfig,
        permissionManager.permissionState,
        pendingEnable
    ) { config, theme, permState, pending ->
        val supported = permState.overlayFeatureSupported
        val granted = supported && permState.systemAlertWindow == PermissionGrantStatus.Granted
        OverlaySettingsUiState(
            config = config,
            themeConfig = theme,
            overlayFeatureSupported = supported,
            hasOverlayPermission = granted,
            isNoOverlayMode = permState.isNoOverlayMode,
            pendingEnableAfterPermission = pending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OverlaySettingsUiState()
    )

    fun createOverlayPermissionIntent(): Intent =
        permissionManager.createOverlaySettingsIntent()

    fun onToggleOverlayEnabled(enabled: Boolean) {
        permissionManager.refreshPermissions()
        val permState = permissionManager.permissionState.value
        val granted = permState.overlayFeatureSupported &&
            permState.systemAlertWindow == PermissionGrantStatus.Granted
        if (!permState.overlayFeatureSupported) {
            pendingEnable.value = false
            return
        }
        if (enabled && !granted) {
            pendingEnable.value = true
            return
        }
        pendingEnable.value = false
        viewModelScope.launch {
            settingsRepository.setOverlayEnabled(enabled)
            val recSettings = settingsRepository.recordingSettings.first()
            val hasCamera = permState.camera == PermissionGrantStatus.Granted
            FloatingOverlayService.syncServiceState(
                appContext,
                granted && (enabled || (recSettings.facecamEnabled && hasCamera))
            )
        }
    }

    fun markAwaitingOverlayPermission() {
        pendingEnable.value = true
    }

    fun onResumeRefreshPermission() {
        permissionManager.refreshPermissions()
        val permState = permissionManager.permissionState.value
        val granted = permState.overlayFeatureSupported &&
            permState.systemAlertWindow == PermissionGrantStatus.Granted
        if (granted && pendingEnable.value) {
            pendingEnable.value = false
            viewModelScope.launch {
                settingsRepository.setOverlayEnabled(true)
                FloatingOverlayService.syncServiceState(appContext, true)
            }
        } else if (!granted && uiState.value.config.enabled) {
            viewModelScope.launch {
                settingsRepository.setOverlayEnabled(false)
                FloatingOverlayService.syncServiceState(appContext, false)
            }
        }
    }

    fun setBubbleSize(sizeDp: Float) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(bubbleSizeDp = sizeDp) }
        }
    }

    fun setOpacity(opacity: Float) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(opacity = opacity) }
        }
    }

    fun setCustomAccentHex(colorHex: Long?) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(customAccentHex = colorHex) }
        }
    }

    fun setIconStyle(style: OverlayIconStyle) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(iconStyle = style) }
        }
    }

    fun setTimerStyle(style: OverlayTimerStyle) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(timerStyle = style) }
        }
    }

    fun setExpandDirection(direction: OverlayExpandDirection) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(expandDirection = direction) }
        }
    }

    fun setHandedness(handedness: OverlayHandedness) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(handedness = handedness) }
        }
    }

    fun toggleActionEnabled(action: OverlayAction) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { cfg ->
                val updated = if (action in cfg.enabledButtons) {
                    if (cfg.enabledButtons.size <= 1) cfg.enabledButtons else cfg.enabledButtons - action
                } else {
                    cfg.enabledButtons + action
                }
                cfg.copy(enabledButtons = updated)
            }
        }
    }

    fun moveActionUp(action: OverlayAction) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { cfg ->
                val list = cfg.buttonOrder.toMutableList()
                val idx = list.indexOf(action)
                if (idx > 0) {
                    list[idx] = list[idx - 1]
                    list[idx - 1] = action
                }
                cfg.copy(buttonOrder = list)
            }
        }
    }

    fun moveActionDown(action: OverlayAction) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { cfg ->
                val list = cfg.buttonOrder.toMutableList()
                val idx = list.indexOf(action)
                if (idx >= 0 && idx < list.lastIndex) {
                    list[idx] = list[idx + 1]
                    list[idx + 1] = action
                }
                cfg.copy(buttonOrder = list)
            }
        }
    }

    fun setIdleAutoHideEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(idleAutoHideEnabled = enabled) }
        }
    }

    fun setIdleAutoHideSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(idleAutoHideSeconds = seconds) }
        }
    }

    fun setHideDuringRecording(hide: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(hideDuringRecording = hide) }
        }
    }

    fun setExcludeFromRecording(exclude: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(excludeFromRecording = exclude) }
        }
    }

    fun setShakeToStopEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(shakeToStopEnabled = enabled) }
        }
    }

    fun setShakeSensitivityG(sensitivityG: Float) {
        viewModelScope.launch {
            settingsRepository.updateOverlayConfig { it.copy(shakeSensitivityG = sensitivityG) }
        }
    }

    fun resetToDefaults() {
        viewModelScope.launch {
            settingsRepository.resetOverlayDefaults(keepEnabled = uiState.value.config.enabled)
        }
    }
}
