package com.brand.gamerec.ui.screens.home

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
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.gamerec.R
import com.brand.gamerec.recorder.controller.RecorderState
import com.brand.gamerec.settings.AudioSourceMode
import com.brand.gamerec.settings.VideoCodec
import com.brand.gamerec.ui.components.EffectiveOutputCard
import com.brand.gamerec.ui.components.VideoManualControls
import com.brand.gamerec.ui.theme.AnimatedGradientRecordButton
import com.brand.gamerec.ui.theme.GlassSurfaceCard
import com.brand.gamerec.ui.theme.JetBrainsMonoFamily
import com.brand.gamerec.ui.theme.LocalCapturaColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    allRequiredPermissionsGranted: Boolean,
    onOpenPermissions: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.onMediaProjectionResult(result.resultCode, data)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setFacecamEnabled(granted)
    }

    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current
    val recState = uiState.recorderState
    val settings = uiState.settings
    val isNoOverlayMode = uiState.permissionState.isNoOverlayMode
    val canEditSettings = recState is RecorderState.Idle || recState is RecorderState.Error

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("home_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 600.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val dotColor = when {
                            recState is RecorderState.Recording -> extended.recordLive
                            recState is RecorderState.Paused -> extended.warning
                            allRequiredPermissionsGranted -> extended.success
                            else -> MaterialTheme.colorScheme.error
                        }
                        val statusText = when (recState) {
                            is RecorderState.Idle -> stringResource(R.string.home_ready)
                            is RecorderState.Countdown -> "COUNTDOWN • ${recState.secondsRemaining}S"
                            is RecorderState.Recording -> "LIVE CAPTURE"
                            is RecorderState.Paused -> "CAPTURE PAUSED"
                            is RecorderState.Saving -> "SAVING TO MOVIES/CAPTURA"
                            is RecorderState.Error -> "CAPTURE ATTENTION"
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isNoOverlayMode) {
                    Surface(
                        shape = CircleShape,
                        color = extended.secondaryAccent.copy(alpha = 0.14f),
                        modifier = Modifier
                            .border(1.dp, extended.secondaryAccent.copy(alpha = 0.5f), CircleShape)
                            .testTag("home_no_overlay_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = "No-Overlay Mode active",
                                tint = extended.secondaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "NO-OVERLAY",
                                style = MaterialTheme.typography.labelMedium,
                                color = extended.secondaryAccent
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenOverlaySettings()
                        },
                        shape = CircleShape,
                        color = primary.copy(alpha = 0.14f),
                        modifier = Modifier
                            .border(
                                1.dp,
                                Brush.linearGradient(extended.accentGradient),
                                CircleShape
                            )
                            .testTag("home_hud_header_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = stringResource(R.string.overlay_settings_title),
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "HUD",
                                style = MaterialTheme.typography.labelLarge,
                                color = primary
                            )
                        }
                    }
                }
            }

            if (!allRequiredPermissionsGranted) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    onClick = onOpenPermissions,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                            MaterialTheme.shapes.medium
                        )
                        .testTag("home_fix_permissions_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.home_permissions_missing),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (recState is RecorderState.Recording && recState.isInternalAudioSilentWarning) {
                Spacer(modifier = Modifier.height(14.dp))
                GlassSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("home_internal_audio_warning")) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            tint = extended.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Internal game audio appears silent or blocked by this app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (recState is RecorderState.Error) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error, MaterialTheme.shapes.medium)
                        .testTag("home_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = recState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearError) {
                            Text("Dismiss")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Hero Record Cockpit Card
            GlassSurfaceCard(
                shape = MaterialTheme.shapes.extraLarge,
                highlightBorder = recState !is RecorderState.Idle,
                modifier = Modifier.fillMaxWidth()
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 26.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AnimatedGradientRecordButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (!allRequiredPermissionsGranted) {
                                            onOpenPermissions()
                                        } else {
                                            val mgr = context.getSystemService(MediaProjectionManager::class.java)
                                            if (mgr != null) {
                                                projectionLauncher.launch(mgr.createScreenCaptureIntent())
                                            }
                                        }
                                    }
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = stringResource(R.string.home_tap_to_record),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = uiState.effectiveSummary.compactLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = primary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is RecorderState.Countdown -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(124.dp)
                                        .clip(CircleShape)
                                        .background(primary.copy(alpha = 0.16f))
                                        .border(2.dp, Brush.linearGradient(extended.accentGradient), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${state.secondsRemaining}",
                                        style = MaterialTheme.typography.displayLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        color = primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(18.dp))
                                Text(
                                    text = "Starting ${state.activeGameName} capture...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                OutlinedButton(
                                    onClick = viewModel::cancelCountdown,
                                    modifier = Modifier.testTag("home_cancel_countdown_button")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cancel")
                                }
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
                            val accent = if (isPaused) extended.warning else extended.recordLive

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 30.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = formatTimer(elapsedMs),
                                    style = MaterialTheme.typography.displayLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = accent,
                                    modifier = Modifier.testTag("home_live_timer")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (isPaused) "PAUSED • NO FRAME GAP" else "RECORDING IN PROGRESS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(24.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            if (isPaused) viewModel.resumeRecording()
                                            else viewModel.pauseRecording()
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .testTag("home_pause_resume_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isPaused) "Resume" else "Pause")
                                    }

                                    Button(
                                        onClick = viewModel::stopRecording,
                                        shape = MaterialTheme.shapes.medium,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extended.recordLive,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(52.dp)
                                            .testTag("home_stop_button")
                                    ) {
                                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Stop")
                                    }
                                }
                            }
                        }

                        is RecorderState.Saving -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = primary)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Saving to Movies/Captura...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Live Effective Output Summary Card
            EffectiveOutputCard(summary = uiState.effectiveSummary)

            Spacer(modifier = Modifier.height(20.dp))

            // Quick Quality Presets
            Text(
                text = stringResource(R.string.home_quick_presets),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 8.dp)
            ) {
                items(uiState.supportedPresets, key = { it.id }) { preset ->
                    val isSelected = settings.resolution == preset.resolution &&
                        settings.fps == preset.fps &&
                        settings.codec == preset.codec
                    GlassSurfaceCard(
                        highlightBorder = isSelected,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .width(156.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(enabled = canEditSettings) {
                                viewModel.applyPreset(preset)
                            }
                            .testTag("preset_chip_${preset.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${preset.resolution.label} • ${preset.fps} FPS",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${preset.codec.label} • ${preset.bitrateMbps.toInt()} Mbps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Full Manual Recording Settings right on Home
            Text(
                text = "Manual Recording Settings",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))
            GlassSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("home_manual_settings_card")) {
                VideoManualControls(
                    settings = settings,
                    capabilities = uiState.capabilities,
                    summary = uiState.effectiveSummary,
                    enabled = canEditSettings,
                    onResolutionSelected = viewModel::setResolutionTier,
                    onCustomResolutionApplied = viewModel::setCustomResolution,
                    onFpsSelected = viewModel::setTargetFps,
                    onBitrateChange = viewModel::setBitrateMbps,
                    onBitrateModeSelected = viewModel::setBitrateMode,
                    onOrientationSelected = viewModel::setOrientation,
                    onCodecSelected = viewModel::setVideoCodec,
                    modifier = Modifier.padding(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Audio Source & Facecam (Recording-only compatible)
            Text(
                text = "Audio & Facecam",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AudioSourceMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.audioSourceMode == mode,
                        onClick = {
                            if (canEditSettings) viewModel.setAudioSourceMode(mode)
                        },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.testTag("audio_mode_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Facecam Capture", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (isNoOverlayMode) {
                                "Composited into recorded video only (no preview window)"
                            } else {
                                "Composited into recording • corner ${settings.facecamCorner.label}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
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
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CapabilityPill(
                    icon = Icons.Filled.HighQuality,
                    label = "${uiState.capabilities.maxDisplayRefreshHz}Hz Screen",
                    modifier = Modifier.weight(1f)
                )
                CapabilityPill(
                    icon = Icons.Filled.GraphicEq,
                    label = settings.audioSourceMode.label,
                    modifier = Modifier.weight(1f)
                )
                CapabilityPill(
                    icon = Icons.Filled.Layers,
                    label = if (VideoCodec.H265 in uiState.capabilities.supportedCodecs) "HEVC Ready" else "H.264 Ready",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isNoOverlayMode) {
                GlassSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_no_overlay_alternatives_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No-Overlay Controls Active",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.secondaryAccent
                        )
                        Text(
                            text = "Use the ongoing notification bar (Start / Pause / Stop), Quick Settings tile, Shake-to-Stop, or the Start button above. Floating HUD is automatically hidden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onOpenOverlaySettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("home_floating_hud_button")
                ) {
                    Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Customize Floating HUD & Shake Stop")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CapabilityPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    GlassSurfaceCard(
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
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
