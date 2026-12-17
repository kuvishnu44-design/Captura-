package com.brand.gamerec.ui.screens.settings

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.gamerec.R
import com.brand.gamerec.core.permissions.PermissionStep
import com.brand.gamerec.settings.WatermarkMode
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onOpenPermissions: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var showTemplateDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var showCustomHexDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var exportedJsonSnapshot by remember { mutableStateOf("") }
    var showResetDialog by remember { mutableStateOf(false) }
    var activeAboutDoc by remember { mutableStateOf<AboutDocType?>(null) }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val activity = context as? Activity
        results.forEach { (perm, granted) ->
            val rationale = activity?.shouldShowRequestPermissionRationale(perm) ?: false
            viewModel.onRuntimePermissionResult(perm, granted, rationale)
        }
    }

    val facecamPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val activity = context as? Activity
        val rationale = activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) ?: false
        viewModel.onRuntimePermissionResult(Manifest.permission.CAMERA, granted, rationale)
        viewModel.setFacecamEnabled(granted)
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar("Camera permission is needed to composite Facecam.")
            }
        }
    }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onCleanupConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    val createBackupDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.writeBackupToUri(uri)
        }
    }

    val openBackupDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.readBackupFromUri(uri) { raw ->
                viewModel.importBackupJson(raw) { ok, msg ->
                    if (ok) showBackupDialog = false
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDiagnostics()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is SettingsUiEvent.LaunchIntentSender -> {
                    consentLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
                }
                is SettingsUiEvent.LaunchIntent -> {
                    try {
                        context.startActivity(event.intent)
                    } catch (_: ActivityNotFoundException) {
                        snackbarHostState.showSnackbar("No compatible app found on this device.")
                    }
                }
                is SettingsUiEvent.ShareJsonBackup -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_SUBJECT, event.fileName)
                        putExtra(Intent.EXTRA_TEXT, event.jsonText)
                    }
                    try {
                        context.startActivity(Intent.createChooser(shareIntent, "Share Captura Settings Backup"))
                    } catch (_: ActivityNotFoundException) {
                        snackbarHostState.showSnackbar("No share target available.")
                    }
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent,
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen")
    ) { innerPadding ->
        when (val state = uiState) {
            SettingsUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Loading Studio Settings…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is SettingsUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.widthIn(max = 460.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Settings Unavailable",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                            Button(onClick = viewModel::refreshDiagnostics) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            is SettingsUiState.Success -> {
                val data = state.data
                val snapshot = data.snapshot
                val rec = snapshot.recordingSettings
                val query = data.searchQuery

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 620.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        OutlinedTextField(
                            value = query,
                            onValueChange = viewModel::setSearchQuery,
                            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_settings_input")
                        )

                        val anyVisible = hasAnyMatchingSetting(query)
                        if (!anyVisible) {
                            Surface(
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_search_empty")
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SearchOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "No settings match \"$query\"",
                                        style = MaterialTheme.typography.titleMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Try searching for 4K, FPS, microphone, shake, template, AMOLED, icon, or backup.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    OutlinedButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Text("Clear Search")
                                    }
                                }
                            }
                        } else {
                            PermissionsSettingsSection(
                                permissionState = data.permissionState,
                                searchQuery = query,
                                onOpenPermissionsWizard = onOpenPermissions,
                                onFixPermissionStep = { step ->
                                    when (step) {
                                        PermissionStep.RECORD_AUDIO,
                                        PermissionStep.POST_NOTIFICATIONS,
                                        PermissionStep.CAMERA -> {
                                            val perm = step.manifestPermission
                                            if (perm != null) {
                                                runtimePermLauncher.launch(arrayOf(perm))
                                            } else {
                                                viewModel.openAppSettings()
                                            }
                                        }
                                        PermissionStep.SYSTEM_ALERT_WINDOW -> viewModel.openOverlaySystemSettings()
                                        PermissionStep.BATTERY_OPTIMIZATION -> viewModel.openBatteryOptimizationSettings()
                                    }
                                }
                            )

                            VideoSettingsSection(
                                icon = Icons.Filled.Videocam,
                                settings = rec,
                                capabilities = data.capabilities,
                                effectiveSummary = data.effectiveSummary,
                                searchQuery = query,
                                onResolutionSelected = viewModel::setResolutionTier,
                                onCustomResolutionApplied = viewModel::setCustomResolution,
                                onFpsSelected = viewModel::setTargetFps,
                                onBitrateChange = viewModel::setBitrateMbps,
                                onBitrateModeSelected = viewModel::setBitrateMode,
                                onCodecSelected = viewModel::setVideoCodec,
                                onContainerSelected = viewModel::setVideoContainer,
                                onOrientationSelected = viewModel::setOrientation,
                                onKeyframeChange = viewModel::setKeyframeIntervalSec
                            )

                            AudioSettingsSection(
                                icon = Icons.Filled.GraphicEq,
                                settings = rec,
                                searchQuery = query,
                                onSourceSelected = viewModel::setAudioSourceMode,
                                onInternalGainChange = viewModel::setInternalAudioGain,
                                onMicGainChange = viewModel::setMicAudioGain,
                                onNoiseSuppressionChange = viewModel::setNoiseSuppression,
                                onSampleRateSelected = viewModel::setAudioSampleRateHz,
                                onSeparateTracksChange = viewModel::setSeparateAudioTracks
                            )

                            RecordingControlsSection(
                                icon = Icons.Filled.RadioButtonChecked,
                                settings = rec,
                                overlayConfig = snapshot.overlayConfig,
                                permissionState = data.permissionState,
                                searchQuery = query,
                                onCountdownSelected = viewModel::setCountdownSeconds,
                                onBubbleEnabledChange = viewModel::setOverlayEnabled,
                                onNotificationStopChange = viewModel::setNotificationStopEnabled,
                                onStandbyNotificationChange = viewModel::setStandbyNotificationEnabled,
                                onFacecamEnabledChange = { enable ->
                                    if (enable) {
                                        val hasCam = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasCam) {
                                            viewModel.setFacecamEnabled(true)
                                        } else {
                                            facecamPermLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    } else {
                                        viewModel.setFacecamEnabled(false)
                                    }
                                },
                                onFacecamCornerSelected = viewModel::setFacecamCorner,
                                onShakeStopChange = viewModel::setShakeToStopEnabled,
                                onShakeSensitivityChange = viewModel::setShakeSensitivityG,
                                onRequestQuickTile = viewModel::requestAddQuickSettingsTile,
                                onAutoStopLowStorageChange = viewModel::setAutoStopLowStorage,
                                onLowStorageThresholdChange = viewModel::setLowStorageThresholdMb,
                                onPauseOnCallChange = viewModel::setPauseOnIncomingCall
                            )

                            StorageSettingsSection(
                                icon = Icons.Filled.Folder,
                                storageSettings = snapshot.storageSettings,
                                storageSummary = data.storageSummary,
                                filenamePreview = data.filenamePreview,
                                searchQuery = query,
                                onEditSaveFolder = { showFolderDialog = true },
                                onEditFilenameTemplate = { showTemplateDialog = true },
                                onAutoDeleteChange = viewModel::setAutoDeleteEnabled,
                                onAutoDeleteDaysChange = viewModel::setAutoDeleteDays,
                                onCleanUpNow = viewModel::runAutoDeleteCleanupNow
                            )

                            AppearanceAndWatermarkSection(
                                themeConfig = snapshot.themeConfig,
                                watermarkConfig = snapshot.watermarkConfig,
                                searchQuery = query,
                                onThemeModeSelected = viewModel::setThemeMode,
                                onAccentPresetSelected = viewModel::setAccentPreset,
                                onOpenCustomAccentHex = { showCustomHexDialog = true },
                                onFontChoiceSelected = viewModel::setFontChoice,
                                onAppIconSelected = viewModel::setAppIconOption,
                                onOpenWatermarkStudio = { showWatermarkDialog = true }
                            )

                            OverlayLinkSection(
                                overlayConfig = snapshot.overlayConfig,
                                permissionState = data.permissionState,
                                searchQuery = query,
                                onOpenOverlaySettings = onOpenOverlaySettings
                            )

                            BackupAndResetSection(
                                searchQuery = query,
                                onOpenBackupRestore = {
                                    scope.launch {
                                        exportedJsonSnapshot = viewModel.generateBackupJson()
                                        showBackupDialog = true
                                    }
                                },
                                onOpenResetDialog = { showResetDialog = true }
                            )

                            AboutAndPrivacySection(
                                appVersionLabel = data.appVersionLabel,
                                integrityStatus = data.integrityStatus,
                                searchQuery = query,
                                onOpenDoc = { activeAboutDoc = it },
                                onRateApp = viewModel::openRateApp,
                                onContactSupport = { viewModel.openSupportEmail(isFeedback = false) },
                                onSendFeedback = { viewModel.openSupportEmail(isFeedback = true) }
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                if (showTemplateDialog) {
                    FilenameTemplateDialog(
                        currentTemplate = rec.filenameTemplate,
                        activeGameName = rec.activeGameName,
                        resolutionLabel = rec.resolvedResolutionLabel,
                        fps = rec.fps,
                        container = rec.container,
                        onDismiss = { showTemplateDialog = false },
                        onSave = viewModel::setFilenameTemplate
                    )
                }

                if (showFolderDialog) {
                    SaveFolderDialog(
                        currentFolder = snapshot.storageSettings.saveFolder,
                        onDismiss = { showFolderDialog = false },
                        onSave = viewModel::setSaveFolder
                    )
                }

                if (showWatermarkDialog) {
                    WatermarkStudioDialog(
                        config = snapshot.watermarkConfig,
                        onModeChange = viewModel::setWatermarkMode,
                        onTextChange = viewModel::setWatermarkText,
                        onImagePicked = viewModel::setWatermarkImageUri,
                        onPositionChange = viewModel::setWatermarkPosition,
                        onOpacityChange = viewModel::setWatermarkOpacity,
                        onTextSizeChange = viewModel::setWatermarkTextSizeSp,
                        onDismiss = { showWatermarkDialog = false }
                    )
                }

                if (showCustomHexDialog) {
                    CustomAccentHexDialog(
                        initialPrimaryHex = snapshot.themeConfig.customAccentHex,
                        initialSecondaryHex = snapshot.themeConfig.customSecondaryHex,
                        onDismiss = { showCustomHexDialog = false },
                        onApply = viewModel::setCustomDualAccentHex
                    )
                }

                if (showBackupDialog) {
                    BackupRestoreDialog(
                        exportedJson = exportedJsonSnapshot,
                        onSaveToFile = { createBackupDocLauncher.launch("captura_settings_backup.json") },
                        onOpenFromFile = { openBackupDocLauncher.launch(arrayOf("application/json", "text/*")) },
                        onShareJson = viewModel::shareBackupJson,
                        onRestoreJson = { raw, cb -> viewModel.importBackupJson(raw, cb) },
                        onDismiss = { showBackupDialog = false }
                    )
                }

                if (showResetDialog) {
                    ResetAllSettingsDialog(
                        onConfirmReset = viewModel::resetAllSettings,
                        onDismiss = { showResetDialog = false }
                    )
                }

                activeAboutDoc?.let { doc ->
                    AboutDocumentDialog(
                        docType = doc,
                        onDismiss = { activeAboutDoc = null }
                    )
                }
            }
        }
    }
}

private val searchableKeywords = listOf(
    "video", "resolution", "4k", "1440", "1080", "720", "480", "native", "custom", "fps", "frame rate",
    "24", "30", "45", "60", "90", "120", "hz", "bitrate", "mbps", "vbr", "cbr", "quality", "codec",
    "h.264", "h.265", "hevc", "avc", "container", "mp4", "mkv", "webm", "format", "orientation",
    "original", "landscape", "portrait", "auto", "keyframe", "idr",
    "audio", "source", "game", "mic", "muted", "gain", "volume", "internal", "noise", "suppression",
    "sample", "rate", "44.1", "48", "khz", "track", "separate", "aac", "dual",
    "recording", "countdown", "timer", "delay", "stop", "bubble", "notification", "standby", "shake",
    "tile", "quick settings", "sensitivity", "low storage", "auto-stop", "pause", "call", "incoming",
    "storage", "folder", "path", "movies", "captura", "filename", "template", "date", "time", "usage",
    "space", "free", "auto-delete", "cleanup", "old", "days",
    "appearance", "theme", "surface", "amoled", "dark", "light", "system", "accent", "color", "neon",
    "cyber", "toxic", "crimson", "sunset", "ice", "purple", "gold", "stealth", "gradient", "hex",
    "font", "typography", "orbitron", "chakra", "space grotesk", "rajdhani", "mono", "icon", "launcher",
    "alternate", "watermark", "logo", "text", "image", "none",
    "overlay", "floating", "hud", "facecam", "handedness",
    "permissions", "microphone", "camera", "battery",
    "backup", "restore", "json", "export", "import", "reset", "defaults",
    "about", "version", "privacy", "policy", "terms", "disclaimer", "licenses", "rate", "support",
    "feedback", "paid", "integrity"
)

private fun hasAnyMatchingSetting(query: String): Boolean {
    val clean = query.trim()
    if (clean.isEmpty()) return true
    return searchableKeywords.any { it.contains(clean, ignoreCase = true) }
}
