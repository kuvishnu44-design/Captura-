package com.brand.gamerec.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.gamerec.core.permissions.PermissionGrantStatus
import com.brand.gamerec.core.permissions.PermissionManager
import com.brand.gamerec.core.permissions.PermissionState
import com.brand.gamerec.overlay.service.FloatingOverlayService
import com.brand.gamerec.recorder.service.ScreenRecordService
import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.settings.FontChoice
import com.brand.gamerec.settings.SettingsRepository
import com.brand.gamerec.settings.ThemeConfig
import com.brand.gamerec.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val permissionManager: PermissionManager
) : ViewModel() {

    val themeConfig: StateFlow<ThemeConfig> = settingsRepository.themeConfig
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ThemeConfig()
        )

    val onboardingDone: StateFlow<Boolean?> = settingsRepository.onboardingDone
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )

    val permissionsSetupDone: StateFlow<Boolean?> = settingsRepository.permissionsSetupDone
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )

    val permissionState: StateFlow<PermissionState> = permissionManager.permissionState

    private val _openOverlaySettingsRequest = MutableStateFlow(false)
    val openOverlaySettingsRequest: StateFlow<Boolean> = _openOverlaySettingsRequest.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                permissionManager.permissionState,
                settingsRepository.recordingSettings
            ) { permState, recSettings ->
                permState to recSettings
            }.collect { (permState, recSettings) ->
                val canPostNotifs = permState.postNotifications == PermissionGrantStatus.Granted ||
                    permState.postNotifications == PermissionGrantStatus.NotRequired
                val wantStandby = canPostNotifs &&
                    recSettings.notificationStopEnabled &&
                    (recSettings.standbyNotificationEnabled || permState.isNoOverlayMode)
                ScreenRecordService.syncStandbyNotification(appContext, wantStandby)
            }
        }
    }

    fun refreshPermissions() {
        permissionManager.refreshPermissions()
        syncOverlayService()
    }

    fun requestOpenOverlaySettings() {
        if (!permissionState.value.isNoOverlayMode) {
            _openOverlaySettingsRequest.value = true
        }
    }

    fun consumeOpenOverlaySettings() {
        _openOverlaySettingsRequest.value = false
    }

    private fun syncOverlayService() {
        viewModelScope.launch {
            val overlayCfg = settingsRepository.overlayConfig.first()
            val permState = permissionManager.permissionState.value
            val canDraw = !permState.isNoOverlayMode
            if (overlayCfg.enabled && !canDraw) {
                // Automatically switch to No-Overlay Mode with zero nagging
                settingsRepository.setOverlayEnabled(false)
                FloatingOverlayService.syncServiceState(appContext, false)
            } else {
                FloatingOverlayService.syncServiceState(appContext, overlayCfg.enabled && canDraw)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch {
            settingsRepository.setAccentPreset(preset)
        }
    }

    fun setFontChoice(fontChoice: FontChoice) {
        viewModelScope.launch {
            settingsRepository.setFontChoice(fontChoice)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.setOnboardingDone(true)
        }
    }
}
