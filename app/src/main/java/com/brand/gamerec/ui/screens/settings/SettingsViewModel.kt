package com.brand.gamerec.ui.screens.settings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.gamerec.BuildConfig
import com.brand.gamerec.R
import com.brand.gamerec.core.icons.AppIconManager
import com.brand.gamerec.core.integrity.AppIntegrityChecker
import com.brand.gamerec.core.integrity.AppIntegrityStatus
import com.brand.gamerec.core.permissions.PermissionManager
import com.brand.gamerec.core.permissions.PermissionState
import com.brand.gamerec.data.repository.MediaLibraryRepository
import com.brand.gamerec.data.repository.ScopedStorageActionResult
import com.brand.gamerec.data.repository.StorageSummary
import com.brand.gamerec.recorder.capabilities.DeviceCapabilities
import com.brand.gamerec.recorder.capabilities.DeviceCapabilityInspector
import com.brand.gamerec.recorder.capabilities.EffectiveOutputSummary
import com.brand.gamerec.recorder.service.CapturaTileService
import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.settings.AppIconOption
import com.brand.gamerec.settings.AudioSourceMode
import com.brand.gamerec.settings.BitrateMode
import com.brand.gamerec.settings.FilenameTemplateParser
import com.brand.gamerec.settings.FontChoice
import com.brand.gamerec.settings.FullSettingsSnapshot
import com.brand.gamerec.settings.RecordingOrientation
import com.brand.gamerec.settings.ResolutionTier
import com.brand.gamerec.settings.SettingsBackupCodec
import com.brand.gamerec.settings.SettingsRepository
import com.brand.gamerec.settings.ThemeMode
import com.brand.gamerec.settings.VideoCodec
import com.brand.gamerec.settings.VideoContainer
import com.brand.gamerec.settings.WatermarkMode
import com.brand.gamerec.settings.WatermarkPosition
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import javax.inject.Inject

data class SettingsUiData(
    val snapshot: FullSettingsSnapshot,
    val capabilities: DeviceCapabilities,
    val effectiveSummary: EffectiveOutputSummary,
    val permissionState: PermissionState,
    val storageSummary: StorageSummary,
    val integrityStatus: AppIntegrityStatus,
    val searchQuery: String,
    val filenamePreview: String,
    val appVersionLabel: String,
    val isBusy: Boolean = false
)

sealed interface SettingsUiState {
    data object Loading : SettingsUiState
    data class Success(val data: SettingsUiData) : SettingsUiState
    data class Error(val message: String) : SettingsUiState
}

sealed interface SettingsUiEvent {
    data class ShowMessage(val message: String) : SettingsUiEvent
    data class LaunchIntentSender(val intentSender: IntentSender) : SettingsUiEvent
    data class LaunchIntent(val intent: Intent) : SettingsUiEvent
    data class ShareJsonBackup(val jsonText: String, val fileName: String) : SettingsUiEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val capabilityInspector: DeviceCapabilityInspector,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val permissionManager: PermissionManager,
    private val appIconManager: AppIconManager,
    private val backupCodec: SettingsBackupCodec,
    private val integrityChecker: AppIntegrityChecker
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val capabilitiesFlow = MutableStateFlow(capabilityInspector.inspect())
    private val integrityFlow = MutableStateFlow(integrityChecker.evaluateLocalInstall())
    private val busyFlow = MutableStateFlow(false)
    private var pendingCleanupIds: List<Long> = emptyList()

    private val _events = MutableSharedFlow<SettingsUiEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val baseCombine = combine(
        settingsRepository.fullSnapshot,
        capabilitiesFlow,
        permissionManager.permissionState,
        mediaLibraryRepository.observeStorageSummary(),
        searchQueryFlow
    ) { snapshot, capabilities, permissionState, storageSummary, query ->
        BaseTuple(snapshot, capabilities, permissionState, storageSummary, query)
    }

    private val advancedCombine = combine(
        integrityFlow,
        busyFlow
    ) { integrity, isBusy ->
        AdvancedTuple(integrity, isBusy)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        baseCombine,
        advancedCombine
    ) { tuple, adv ->
        val rec = tuple.snapshot.recordingSettings
        val preview = FilenameTemplateParser.preview(
            template = rec.filenameTemplate,
            gameName = rec.activeGameName,
            resolutionLabel = rec.resolvedResolutionLabel,
            fps = rec.fps,
            extension = rec.container.extension
        )
        val effectiveSummary = capabilityInspector.buildEffectiveSummary(rec, tuple.capabilities)
        SettingsUiState.Success(
            SettingsUiData(
                snapshot = tuple.snapshot,
                capabilities = tuple.capabilities,
                effectiveSummary = effectiveSummary,
                permissionState = tuple.permissionState,
                storageSummary = tuple.storageSummary,
                integrityStatus = adv.integrity,
                searchQuery = tuple.query,
                filenamePreview = preview,
                appVersionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                isBusy = adv.isBusy
            )
        ) as SettingsUiState
    }.catch { throwable ->
        emit(
            SettingsUiState.Error(
                throwable.localizedMessage ?: "Unable to load studio settings."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState.Loading
    )

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun refreshDiagnostics() {
        permissionManager.refreshPermissions()
        capabilitiesFlow.value = capabilityInspector.inspect()
        integrityFlow.value = integrityChecker.evaluateLocalInstall()
    }

    // Video Settings
    fun setResolutionTier(tier: ResolutionTier) = launchMutation {
        settingsRepository.setResolutionTier(tier)
    }

    fun setCustomResolution(width: Int, height: Int) = launchMutation {
        settingsRepository.setCustomResolution(width, height)
    }

    fun setTargetFps(fps: Int) = launchMutation {
        settingsRepository.setTargetFps(fps)
    }

    fun setBitrateMbps(mbps: Float) = launchMutation {
        settingsRepository.setBitrateMbps(mbps)
    }

    fun setBitrateMode(mode: BitrateMode) = launchMutation {
        settingsRepository.setBitrateMode(mode)
    }

    fun setVideoCodec(codec: VideoCodec) = launchMutation {
        settingsRepository.setVideoCodec(codec)
    }

    fun setVideoContainer(container: VideoContainer) = launchMutation {
        settingsRepository.setVideoContainer(container)
    }

    fun setOrientation(orientation: RecordingOrientation) = launchMutation {
        settingsRepository.setOrientation(orientation)
    }

    fun setKeyframeIntervalSec(seconds: Int) = launchMutation {
        settingsRepository.setKeyframeIntervalSec(seconds)
    }

    // Audio Settings
    fun setAudioSourceMode(mode: AudioSourceMode) = launchMutation {
        settingsRepository.setAudioSourceMode(mode)
    }

    fun setInternalAudioGain(gain: Float) = launchMutation {
        settingsRepository.setInternalAudioGain(gain)
    }

    fun setMicAudioGain(gain: Float) = launchMutation {
        settingsRepository.setMicAudioGain(gain)
    }

    fun setNoiseSuppression(enabled: Boolean) = launchMutation {
        settingsRepository.setNoiseSuppression(enabled)
    }

    fun setAudioSampleRateHz(sampleRateHz: Int) = launchMutation {
        settingsRepository.setAudioSampleRateHz(sampleRateHz)
    }

    fun setSeparateAudioTracks(enabled: Boolean) = launchMutation {
        settingsRepository.setSeparateAudioTracks(enabled)
    }

    // Recording Controls & Stop Methods
    fun setCountdownSeconds(seconds: Int) = launchMutation {
        settingsRepository.setCountdownSeconds(seconds)
    }

    fun setOverlayEnabled(enabled: Boolean) = launchMutation {
        settingsRepository.setOverlayEnabled(enabled)
    }

    fun setNotificationStopEnabled(enabled: Boolean) = launchMutation {
        settingsRepository.setNotificationStopEnabled(enabled)
    }

    fun setStandbyNotificationEnabled(enabled: Boolean) = launchMutation {
        settingsRepository.setStandbyNotificationEnabled(enabled)
    }

    fun setFacecamEnabled(enabled: Boolean) = launchMutation {
        settingsRepository.setFacecamEnabled(enabled)
    }

    fun setFacecamCorner(corner: WatermarkPosition) = launchMutation {
        settingsRepository.setFacecamCorner(corner)
    }

    fun setShakeToStopEnabled(enabled: Boolean) = launchMutation {
        settingsRepository.updateOverlayConfig { it.copy(shakeToStopEnabled = enabled) }
    }

    fun setShakeSensitivityG(sensitivityG: Float) = launchMutation {
        settingsRepository.updateOverlayConfig {
            it.copy(shakeSensitivityG = sensitivityG.coerceIn(1.1f, 3.5f))
        }
    }

    fun setAutoStopLowStorage(enabled: Boolean) = launchMutation {
        settingsRepository.setAutoStopLowStorage(enabled)
    }

    fun setLowStorageThresholdMb(mb: Int) = launchMutation {
        settingsRepository.setLowStorageThresholdMb(mb)
    }

    fun setPauseOnIncomingCall(enabled: Boolean) = launchMutation {
        settingsRepository.setPauseOnIncomingCall(enabled)
    }

    fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = appContext.getSystemService(StatusBarManager::class.java)
            if (statusBarManager != null) {
                statusBarManager.requestAddTileService(
                    ComponentName(appContext, CapturaTileService::class.java),
                    appContext.getString(R.string.tile_record_label),
                    android.graphics.drawable.Icon.createWithResource(
                        appContext,
                        R.drawable.ic_launcher_monochrome
                    ),
                    Executors.newSingleThreadExecutor()
                ) { resultCode ->
                    val message = when (resultCode) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                            "Captura Record tile added to Quick Settings."
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                            "Captura Record tile is already in Quick Settings."
                        else ->
                            "You can add Captura Record anytime from the Quick Settings edit panel."
                    }
                    _events.tryEmit(SettingsUiEvent.ShowMessage(message))
                }
                return
            }
        }
        _events.tryEmit(
            SettingsUiEvent.ShowMessage(
                "Swipe down Quick Settings twice and tap Edit to add Captura Record."
            )
        )
    }

    // Storage & Naming
    fun setSaveFolder(folder: String) = launchMutation {
        settingsRepository.setSaveFolder(folder)
        _events.tryEmit(
            SettingsUiEvent.ShowMessage(
                "Save folder set to Movies/Captura/${FilenameTemplateParser.sanitizeSegment(folder, "Captura")}."
            )
        )
    }

    fun setFilenameTemplate(template: String) = launchMutation {
        settingsRepository.setFilenameTemplate(template)
    }

    fun setAutoDeleteEnabled(enabled: Boolean) = launchMutation {
        settingsRepository.setAutoDeleteEnabled(enabled)
    }

    fun setAutoDeleteDays(days: Int) = launchMutation {
        settingsRepository.setAutoDeleteDays(days)
    }

    fun runAutoDeleteCleanupNow() {
        viewModelScope.launch {
            busyFlow.value = true
            val days = settingsRepository.getFullSnapshotNow().storageSettings.autoDeleteDays
            when (val res = mediaLibraryRepository.deleteOlderThanDays(days)) {
                is ScopedStorageActionResult.Success -> {
                    _events.emit(
                        SettingsUiEvent.ShowMessage(
                            "No recordings older than $days days found, or cleanup completed."
                        )
                    )
                }
                is ScopedStorageActionResult.RequiresUserConsent -> {
                    pendingCleanupIds = res.pendingIds
                    _events.emit(SettingsUiEvent.LaunchIntentSender(res.intentSender))
                }
                is ScopedStorageActionResult.Error -> {
                    _events.emit(SettingsUiEvent.ShowMessage(res.message))
                }
            }
            busyFlow.value = false
        }
    }

    fun onCleanupConsentResult(granted: Boolean) {
        val ids = pendingCleanupIds
        pendingCleanupIds = emptyList()
        if (!granted || ids.isEmpty()) return
        viewModelScope.launch {
            mediaLibraryRepository.confirmDeleteInRoom(ids)
            _events.emit(SettingsUiEvent.ShowMessage("Removed ${ids.size} expired recording(s)."))
        }
    }

    // Appearance & Optional Watermark
    fun setThemeMode(mode: ThemeMode) = launchMutation {
        settingsRepository.setThemeMode(mode)
    }

    fun setAccentPreset(preset: AccentPreset) = launchMutation {
        settingsRepository.setAccentPreset(preset)
        if (preset.prefersAmoled) {
            settingsRepository.setThemeMode(ThemeMode.AMOLED_BLACK)
        }
    }

    fun setCustomDualAccentHex(primaryHex: Long, secondaryHex: Long) = launchMutation {
        settingsRepository.setCustomAccentHex(primaryHex)
        settingsRepository.setCustomSecondaryHex(secondaryHex)
    }

    fun setFontChoice(fontChoice: FontChoice) = launchMutation {
        settingsRepository.setFontChoice(fontChoice)
    }

    fun setAppIconOption(option: AppIconOption) {
        viewModelScope.launch {
            settingsRepository.setAppIconOption(option)
            val applied = withContext(Dispatchers.Default) {
                appIconManager.applyAppIcon(option)
            }
            val msg = if (applied) {
                "App icon switched to ${option.label}. Launcher may take a moment to refresh."
            } else {
                "Saved icon preference (${option.label})."
            }
            _events.emit(SettingsUiEvent.ShowMessage(msg))
        }
    }

    fun setWatermarkMode(mode: WatermarkMode) = launchMutation {
        settingsRepository.updateWatermarkConfig { it.copy(mode = mode) }
    }

    fun setWatermarkText(text: String) = launchMutation {
        settingsRepository.updateWatermarkConfig { it.copy(text = text) }
    }

    fun setWatermarkImageUri(uri: Uri?) = launchMutation {
        if (uri != null) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        settingsRepository.updateWatermarkConfig {
            it.copy(
                mode = if (uri != null) WatermarkMode.IMAGE else it.mode,
                imageUri = uri?.toString()
            )
        }
    }

    fun setWatermarkPosition(position: WatermarkPosition) = launchMutation {
        settingsRepository.updateWatermarkConfig { it.copy(position = position) }
    }

    fun setWatermarkOpacity(opacity: Float) = launchMutation {
        settingsRepository.updateWatermarkConfig { it.copy(opacity = opacity) }
    }

    fun setWatermarkTextSizeSp(sizeSp: Float) = launchMutation {
        settingsRepository.updateWatermarkConfig { it.copy(textSizeSp = sizeSp) }
    }

    // Permissions inline actions
    fun onRuntimePermissionResult(permission: String, isGranted: Boolean, shouldShowRationale: Boolean) {
        permissionManager.onRuntimePermissionResult(permission, isGranted, shouldShowRationale)
    }

    fun openAppSettings() {
        _events.tryEmit(SettingsUiEvent.LaunchIntent(permissionManager.createAppSettingsIntent()))
    }

    fun openOverlaySystemSettings() {
        _events.tryEmit(SettingsUiEvent.LaunchIntent(permissionManager.createOverlaySettingsIntent()))
    }

    fun openBatteryOptimizationSettings() {
        _events.tryEmit(SettingsUiEvent.LaunchIntent(permissionManager.createBatteryOptimizationIntent()))
    }

    // Backup / Restore / Reset
    suspend fun generateBackupJson(): String {
        val snapshot = settingsRepository.getFullSnapshotNow()
        return backupCodec.encode(snapshot)
    }

    fun shareBackupJson() {
        viewModelScope.launch {
            val json = generateBackupJson()
            _events.emit(
                SettingsUiEvent.ShareJsonBackup(
                    jsonText = json,
                    fileName = "captura_settings_backup.json"
                )
            )
        }
    }

    fun writeBackupToUri(uri: Uri) {
        viewModelScope.launch {
            busyFlow.value = true
            val result = runCatching {
                val json = generateBackupJson()
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }
            }
            busyFlow.value = false
            _events.emit(
                SettingsUiEvent.ShowMessage(
                    if (result.isSuccess) "Settings backup saved as JSON."
                    else "Export failed: ${result.exceptionOrNull()?.localizedMessage ?: "Unknown error"}"
                )
            )
        }
    }

    fun importBackupJson(rawJson: String, onCompleted: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            busyFlow.value = true
            val decoded = backupCodec.decode(rawJson)
            if (decoded.isSuccess) {
                val snapshot = decoded.getOrThrow()
                settingsRepository.restoreFromSnapshot(snapshot)
                withContext(Dispatchers.Default) {
                    appIconManager.applyAppIcon(snapshot.themeConfig.appIcon)
                }
                busyFlow.value = false
                val msg = "All studio settings restored from JSON backup."
                _events.emit(SettingsUiEvent.ShowMessage(msg))
                onCompleted(true, msg)
            } else {
                busyFlow.value = false
                val errMsg = decoded.exceptionOrNull()?.localizedMessage ?: "Invalid backup JSON."
                onCompleted(false, errMsg)
            }
        }
    }

    fun readBackupFromUri(uri: Uri, onLoaded: (String) -> Unit) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                _events.emit(SettingsUiEvent.ShowMessage("Unable to read backup file."))
            } else {
                onLoaded(text)
            }
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            busyFlow.value = true
            settingsRepository.resetAllSettings(preserveOnboarding = true)
            withContext(Dispatchers.Default) {
                appIconManager.applyAppIcon(AppIconOption.DEFAULT)
            }
            busyFlow.value = false
            _events.emit(SettingsUiEvent.ShowMessage("All studio settings restored to defaults."))
        }
    }

    // About / Support Intents
    fun openRateApp() {
        val pkg = appContext.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val chosen = if (marketIntent.resolveActivity(appContext.packageManager) != null) {
            marketIntent
        } else {
            webIntent
        }
        _events.tryEmit(SettingsUiEvent.LaunchIntent(chosen))
    }

    fun openSupportEmail(isFeedback: Boolean) {
        val subject = if (isFeedback) {
            "Captura Feedback (v${BuildConfig.VERSION_NAME})"
        } else {
            "Captura Studio Support (v${BuildConfig.VERSION_NAME})"
        }
        val body = buildString {
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android API: ${Build.VERSION.SDK_INT}")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine()
            appendLine(if (isFeedback) "Feature suggestion / feedback:" else "How can we help?")
        }
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:support@captura.studio")
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        _events.tryEmit(SettingsUiEvent.LaunchIntent(intent))
    }

    private fun launchMutation(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
        }
    }

    private data class BaseTuple(
        val snapshot: FullSettingsSnapshot,
        val capabilities: DeviceCapabilities,
        val permissionState: PermissionState,
        val storageSummary: StorageSummary,
        val query: String
    )

    private data class AdvancedTuple(
        val integrity: AppIntegrityStatus,
        val isBusy: Boolean
    )
}
