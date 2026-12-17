package com.brand.screenrec.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.screenrec.core.permissions.PermissionGrantStatus
import com.brand.screenrec.core.permissions.PermissionManager
import com.brand.screenrec.core.permissions.PermissionState
import com.brand.screenrec.overlay.service.FloatingOverlayService
import com.brand.screenrec.recorder.service.ScreenRecordService
import com.brand.screenrec.settings.AccentPreset
import com.brand.screenrec.settings.FontChoice
import com.brand.screenrec.settings.SettingsRepository
import com.brand.screenrec.settings.ThemeConfig
import com.brand.screenrec.settings.ThemeMode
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
                settingsRepository.recordingSettings,
                settingsRepository.overlayConfig
            ) { permState, recSettings, overlayCfg ->
                Triple(permState, recSettings, overlayCfg)
            }.collect { (permState, recSettings, overlayCfg) ->
                val canPostNotifs = permState.postNotifications == PermissionGrantStatus.Granted ||
                    permState.postNotifications == PermissionGrantStatus.NotRequired
                val wantStandby = canPostNotifs &&
                    (recSettings.standbyNotificationEnabled || permState.isNoOverlayMode)
                ScreenRecordService.syncStandbyNotification(appContext, wantStandby)

                val canDraw = !permState.isNoOverlayMode
                val hasCamera = permState.camera == PermissionGrantStatus.Granted
                val shouldRunOverlay = canDraw && (overlayCfg.enabled || (recSettings.facecamEnabled && hasCamera))
                FloatingOverlayService.syncServiceState(appContext, shouldRunOverlay)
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
            val recSettings = settingsRepository.recordingSettings.first()
            val permState = permissionManager.permissionState.value
            val canDraw = !permState.isNoOverlayMode
            val hasCamera = permState.camera == PermissionGrantStatus.Granted
            if (overlayCfg.enabled && !canDraw) {
                // Automatically switch to No-Overlay Mode with zero nagging
                settingsRepository.setOverlayEnabled(false)
                FloatingOverlayService.syncServiceState(appContext, false)
            } else {
                FloatingOverlayService.syncServiceState(
                    appContext,
                    canDraw && (overlayCfg.enabled || (recSettings.facecamEnabled && hasCamera))
                )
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
