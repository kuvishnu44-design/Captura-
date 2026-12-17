package com.brand.gamerec.ui.screens.settings

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.brand.gamerec.core.permissions.PermissionState
import com.brand.gamerec.data.repository.StorageSummary
import com.brand.gamerec.overlay.model.OverlayConfig
import com.brand.gamerec.recorder.capabilities.DeviceCapabilities
import com.brand.gamerec.recorder.capabilities.EffectiveOutputSummary
import com.brand.gamerec.settings.AudioSampleRate
import com.brand.gamerec.settings.AudioSourceMode
import com.brand.gamerec.settings.BitrateMode
import com.brand.gamerec.settings.RecordingOrientation
import com.brand.gamerec.settings.RecordingSettings
import com.brand.gamerec.settings.ResolutionTier
import com.brand.gamerec.settings.StorageSettings
import com.brand.gamerec.settings.VideoCodec
import com.brand.gamerec.settings.VideoContainer
import com.brand.gamerec.settings.WatermarkPosition
import com.brand.gamerec.ui.components.EffectiveOutputCard
import com.brand.gamerec.ui.components.VideoManualControls
import com.brand.gamerec.ui.theme.BrandCard
import com.brand.gamerec.ui.theme.BrandChip
import com.brand.gamerec.ui.theme.BrandDivider
import com.brand.gamerec.ui.theme.BrandOutlinedButton
import com.brand.gamerec.ui.theme.BrandProgressBar
import com.brand.gamerec.ui.theme.BrandSectionHeader
import com.brand.gamerec.ui.theme.BrandSlider
import com.brand.gamerec.ui.theme.BrandSwitch
import com.brand.gamerec.ui.theme.LocalCapturaColors
import com.brand.gamerec.ui.theme.asTabularNumeric
import java.util.Locale
import kotlin.math.roundToInt

internal fun matchesSearch(query: String, vararg terms: String): Boolean {
    val clean = query.trim()
    if (clean.isEmpty()) return true
    return terms.any { it.contains(clean, ignoreCase = true) }
}

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun SettingsGroupCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandSectionHeader(title = title)
        BrandCard(
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content
            )
        }
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val haptics = LocalHapticFeedback.current
    val extended = LocalCapturaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = extended.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        BrandSwitch(
            checked = checked,
            onCheckedChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            },
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
internal fun SettingActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    testTag: String = "",
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val extended = LocalCapturaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = extended.textSecondary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = extended.textSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = extended.textSecondary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoSettingsSection(
    icon: ImageVector,
    settings: RecordingSettings,
    capabilities: DeviceCapabilities,
    effectiveSummary: EffectiveOutputSummary,
    searchQuery: String,
    onResolutionSelected: (ResolutionTier) -> Unit,
    onCustomResolutionApplied: (Int, Int) -> Unit,
    onFpsSelected: (Int) -> Unit,
    onBitrateChange: (Float) -> Unit,
    onBitrateModeSelected: (BitrateMode) -> Unit,
    onCodecSelected: (VideoCodec) -> Unit,
    onContainerSelected: (VideoContainer) -> Unit,
    onOrientationSelected: (RecordingOrientation) -> Unit,
    onKeyframeChange: (Int) -> Unit
) {
    val extended = LocalCapturaColors.current
    val showRes = matchesSearch(searchQuery, "video", "resolution", "480", "720", "1080", "1440", "4k", "native", "custom")
    val showFps = matchesSearch(searchQuery, "video", "fps", "frame rate", "24", "30", "45", "60", "90", "120", "hz")
    val showBitrate = matchesSearch(searchQuery, "video", "bitrate", "mbps", "vbr", "cbr", "quality")
    val showCodec = matchesSearch(searchQuery, "video", "codec", "h.264", "h.265", "hevc", "avc")
    val showContainer = matchesSearch(searchQuery, "video", "container", "mp4", "mkv", "webm", "format")
    val showOrientation = matchesSearch(searchQuery, "video", "orientation", "original", "landscape", "portrait", "auto")
    val showKeyframe = matchesSearch(searchQuery, "video", "keyframe", "idr", "i-frame")

    if (!(showRes || showFps || showBitrate || showCodec || showContainer || showOrientation || showKeyframe)) {
        return
    }

    SettingsGroupCard(icon = icon, title = "VIDEO ENCODER") {
        EffectiveOutputCard(summary = effectiveSummary)

        if (showRes || showFps || showBitrate || showOrientation || showCodec) {
            VideoManualControls(
                settings = settings,
                capabilities = capabilities,
                summary = effectiveSummary,
                enabled = true,
                showResolution = showRes,
                showFps = showFps,
                showBitrate = showBitrate,
                showOrientation = showOrientation,
                showCodec = showCodec,
                onResolutionSelected = onResolutionSelected,
                onCustomResolutionApplied = onCustomResolutionApplied,
                onFpsSelected = onFpsSelected,
                onBitrateChange = onBitrateChange,
                onBitrateModeSelected = onBitrateModeSelected,
                onOrientationSelected = onOrientationSelected,
                onCodecSelected = onCodecSelected
            )
        }

        if (showContainer) {
            BrandDivider()
            Text(
                text = "Output Container",
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoContainer.entries.forEach { container ->
                    BrandChip(
                        label = container.label,
                        selected = settings.container == container,
                        onClick = { onContainerSelected(container) },
                        modifier = Modifier.testTag("video_container_${container.name.lowercase()}")
                    )
                }
            }
        }

        if (showKeyframe) {
            BrandDivider()
            BrandSlider(
                value = settings.keyframeIntervalSec.toFloat(),
                onValueChange = { onKeyframeChange(it.roundToInt()) },
                valueRange = 1f..6f,
                steps = 4,
                label = "Keyframe Interval",
                valueLabel = "${settings.keyframeIntervalSec}s"
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioSettingsSection(
    icon: ImageVector,
    settings: RecordingSettings,
    searchQuery: String,
    onSourceSelected: (AudioSourceMode) -> Unit,
    onInternalGainChange: (Float) -> Unit,
    onMicGainChange: (Float) -> Unit,
    onNoiseSuppressionChange: (Boolean) -> Unit,
    onSampleRateSelected: (Int) -> Unit,
    onSeparateTracksChange: (Boolean) -> Unit
) {
    val extended = LocalCapturaColors.current
    val showSource = matchesSearch(searchQuery, "audio", "source", "game", "mic", "muted")
    val showGain = matchesSearch(searchQuery, "audio", "gain", "volume", "mic", "internal")
    val showNs = matchesSearch(searchQuery, "audio", "noise", "suppression", "mic")
    val showRate = matchesSearch(searchQuery, "audio", "sample", "rate", "44.1", "48", "khz")
    val showTracks = matchesSearch(searchQuery, "audio", "track", "separate", "aac", "dual")

    if (!(showSource || showGain || showNs || showRate || showTracks)) return

    SettingsGroupCard(icon = icon, title = "AUDIO ENGINE") {
        if (showSource) {
            Text(
                text = "Default Audio Source",
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioSourceMode.entries.forEach { mode ->
                    BrandChip(
                        label = mode.label,
                        selected = settings.audioSourceMode == mode,
                        onClick = { onSourceSelected(mode) },
                        modifier = Modifier.testTag("audio_source_${mode.name.lowercase()}")
                    )
                }
            }
        }

        if (showGain) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BrandSlider(
                    value = settings.internalAudioGain,
                    onValueChange = onInternalGainChange,
                    valueRange = 0f..2f,
                    label = "Internal Game Gain",
                    valueLabel = "${(settings.internalAudioGain * 100).roundToInt()}%"
                )

                BrandSlider(
                    value = settings.micAudioGain,
                    onValueChange = onMicGainChange,
                    valueRange = 0f..2f,
                    label = "Microphone Gain",
                    valueLabel = "${(settings.micAudioGain * 100).roundToInt()}%"
                )
            }
        }

        if (showNs) {
            SettingSwitchRow(
                title = "Microphone Noise Suppression",
                subtitle = "Hardware Acoustic Echo / Noise Suppressor on voice input",
                checked = settings.noiseSuppression,
                onCheckedChange = onNoiseSuppressionChange,
                testTag = "audio_noise_suppression_switch"
            )
        }

        if (showRate) {
            Text(
                text = "Sample Rate",
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioSampleRate.entries.forEach { rate ->
                    BrandChip(
                        label = rate.label,
                        selected = settings.audioSampleRateHz == rate.hz,
                        onClick = { onSampleRateSelected(rate.hz) },
                        modifier = Modifier.testTag("audio_rate_${rate.hz}")
                    )
                }
            }
        }

        if (showTracks) {
            SettingSwitchRow(
                title = "Separate Dual Audio Tracks",
                subtitle = "Mux internal game audio & mic on independent AAC tracks for editing",
                checked = settings.separateAudioTracks,
                onCheckedChange = onSeparateTracksChange,
                testTag = "audio_separate_tracks_switch"
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordingControlsSection(
    icon: ImageVector,
    settings: RecordingSettings,
    overlayConfig: OverlayConfig,
    permissionState: PermissionState,
    searchQuery: String,
    onCountdownSelected: (Int) -> Unit,
    onBubbleEnabledChange: (Boolean) -> Unit,
    onNotificationStopChange: (Boolean) -> Unit,
    onStandbyNotificationChange: (Boolean) -> Unit,
    onFacecamEnabledChange: (Boolean) -> Unit,
    onFacecamCornerSelected: (WatermarkPosition) -> Unit,
    onShakeStopChange: (Boolean) -> Unit,
    onShakeSensitivityChange: (Float) -> Unit,
    onRequestQuickTile: () -> Unit,
    onAutoStopLowStorageChange: (Boolean) -> Unit,
    onLowStorageThresholdChange: (Int) -> Unit,
    onPauseOnCallChange: (Boolean) -> Unit
) {
    val extended = LocalCapturaColors.current
    val showCountdown = matchesSearch(searchQuery, "recording", "countdown", "timer", "delay")
    val showStopMethods = matchesSearch(
        searchQuery,
        "recording",
        "stop",
        "bubble",
        "notification",
        "standby",
        "shake",
        "tile",
        "quick settings",
        "sensitivity"
    )
    val showFacecam = matchesSearch(searchQuery, "recording", "facecam", "camera", "overlay")
    val showSafety = matchesSearch(
        searchQuery,
        "recording",
        "low storage",
        "auto-stop",
        "pause",
        "call",
        "incoming"
    )

    if (!(showCountdown || showStopMethods || showFacecam || showSafety)) return

    SettingsGroupCard(icon = icon, title = "RECORDING & STOP METHODS") {
        if (showCountdown) {
            Text(
                text = "Countdown Length",
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            val countdownChoices = listOf(0, 3, 5, 10)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                countdownChoices.forEach { sec ->
                    BrandChip(
                        label = if (sec == 0) "Off" else "${sec}s",
                        selected = settings.countdownSeconds == sec,
                        onClick = { onCountdownSelected(sec) },
                        modifier = Modifier.testTag("recording_countdown_${sec}s")
                    )
                }
            }
        }

        if (showStopMethods) {
            BrandDivider()
            if (!permissionState.isNoOverlayMode) {
                SettingSwitchRow(
                    title = "Floating Bubble Controls",
                    subtitle = "Stop, pause, or screenshot from the movable overlay bubble",
                    checked = overlayConfig.enabled,
                    onCheckedChange = onBubbleEnabledChange,
                    testTag = "stop_method_bubble_switch"
                )
            } else {
                Text(
                    text = "No-Overlay Mode Active — Start, Pause, and Stop anytime via Ongoing Notification, Quick Settings Tile, Shake-to-Stop, or inside Captura.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.textSecondary
                )
            }
            SettingSwitchRow(
                title = "Standby Notification Start Button",
                subtitle = "Keep a quick Start action pinned in the notification shade before recording",
                checked = settings.standbyNotificationEnabled || permissionState.isNoOverlayMode,
                onCheckedChange = onStandbyNotificationChange,
                testTag = "stop_method_standby_notif_switch"
            )
            SettingSwitchRow(
                title = "Notification Stop & Pause",
                subtitle = "Pin quick Pause / Resume / Stop actions inside the notification shade",
                checked = settings.notificationStopEnabled,
                onCheckedChange = onNotificationStopChange,
                testTag = "stop_method_notification_switch"
            )
            SettingSwitchRow(
                title = "Shake to Stop",
                subtitle = "Trigger haptic-confirmed recording stop by shaking the device",
                checked = overlayConfig.shakeToStopEnabled,
                onCheckedChange = onShakeStopChange,
                testTag = "stop_method_shake_switch"
            )
            AnimatedVisibility(visible = overlayConfig.shakeToStopEnabled) {
                BrandSlider(
                    value = overlayConfig.shakeSensitivityG,
                    onValueChange = onShakeSensitivityChange,
                    valueRange = 1.2f..3.2f,
                    label = "Shake Sensitivity",
                    valueLabel = String.format(Locale.US, "%.1f G", overlayConfig.shakeSensitivityG)
                )
            }
            SettingActionRow(
                title = "Quick Settings Tile",
                subtitle = "Add \"Captura Record\" tile to Android Quick Settings to start or stop anytime",
                testTag = "stop_method_tile_row",
                onClick = onRequestQuickTile
            )
        }

        if (showFacecam) {
            BrandDivider()
            SettingSwitchRow(
                title = "Facecam (Recording Composition)",
                subtitle = if (permissionState.isNoOverlayMode) {
                    "Composited directly into recorded clips only (no floating preview needed)"
                } else {
                    "Circular front-camera PiP composited into recorded clips"
                },
                checked = settings.facecamEnabled,
                onCheckedChange = onFacecamEnabledChange,
                testTag = "recording_facecam_switch"
            )
            AnimatedVisibility(visible = settings.facecamEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Facecam Corner",
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatermarkPosition.entries.forEach { corner ->
                            BrandChip(
                                label = corner.label,
                                selected = settings.facecamCorner == corner,
                                onClick = { onFacecamCornerSelected(corner) }
                            )
                        }
                    }
                }
            }
        }

        if (showSafety) {
            BrandDivider()
            SettingSwitchRow(
                title = "Auto-Stop on Low Storage",
                subtitle = "Safely finalize file before free device space drops below ${settings.lowStorageThresholdMb} MB",
                checked = settings.autoStopLowStorageEnabled,
                onCheckedChange = onAutoStopLowStorageChange,
                testTag = "recording_low_storage_switch"
            )
            AnimatedVisibility(visible = settings.autoStopLowStorageEnabled) {
                BrandSlider(
                    value = settings.lowStorageThresholdMb.toFloat(),
                    onValueChange = { onLowStorageThresholdChange(it.roundToInt()) },
                    valueRange = 100f..1000f,
                    label = "Minimum Free Buffer",
                    valueLabel = "${settings.lowStorageThresholdMb} MB"
                )
            }
            SettingSwitchRow(
                title = "Pause on Incoming Call",
                subtitle = "Automatically pause capture when a voice call starts and resume after",
                checked = settings.pauseOnIncomingCall,
                onCheckedChange = onPauseOnCallChange,
                testTag = "recording_pause_call_switch"
            )
        }
    }
}

@Composable
internal fun StorageSettingsSection(
    icon: ImageVector,
    storageSettings: StorageSettings,
    storageSummary: StorageSummary,
    filenamePreview: String,
    searchQuery: String,
    onEditSaveFolder: () -> Unit,
    onEditFilenameTemplate: () -> Unit,
    onAutoDeleteChange: (Boolean) -> Unit,
    onAutoDeleteDaysChange: (Int) -> Unit,
    onCleanUpNow: () -> Unit
) {
    val context = LocalContext.current
    val extended = LocalCapturaColors.current
    val showFolder = matchesSearch(searchQuery, "storage", "folder", "path", "movies", "captura")
    val showTemplate = matchesSearch(searchQuery, "storage", "filename", "template", "date", "time")
    val showUsage = matchesSearch(searchQuery, "storage", "usage", "space", "free", "gb", "mb")
    val showAutoDelete = matchesSearch(searchQuery, "storage", "auto-delete", "cleanup", "old", "days")

    if (!(showFolder || showTemplate || showUsage || showAutoDelete)) return

    SettingsGroupCard(icon = icon, title = "STORAGE & NAMING") {
        if (showUsage) {
            val usedText = Formatter.formatShortFileSize(context, storageSummary.capturaUsedBytes)
            val freeText = Formatter.formatShortFileSize(context, storageSummary.deviceFreeBytes)
            val total = storageSummary.deviceTotalBytes.coerceAtLeast(1L).toFloat()
            val usedFraction = ((total - storageSummary.deviceFreeBytes) / total).coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Captura Clips Used: $usedText",
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.textPrimary
                    )
                    Text(
                        text = "$freeText Free",
                        style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.gradientStart
                    )
                }
                BrandProgressBar(progress = usedFraction, height = 6.dp)
            }
        }

        if (showFolder) {
            SettingActionRow(
                title = "Save Folder",
                subtitle = if (storageSettings.saveFolder.equals("Captura", ignoreCase = true)) {
                    "Movies/Captura"
                } else {
                    "Movies/Captura/${storageSettings.saveFolder}"
                },
                testTag = "storage_folder_row",
                onClick = onEditSaveFolder
            )
        }

        if (showTemplate) {
            SettingActionRow(
                title = "Filename Template",
                subtitle = "Preview: $filenamePreview",
                testTag = "storage_filename_template_row",
                onClick = onEditFilenameTemplate
            )
        }

        if (showAutoDelete) {
            BrandDivider()
            SettingSwitchRow(
                title = "Auto-Delete Old Recordings",
                subtitle = "Flag clips older than ${storageSettings.autoDeleteDays} days for cleanup",
                checked = storageSettings.autoDeleteEnabled,
                onCheckedChange = onAutoDeleteChange,
                testTag = "storage_auto_delete_switch"
            )
            AnimatedVisibility(visible = storageSettings.autoDeleteEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BrandSlider(
                        value = storageSettings.autoDeleteDays.toFloat(),
                        onValueChange = { onAutoDeleteDaysChange(it.roundToInt()) },
                        valueRange = 7f..180f,
                        label = "Retention Window",
                        valueLabel = "${storageSettings.autoDeleteDays} days"
                    )
                    BrandOutlinedButton(
                        text = "Clean Up Older Than ${storageSettings.autoDeleteDays} Days",
                        icon = Icons.Outlined.CleaningServices,
                        onClick = onCleanUpNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storage_cleanup_now_button")
                    )
                }
            }
        }
    }
}
