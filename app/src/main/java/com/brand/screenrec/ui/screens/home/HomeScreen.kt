package com.brand.screenrec.ui.screens.home

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.screenrec.R
import com.brand.screenrec.recorder.controller.RecorderState
import com.brand.screenrec.settings.AudioSourceMode
import com.brand.screenrec.settings.VideoCodec
import com.brand.screenrec.ui.components.EffectiveOutputCard
import com.brand.screenrec.ui.components.VideoManualControls
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandDivider
import com.brand.screenrec.ui.theme.BrandEmptyState
import com.brand.screenrec.ui.theme.BrandLoadingView
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.BrandRecordButton
import com.brand.screenrec.ui.theme.BrandSectionHeader
import com.brand.screenrec.ui.theme.BrandSwitch
import com.brand.screenrec.ui.theme.BrandTopBar
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    allRequiredPermissionsGranted: Boolean,
    onOpenPermissions: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenFacecamSetup: () -> Unit = {},
    onOpenPlayer: (Long) -> Unit = {},
    onOpenEditor: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val extended = LocalCapturaColors.current

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.onMediaProjectionResult(result.resultCode, data)
        }
    }

    val launchScreenCaptureConsent: () -> Unit = {
        val mgr = context.getSystemService(MediaProjectionManager::class.java)
        if (mgr != null) {
            projectionLauncher.launch(mgr.createScreenCaptureIntent())
        }
    }

    val audioPermissionForRecordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchScreenCaptureConsent()
        } else {
            onOpenPermissions()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setFacecamEnabled(granted)
    }

    val recState = uiState.recorderState
    val settings = uiState.settings
    val isNoOverlayMode = uiState.permissionState.isNoOverlayMode
    val canEditSettings = recState is RecorderState.Idle || recState is RecorderState.Error

    val statusText = when (recState) {
        is RecorderState.Idle -> stringResource(R.string.tagline)
        is RecorderState.Countdown -> "COUNTDOWN • ${recState.secondsRemaining}S"
        is RecorderState.Recording -> "LIVE CAPTURE"
        is RecorderState.Paused -> "CAPTURE PAUSED"
        is RecorderState.Saving -> recState.statusText.uppercase()
        is RecorderState.Error -> "CAPTURE ATTENTION"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(extended.background)
            .testTag("home_screen")
    ) {
        BrandTopBar(
            title = stringResource(R.string.app_name),
            subtitle = statusText,
            showLogoMark = true,
            actions = {
                if (isNoOverlayMode) {
                    IconButton(
                        onClick = onOpenPermissions,
                        modifier = Modifier.testTag("home_no_overlay_badge")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = "No-Overlay Mode active",
                            tint = extended.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenOverlaySettings()
                        },
                        modifier = Modifier.testTag("home_hud_header_chip")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Layers,
                            contentDescription = stringResource(R.string.overlay_settings_title),
                            tint = extended.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 600.dp)) {
                if (!allRequiredPermissionsGranted) {
                    BrandCard(
                        borderColor = extended.recordRed,
                        onClick = onOpenPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_fix_permissions_banner")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Warning,
                                contentDescription = null,
                                tint = extended.recordRed,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.home_permissions_missing),
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.textPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (recState is RecorderState.Recording && recState.isInternalAudioSilentWarning) {
                    BrandCard(
                        borderColor = extended.warning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_internal_audio_warning")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.VolumeOff,
                                    contentDescription = null,
                                    tint = extended.warning,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "This app blocks internal audio capture.",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            BrandOutlinedButton(
                                text = "Switch to Mic Mode",
                                icon = Icons.Outlined.Mic,
                                onClick = viewModel::switchToMicAudio,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_switch_mic_button")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (recState is RecorderState.Error) {
                    val clipboardManager = LocalClipboardManager.current
                    var diagnosticCopied by remember(recState) { mutableStateOf(false) }
                    val fallbackLog = remember(recState, uiState.effectiveSummary, settings) {
                        recState.diagnosticLog ?: buildString {
                            appendLine("=== Captura Recording Diagnostic Log ===")
                            appendLine("Error: ${recState.message}")
                            appendLine("Codec: ${uiState.effectiveSummary.codec.label}")
                            appendLine("Format: ${settings.container.label} ${uiState.effectiveSummary.compactLabel}")
                            appendLine("Audio: ${settings.audioSourceMode.label} (${settings.audioSampleRateHz} Hz)")
                        }.trim()
                    }
                    BrandCard(
                        borderColor = extended.recordRed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_error_banner")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Warning,
                                    contentDescription = null,
                                    tint = extended.recordRed,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = recState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                BrandOutlinedButton(
                                    text = "Dismiss",
                                    onClick = viewModel::clearError,
                                    modifier = Modifier.testTag("home_error_dismiss_button")
                                )
                            }
                            recState.preservedRawFilePath?.let { rawPath ->
                                Text(
                                    text = "Raw capture preserved at: $rawPath",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.warning,
                                    modifier = Modifier.testTag("home_error_raw_path")
                                )
                            }
                            BrandOutlinedButton(
                                text = if (diagnosticCopied) "Diagnostic log copied" else "Copy diagnostic log",
                                icon = Icons.Outlined.ContentCopy,
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(fallbackLog))
                                    diagnosticCopied = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("copy_diagnostic_log_button")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                BrandCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 24.dp, horizontal = 16.dp)
                ) {
                    AnimatedContent(
                        targetState = recState,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                        label = "cockpit_state"
                    ) { state ->
                        when (state) {
                            is RecorderState.Idle,
                            is RecorderState.Error -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    BrandRecordButton(
                                        isRecording = false,
                                        isPaused = false,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val hasAudio = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            when {
                                                !hasAudio -> audioPermissionForRecordLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                !allRequiredPermissionsGranted -> onOpenPermissions()
                                                else -> launchScreenCaptureConsent()
                                            }
                                        },
                                        modifier = Modifier.testTag("home_record_button")
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Text(
                                        text = stringResource(R.string.home_tap_to_record),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = extended.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = uiState.effectiveSummary.compactLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extended.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            is RecorderState.Countdown -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(112.dp)
                                            .clip(CircleShape)
                                            .background(extended.surface)
                                            .border(2.dp, extended.primaryGradient, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${state.secondsRemaining}",
                                            style = MaterialTheme.typography.displayLarge.asTabularNumeric().copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = extended.gradientStart
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = "Starting ${state.captureLabel} capture...",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = extended.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    BrandOutlinedButton(
                                        text = "Cancel",
                                        icon = Icons.Outlined.Close,
                                        onClick = viewModel::cancelCountdown,
                                        modifier = Modifier.testTag("home_cancel_countdown_button")
                                    )
                                }
                            }

                            is RecorderState.Recording,
                            is RecorderState.Paused -> {
                                val isPaused = state is RecorderState.Paused
                                val elapsedMs = if (state is RecorderState.Paused) {
                                    state.elapsedMs
                                } else {
                                    (state as RecorderState.Recording).elapsedMs
                                }
                                val accent = if (isPaused) extended.warning else extended.recordRed

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    BrandRecordButton(
                                        isRecording = true,
                                        isPaused = isPaused,
                                        onClick = viewModel::stopRecording,
                                        size = 96.dp
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = formatTimer(elapsedMs),
                                        style = MaterialTheme.typography.displayLarge.asTabularNumeric().copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = accent,
                                        modifier = Modifier.testTag("home_live_timer")
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (isPaused) "PAUSED • NO FRAME GAP" else "RECORDING IN PROGRESS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extended.textSecondary
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        BrandOutlinedButton(
                                            text = if (isPaused) "Resume" else "Pause",
                                            icon = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                            onClick = {
                                                if (isPaused) viewModel.resumeRecording()
                                                else viewModel.pauseRecording()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("home_pause_resume_button")
                                        )
                                        BrandButton(
                                            text = "Stop",
                                            icon = Icons.Outlined.Stop,
                                            destructive = true,
                                            onClick = viewModel::stopRecording,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("home_stop_button")
                                        )
                                    }
                                }
                            }

                            is RecorderState.Saving -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    BrandLoadingView(message = state.statusText)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Validating & saving recording to Movies/Captura…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extended.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                BrandSectionHeader(title = stringResource(R.string.home_quick_presets))
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 8.dp)
                ) {
                    items(uiState.supportedPresets, key = { it.id }) { preset ->
                        val isSelected = settings.resolution == preset.resolution &&
                            settings.fps == preset.fps &&
                            settings.codec == preset.codec
                        BrandChip(
                            label = "${preset.title} • ${preset.resolution.label}/${preset.fps}",
                            selected = isSelected,
                            enabled = canEditSettings,
                            onClick = { viewModel.applyPreset(preset) },
                            modifier = Modifier.testTag("preset_chip_${preset.id}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                BrandSectionHeader(title = stringResource(R.string.home_last_recording))
                Spacer(modifier = Modifier.height(8.dp))
                val lastClip = uiState.lastRecording
                if (lastClip == null) {
                    BrandEmptyState(
                        title = "No Captures Yet",
                        subtitle = "Press the capture button above to save your first clip to Movies/Captura.",
                        icon = Icons.Outlined.VideoLibrary
                    )
                } else {
                    BrandCard(
                        onClick = { onOpenPlayer(lastClip.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_last_recording_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(extended.surface)
                                    .border(1.dp, extended.cardBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = "Play ${lastClip.title}",
                                    tint = extended.gradientStart,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lastClip.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = extended.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${lastClip.width}x${lastClip.height} • ${lastClip.fps} FPS • ${formatTimer(lastClip.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.textSecondary,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { onOpenEditor(lastClip.id) },
                                modifier = Modifier.testTag("home_last_recording_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit ${lastClip.title}",
                                    tint = extended.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                EffectiveOutputCard(summary = uiState.effectiveSummary)

                Spacer(modifier = Modifier.height(24.dp))

                BrandSectionHeader(title = "Manual Recording Settings")
                Spacer(modifier = Modifier.height(8.dp))
                BrandCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_manual_settings_card")
                ) {
                    VideoManualControls(
                        settings = settings,
                        capabilities = uiState.capabilities,
                        summary = uiState.effectiveSummary,
                        enabled = canEditSettings,
                        onResolutionSelected = viewModel::setResolutionTier,
                        onCustomResolutionApplied = viewModel::setCustomResolution,
                        onFpsSelected = viewModel::setTargetFps,
                        onBitrateChange = viewModel::setBitrateMbps,
                        onAutoBitrateClicked = viewModel::useAutoBitrate,
                        onBitrateModeSelected = viewModel::setBitrateMode,
                        onOrientationSelected = viewModel::setOrientation,
                        onCodecSelected = viewModel::setVideoCodec
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                BrandSectionHeader(title = "Audio & Facecam")
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioSourceMode.entries.forEach { mode ->
                        BrandChip(
                            selected = settings.audioSourceMode == mode,
                            enabled = canEditSettings,
                            onClick = { viewModel.setAudioSourceMode(mode) },
                            label = mode.label,
                            modifier = Modifier.testTag("audio_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                BrandCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = null,
                                tint = extended.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Facecam Capture",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.textPrimary
                                )
                                Text(
                                    text = buildString {
                                        append("${settings.facecamConfig.shape.label} • ${settings.facecamConfig.cornerSnap.label} • ${settings.facecamConfig.sizePercentageInt}%")
                                        if (isNoOverlayMode) append(" (recorded video only)")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.textSecondary
                                )
                            }
                            BrandSwitch(
                                checked = settings.facecamEnabled,
                                enabled = canEditSettings,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        val hasCam = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasCam) {
                                            viewModel.setFacecamEnabled(true)
                                        } else {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    } else {
                                        viewModel.setFacecamEnabled(false)
                                    }
                                },
                                modifier = Modifier.testTag("home_facecam_switch")
                            )
                        }

                        BrandDivider()

                        BrandOutlinedButton(
                            text = "Configure Facecam Preview & Shape",
                            icon = Icons.Outlined.Tune,
                            onClick = onOpenFacecamSetup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_facecam_setup_button")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CapabilityPill(
                        icon = Icons.Outlined.HighQuality,
                        label = "${uiState.capabilities.maxDisplayRefreshHz}Hz",
                        modifier = Modifier.weight(1f)
                    )
                    CapabilityPill(
                        icon = Icons.Outlined.GraphicEq,
                        label = settings.audioSourceMode.label,
                        modifier = Modifier.weight(1f)
                    )
                    CapabilityPill(
                        icon = Icons.Outlined.Layers,
                        label = if (VideoCodec.H265 in uiState.capabilities.supportedCodecs) "HEVC" else "H.264",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (isNoOverlayMode) {
                    BrandCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_no_overlay_alternatives_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "No-Overlay Controls Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.textPrimary
                            )
                            Text(
                                text = "Use the notification bar (Start / Pause / Stop / Close), Quick Settings tile, Shake-to-Stop, or the Start button above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.textSecondary
                            )
                        }
                    }
                } else {
                    BrandOutlinedButton(
                        text = "Customize Floating HUD & Shake Stop",
                        icon = Icons.Outlined.Layers,
                        onClick = onOpenOverlaySettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_floating_hud_button")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CapabilityPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    val extended = LocalCapturaColors.current
    BrandCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = extended.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = extended.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatTimer(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
