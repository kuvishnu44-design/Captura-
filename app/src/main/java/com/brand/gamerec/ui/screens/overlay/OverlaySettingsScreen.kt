package com.brand.gamerec.ui.screens.overlay

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.gamerec.R
import com.brand.gamerec.overlay.model.OverlayAction
import com.brand.gamerec.overlay.model.OverlayExpandDirection
import com.brand.gamerec.overlay.model.OverlayHandedness
import com.brand.gamerec.overlay.model.OverlayIconStyle
import com.brand.gamerec.overlay.model.OverlayTimerStyle
import com.brand.gamerec.overlay.ui.OverlayBubbleHud
import com.brand.gamerec.recorder.controller.RecorderState
import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.ui.theme.JetBrainsMonoFamily
import com.brand.gamerec.ui.theme.LocalCapturaColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun OverlaySettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OverlaySettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val config = uiState.config
    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var previewExpanded by remember { mutableStateOf(true) }
    var previewRecording by remember { mutableStateOf(true) }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onResumeRefreshPermission()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResumeRefreshPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("overlay_settings_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.testTag("overlay_settings_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back"
                )
            }
            Text(
                text = stringResource(R.string.overlay_settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = viewModel::resetToDefaults,
                modifier = Modifier.testTag("overlay_reset_defaults_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = stringResource(R.string.overlay_reset_defaults))
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            // Live Preview Panel
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = Color(0xFF070B14),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 248.dp)
                    .border(1.dp, primary.copy(alpha = 0.45f), MaterialTheme.shapes.extraLarge)
                    .testTag("overlay_live_preview_panel")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    primary.copy(alpha = 0.14f),
                                    Color(0xFF070B14)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LIVE HUD PREVIEW",
                            style = MaterialTheme.typography.labelMedium,
                            color = primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = previewRecording,
                                onClick = { previewRecording = !previewRecording },
                                label = {
                                    Text(
                                        text = if (previewRecording) "Recording" else "Standby",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                            FilterChip(
                                selected = previewExpanded,
                                onClick = { previewExpanded = !previewExpanded },
                                label = {
                                    Text(
                                        text = if (previewExpanded) "Expanded" else "Collapsed",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }

                    val previewState = if (previewRecording) {
                        RecorderState.Recording(elapsedMs = 84_000L, activeGameName = "Preview")
                    } else {
                        RecorderState.Idle
                    }
                    val anchorRight = config.handedness == OverlayHandedness.RIGHT

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 56.dp, bottom = 10.dp),
                        contentAlignment = if (anchorRight) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        OverlayBubbleHud(
                            config = config,
                            recorderState = previewState,
                            expanded = previewExpanded,
                            isIdleDocked = false,
                            isAnchoredRight = anchorRight,
                            themeAccentColor = primary,
                            onToggleExpanded = { previewExpanded = !previewExpanded },
                            onActionClick = { previewExpanded = !previewExpanded }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Master Floating HUD Toggle / No-Overlay Mode Info
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (config.enabled && uiState.hasOverlayPermission) {
                            primary.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        MaterialTheme.shapes.large
                    )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (!uiState.overlayFeatureSupported) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "No-Overlay Mode Active",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "This device restricts 'Display over other apps'. Floating HUD is automatically disabled; use the notification Start/Pause/Stop controls, Quick Settings tile, Shake-to-Stop, and recording-only Facecam.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Floating HUD Overlay",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (config.enabled && uiState.hasOverlayPermission) {
                                        "Active over games • Drag to edge or close zone"
                                    } else if (!uiState.hasOverlayPermission) {
                                        "Optional — off (No-Overlay Mode active with notification & tile controls)"
                                    } else {
                                        "Off — turn on for quick floating capture controls"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = config.enabled && uiState.hasOverlayPermission,
                                onCheckedChange = { checked ->
                                    if (checked && !uiState.hasOverlayPermission) {
                                        viewModel.markAwaitingOverlayPermission()
                                        overlayPermissionLauncher.launch(viewModel.createOverlayPermissionIntent())
                                    } else {
                                        viewModel.onToggleOverlayEnabled(checked)
                                    }
                                },
                                modifier = Modifier.testTag("overlay_master_toggle")
                            )
                        }

                        if (!uiState.hasOverlayPermission) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    viewModel.markAwaitingOverlayPermission()
                                    overlayPermissionLauncher.launch(viewModel.createOverlayPermissionIntent())
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("overlay_grant_permission_button")
                            ) {
                                Text("Enable Optional Floating Overlay")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Bubble Appearance Section
            SectionLabel("Bubble Appearance")
            Spacer(modifier = Modifier.height(8.dp))
            SettingsCard {
                SliderSettingRow(
                    title = "Bubble Size",
                    valueLabel = "${config.bubbleSizeDp.roundToInt()} dp",
                    value = config.bubbleSizeDp,
                    valueRange = 48f..80f,
                    onValueChange = viewModel::setBubbleSize,
                    testTag = "overlay_size_slider"
                )

                Spacer(modifier = Modifier.height(12.dp))

                SliderSettingRow(
                    title = "Bubble Opacity",
                    valueLabel = "${(config.opacity * 100).roundToInt()}%",
                    value = config.opacity,
                    valueRange = 0.35f..1.0f,
                    onValueChange = viewModel::setOpacity,
                    testTag = "overlay_opacity_slider"
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Bubble Accent Color",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))

                val swatches = listOf<Pair<String, Long?>>(
                    "Theme" to null,
                    "Cyber" to AccentPreset.NEON_CYBER.colorHex,
                    "Toxic" to AccentPreset.TOXIC_GREEN.colorHex,
                    "Crimson" to AccentPreset.CRIMSON_ESPORTS.colorHex,
                    "Sunset" to AccentPreset.SUNSET_GRADIENT.colorHex,
                    "Ice" to AccentPreset.ICE_BLUE.colorHex,
                    "Purple" to AccentPreset.PURPLE_HAZE.colorHex,
                    "Gold" to AccentPreset.GOLD_ELITE.colorHex
                )
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    swatches.forEach { (label, hex) ->
                        val selected = config.customAccentHex == hex
                        val swatchColor = hex?.let { Color(it) } ?: primary
                        val checkTint = if (swatchColor.luminance() > 0.52f) Color(0xFF060911) else Color.White

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable { viewModel.setCustomAccentHex(hex) }
                                .testTag("overlay_accent_${label.lowercase()}")
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = label,
                                    tint = checkTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else if (hex == null) {
                                Text(
                                    text = "T",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = checkTint,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Icon Style",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    OverlayIconStyle.entries.forEachIndexed { index, style ->
                        SegmentedButton(
                            selected = config.iconStyle == style,
                            onClick = { viewModel.setIconStyle(style) },
                            shape = SegmentedButtonDefaults.itemShape(index, OverlayIconStyle.entries.size),
                            modifier = Modifier.testTag("overlay_icon_${style.name.lowercase()}")
                        ) {
                            Text(style.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Timer, Expand Direction & Handedness
            SectionLabel("Layout & Controls")
            Spacer(modifier = Modifier.height(8.dp))
            SettingsCard {
                Text(
                    text = "Live Timer Style",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    OverlayTimerStyle.entries.forEachIndexed { index, style ->
                        SegmentedButton(
                            selected = config.timerStyle == style,
                            onClick = { viewModel.setTimerStyle(style) },
                            shape = SegmentedButtonDefaults.itemShape(index, OverlayTimerStyle.entries.size),
                            modifier = Modifier.testTag("overlay_timer_${style.name.lowercase()}")
                        ) {
                            Text(style.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Menu Expand Direction",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    OverlayExpandDirection.entries.forEachIndexed { index, dir ->
                        SegmentedButton(
                            selected = config.expandDirection == dir,
                            onClick = { viewModel.setExpandDirection(dir) },
                            shape = SegmentedButtonDefaults.itemShape(index, OverlayExpandDirection.entries.size),
                            modifier = Modifier.testTag("overlay_expand_${dir.name.lowercase()}")
                        ) {
                            Text(dir.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Handedness",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    OverlayHandedness.entries.forEachIndexed { index, hand ->
                        SegmentedButton(
                            selected = config.handedness == hand,
                            onClick = { viewModel.setHandedness(hand) },
                            shape = SegmentedButtonDefaults.itemShape(index, OverlayHandedness.entries.size),
                            modifier = Modifier.testTag("overlay_hand_${hand.name.lowercase()}")
                        ) {
                            Text(hand.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Button Layout Editor (reorder + toggle)
            SectionLabel("Button Layout Editor")
            Spacer(modifier = Modifier.height(8.dp))
            SettingsCard {
                config.buttonOrder.forEachIndexed { index, action ->
                    val enabled = action in config.enabledButtons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = actionIcon(action),
                            contentDescription = null,
                            tint = if (enabled) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.moveActionUp(action) },
                            enabled = index > 0,
                            modifier = Modifier.testTag("overlay_btn_up_${action.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = "Move ${action.label} up",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.moveActionDown(action) },
                            enabled = index < config.buttonOrder.lastIndex,
                            modifier = Modifier.testTag("overlay_btn_down_${action.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = "Move ${action.label} down",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { viewModel.toggleActionEnabled(action) },
                            modifier = Modifier.testTag("overlay_btn_toggle_${action.name.lowercase()}")
                        )
                    }
                    if (index < config.buttonOrder.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Auto-hide & Recording Exclusion Behavior
            SectionLabel("Auto-Hide & Recording Behavior")
            Spacer(modifier = Modifier.height(8.dp))
            SettingsCard {
                SwitchSettingRow(
                    title = "Idle Auto-Hide & Edge Dock",
                    subtitle = "Dims and half-docks bubble to the screen edge when untouched",
                    checked = config.idleAutoHideEnabled,
                    onCheckedChange = viewModel::setIdleAutoHideEnabled,
                    testTag = "overlay_idle_autohide_switch"
                )

                if (config.idleAutoHideEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SliderSettingRow(
                        title = "Auto-Hide Delay",
                        valueLabel = "${config.idleAutoHideSeconds}s",
                        value = config.idleAutoHideSeconds.toFloat(),
                        valueRange = 3f..15f,
                        steps = 11,
                        onValueChange = { viewModel.setIdleAutoHideSeconds(it.roundToInt()) },
                        testTag = "overlay_autohide_seconds_slider"
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                SwitchSettingRow(
                    title = "Hide Bubble During Recording",
                    subtitle = "Automatically hides floating bubble when capture starts; pause or stop from the notification shade",
                    checked = config.hideDuringRecording,
                    onCheckedChange = viewModel::setHideDuringRecording,
                    testTag = "overlay_hide_during_rec_switch"
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                SwitchSettingRow(
                    title = "Exclude Overlay (FLAG_SECURE)",
                    subtitle = "Marks overlay surface secure so external capture tools hide it. On Android 12–16, some devices still capture same-app overlays; use 'Hide Bubble During Recording' for guaranteed clean clips.",
                    checked = config.excludeFromRecording,
                    onCheckedChange = viewModel::setExcludeFromRecording,
                    testTag = "overlay_flag_secure_switch"
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Stop Methods & Shake-to-Stop
            SectionLabel("Stop Methods")
            Spacer(modifier = Modifier.height(8.dp))
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Vibration,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shake-to-Stop Recording",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Shake phone briskly while recording to stop & save immediately",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.shakeToStopEnabled,
                        onCheckedChange = viewModel::setShakeToStopEnabled,
                        modifier = Modifier.testTag("overlay_shake_stop_switch")
                    )
                }

                if (config.shakeToStopEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))
                    SliderSettingRow(
                        title = "Shake Threshold",
                        valueLabel = String.format(Locale.US, "%.1fG", config.shakeSensitivityG),
                        value = config.shakeSensitivityG,
                        valueRange = 1.2f..3.0f,
                        onValueChange = viewModel::setShakeSensitivityG,
                        testTag = "overlay_shake_sensitivity_slider"
                    )
                    Text(
                        text = "Lower G triggers easier • Higher G prevents accidental stops in action games",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.warning
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                Text(
                    text = "Always Available: Floating Bubble Stop, Notification Stop Action, and the 'Captura Record' Quick Settings Tile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedButton(
                onClick = viewModel::resetToDefaults,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("overlay_reset_bottom_button")
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset Floating HUD to Defaults")
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun SliderSettingRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String,
    steps: Int = 0
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun actionIcon(action: OverlayAction): ImageVector = when (action) {
    OverlayAction.RECORD_STOP -> Icons.Filled.FiberManualRecord
    OverlayAction.PAUSE_RESUME -> Icons.Filled.Pause
    OverlayAction.SCREENSHOT -> Icons.Filled.CameraAlt
    OverlayAction.SETTINGS -> Icons.Filled.Settings
    OverlayAction.HIDE -> Icons.Filled.VisibilityOff
}
