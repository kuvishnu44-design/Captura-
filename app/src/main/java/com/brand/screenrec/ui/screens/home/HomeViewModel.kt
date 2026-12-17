package com.brand.screenrec.ui.screens.home

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.screenrec.core.permissions.PermissionManager
import com.brand.screenrec.core.permissions.PermissionState
import com.brand.screenrec.data.local.RecordingDao
import com.brand.screenrec.data.local.RecordingEntity
import com.brand.screenrec.recorder.capabilities.DeviceCapabilities
import com.brand.screenrec.recorder.capabilities.DeviceCapabilityInspector
import com.brand.screenrec.recorder.capabilities.EffectiveOutputSummary
import com.brand.screenrec.recorder.controller.RecorderController
import com.brand.screenrec.recorder.controller.RecorderState
import com.brand.screenrec.settings.AudioSourceMode
import com.brand.screenrec.settings.BitrateMode
import com.brand.screenrec.settings.RecordingOrientation
import com.brand.screenrec.settings.RecordingSettings
import com.brand.screenrec.settings.ResolutionTier
import com.brand.screenrec.settings.SettingsRepository
import com.brand.screenrec.settings.VideoCodec
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QuickQualityPreset(
    val id: String,
    val title: String,
    val resolution: ResolutionTier,
    val fps: Int,
    val bitrateMbps: Float,
    val codec: VideoCodec
)

data class HomeUiState(
    val recorderState: RecorderState = RecorderState.Idle,
    val settings: RecordingSettings = RecordingSettings(),
    val capabilities: DeviceCapabilities = DeviceCapabilities(),
    val effectiveSummary: EffectiveOutputSummary = EffectiveOutputSummary(
        width = 1080,
        height = 1920,
        fps = 60,
        bitrateMbps = 16f,
        bitrateMode = BitrateMode.VBR,
        codec = VideoCodec.H264,
        codecFallbackActive = false,
        orientation = RecordingOrientation.ORIGINAL,
        estimatedMbPerMinute = 121.4f,
        displayRefreshNote = null
    ),
    val permissionState: PermissionState = PermissionState(),
    val supportedPresets: List<QuickQualityPreset> = emptyList(),
    val lastRecording: RecordingEntity? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val recorderController: RecorderController,
    private val capabilityInspector: DeviceCapabilityInspector,
    private val settingsRepository: SettingsRepository,
    permissionManager: PermissionManager,
    recordingDao: RecordingDao
) : ViewModel() {

    private val candidatePresets = listOf(
        QuickQualityPreset("720p30", "Battery Saver", ResolutionTier.HD_720, 30, 5f, VideoCodec.H264),
        QuickQualityPreset("720p60", "HD 60 FPS", ResolutionTier.HD_720, 60, 5f, VideoCodec.H264),
        QuickQualityPreset("1080p60", "Balanced Pro", ResolutionTier.FHD_1080, 60, 16f, VideoCodec.H264),
        QuickQualityPreset("1440p90", "Smooth QHD", ResolutionTier.QHD_1440, 90, 25f, VideoCodec.H265),
        QuickQualityPreset("4k120", "Ultra 4K", ResolutionTier.UHD_4K, 120, 50f, VideoCodec.H265)
    )

    val uiState: StateFlow<HomeUiState> = combine(
        recorderController.state,
        settingsRepository.recordingSettings,
        recorderController.capabilities,
        permissionManager.permissionState,
        recordingDao.observeLatest()
    ) { recState, settings, caps, permState, latestRecording ->
        val filtered = candidatePresets.filter { preset ->
            caps.isPresetSupported(preset.codec, preset.resolution, preset.fps)
        }.ifEmpty {
            listOf(candidatePresets.first())
        }
        val summary = capabilityInspector.buildEffectiveSummary(settings, caps)
        HomeUiState(
            recorderState = recState,
            settings = settings,
            capabilities = caps,
            effectiveSummary = summary,
            permissionState = permState,
            supportedPresets = filtered,
            lastRecording = latestRecording
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(supportedPresets = candidatePresets.take(3))
    )

    fun onMediaProjectionResult(resultCode: Int, data: Intent) {
        recorderController.startCountdownAndRecord(resultCode, data)
    }

    fun cancelCountdown() = recorderController.cancelCountdown()

    fun pauseRecording() = recorderController.pause()

    fun resumeRecording() = recorderController.resume()

    fun stopRecording() = recorderController.stop()

    fun switchToMicAudio() = recorderController.switchToMicAudio()

    fun clearError() = recorderController.clearError()

    fun applyPreset(preset: QuickQualityPreset) {
        viewModelScope.launch {
            settingsRepository.applyQuickPreset(
                resolution = preset.resolution,
                fps = preset.fps,
                bitrateMbps = preset.bitrateMbps,
                codec = preset.codec
            )
        }
    }

    fun setResolutionTier(tier: ResolutionTier) {
        viewModelScope.launch { settingsRepository.setResolutionTier(tier) }
    }

    fun setCustomResolution(width: Int, height: Int) {
        viewModelScope.launch { settingsRepository.setCustomResolution(width, height) }
    }

    fun setTargetFps(fps: Int) {
        viewModelScope.launch { settingsRepository.setTargetFps(fps) }
    }

    fun setBitrateMbps(mbps: Float) {
        viewModelScope.launch { settingsRepository.setBitrateMbps(mbps) }
    }

    fun useAutoBitrate() {
        viewModelScope.launch { settingsRepository.useAutoBitrate() }
    }

    fun setBitrateMode(mode: BitrateMode) {
        viewModelScope.launch { settingsRepository.setBitrateMode(mode) }
    }

    fun setOrientation(orientation: RecordingOrientation) {
        viewModelScope.launch { settingsRepository.setOrientation(orientation) }
    }

    fun setVideoCodec(codec: VideoCodec) {
        viewModelScope.launch { settingsRepository.setVideoCodec(codec) }
    }

    fun setAudioSourceMode(mode: AudioSourceMode) {
        viewModelScope.launch { settingsRepository.setAudioSourceMode(mode) }
    }

    fun setFacecamEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setFacecamEnabled(enabled) }
    }

    fun setStandbyNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setStandbyNotificationEnabled(enabled) }
    }
}
