package com.brand.gamerec.ui.screens.overlay

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.brand.gamerec.ui.theme.BrandCard
import com.brand.gamerec.ui.theme.BrandChip
import com.brand.gamerec.ui.theme.BrandDivider
import com.brand.gamerec.ui.theme.BrandOutlinedButton
import com.brand.gamerec.ui.theme.BrandSectionHeader
import com.brand.gamerec.ui.theme.BrandSlider
import com.brand.gamerec.ui.theme.BrandSwitch
import com.brand.gamerec.ui.theme.BrandTopBar
import com.brand.gamerec.ui.theme.LocalCapturaColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlaySettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OverlaySettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val config = uiState.config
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
            .background(extended.background)
            .testTag("overlay_settings_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandTopBar(
            title = stringResource(R.string.overlay_settings_title),
            subtitle = "FLOATING CAPTURE CONTROLS",
            onNavigateBack = onNavigateBack,
            actions = {
                IconButton(
                    onClick = viewModel::resetToDefaults,
                    modifier = Modifier.testTag("overlay_reset_defaults_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = stringResource(R.string.overlay_reset_defaults),
                        tint = extended.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Preview Panel (flat dark surface, 1dp border, no glow)
            BrandCard(
                backgroundColor = extended.surface,
                borderColor = extended.cardBorder,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 248.dp)
                    .testTag("overlay_live_preview_panel")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIVE HUD PREVIEW",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrandChip(
                            label = if (previewRecording) "Recording" else "Standby",
                            selected = previewRecording,
                            onClick = { previewRecording = !previewRecording }
                        )
                        BrandChip(
                            label = if (previewExpanded) "Expanded" else "Collapsed",
                            selected = previewExpanded,
                            onClick = { previewExpanded = !previewExpanded }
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
                        .padding(top = 32.dp, bottom = 12.dp),
                    contentAlignment = if (anchorRight) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    OverlayBubbleHud(
                        config = config,
                        recorderState = previewState,
                        expanded = previewExpanded,
                        isIdleDocked = false,
                        isAnchoredRight = anchorRight,
                        themeAccentColor = extended.gradientStart,
                        onToggleExpanded = { previewExpanded = !previewExpanded },
                        onActionClick = { previewExpanded = !previewExpanded }
                    )
                }
            }

            // Master Floating HUD Toggle / No-Overlay Mode Info
            BrandCard(
                borderColor = if (config.enabled && uiState.hasOverlayPermission) {
                    extended.gradientStart.copy(alpha = 0.6f)
                } else {
                    extended.cardBorder
                },
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!uiState.overlayFeatureSupported) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Layers,
                            contentDescription = null,
                            tint = extended.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "No-Overlay Mode Active",
                                style = MaterialTheme.typography.titleMedium,
                                color = extended.textPrimary
                            )
                            Text(
                                text = "This device restricts 'Display over other apps'. Floating HUD is automatically disabled; use the notification Start/Pause/Stop controls, Quick Settings tile, Shake-to-Stop, and recording-only Facecam.",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.textSecondary
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Layers,
                            contentDescription = null,
                            tint = extended.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating HUD Overlay",
                                style = MaterialTheme.typography.titleMedium,
                                color = extended.textPrimary
                            )
                            Text(
                                text = if (config.enabled && uiState.hasOverlayPermission) {
                                    "Active over apps • Drag to edge or close zone"
                                } else if (!uiState.hasOverlayPermission) {
                                    "Optional — off (No-Overlay Mode active with notification & tile controls)"
                                } else {
                                    "Off — turn on for quick floating capture controls"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        BrandSwitch(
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
                        Spacer(modifier = Modifier.height(12.dp))
                        BrandOutlinedButton(
                            text = "Enable Optional Floating Overlay",
                            onClick = {
                                viewModel.markAwaitingOverlayPermission()
                                overlayPermissionLauncher.launch(viewModel.createOverlayPermissionIntent())
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("overlay_grant_permission_button")
                        )
                    }
                }
            }

            // Bubble Appearance Section
            BrandSectionHeader(title = "Bubble Appearance")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    BrandSlider(
                        value = config.bubbleSizeDp,
                        onValueChange = viewModel::setBubbleSize,
                        valueRange = 48f..80f,
                        label = "Bubble Size",
                        valueLabel = "${config.bubbleSizeDp.roundToInt()} dp",
                        modifier = Modifier.testTag("overlay_size_slider")
                    )

                    BrandSlider(
                        value = config.opacity,
                        onValueChange = viewModel::setOpacity,
                        valueRange = 0.35f..1.0f,
                        label = "Bubble Opacity",
                        valueLabel = "${(config.opacity * 100).roundToInt()}%",
                        modifier = Modifier.testTag("overlay_opacity_slider")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Bubble Accent Color",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )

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
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            swatches.forEach { (label, hex) ->
                                val selected = config.customAccentHex == hex
                                val swatchColor = hex?.let { Color(it) } ?: extended.gradientStart
                                val checkTint = if (swatchColor.luminance() > 0.52f) Color(0xFF05060C) else Color.White

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) extended.textPrimary else extended.cardBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { viewModel.setCustomAccentHex(hex) }
                                        .testTag("overlay_accent_${label.lowercase()}")
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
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
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Icon Style",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OverlayIconStyle.entries.forEach { style ->
                                BrandChip(
                                    label = style.label,
                                    selected = config.iconStyle == style,
                                    onClick = { viewModel.setIconStyle(style) },
                                    modifier = Modifier.testTag("overlay_icon_${style.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Timer, Expand Direction & Handedness
            BrandSectionHeader(title = "Layout & Controls")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Live Timer Style",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OverlayTimerStyle.entries.forEach { style ->
                                BrandChip(
                                    label = style.label,
                                    selected = config.timerStyle == style,
                                    onClick = { viewModel.setTimerStyle(style) },
                                    modifier = Modifier.testTag("overlay_timer_${style.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Menu Expand Direction",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OverlayExpandDirection.entries.forEach { dir ->
                                BrandChip(
                                    label = dir.label,
                                    selected = config.expandDirection == dir,
                                    onClick = { viewModel.setExpandDirection(dir) },
                                    modifier = Modifier.testTag("overlay_expand_${dir.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Handedness",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OverlayHandedness.entries.forEach { hand ->
                                BrandChip(
                                    label = hand.label,
                                    selected = config.handedness == hand,
                                    onClick = { viewModel.setHandedness(hand) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("overlay_hand_${hand.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Button Layout Editor (reorder + toggle)
            BrandSectionHeader(title = "Button Layout Editor")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                config.buttonOrder.forEachIndexed { index, action ->
                    val enabled = action in config.enabledButtons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = actionIcon(action),
                            contentDescription = null,
                            tint = if (enabled) extended.gradientStart else extended.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = extended.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.moveActionUp(action) },
                            enabled = index > 0,
                            modifier = Modifier.testTag("overlay_btn_up_${action.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowUpward,
                                contentDescription = "Move ${action.label} up",
                                tint = if (index > 0) extended.textSecondary else extended.textDisabled,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.moveActionDown(action) },
                            enabled = index < config.buttonOrder.lastIndex,
                            modifier = Modifier.testTag("overlay_btn_down_${action.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDownward,
                                contentDescription = "Move ${action.label} down",
                                tint = if (index < config.buttonOrder.lastIndex) extended.textSecondary else extended.textDisabled,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        BrandSwitch(
                            checked = enabled,
                            onCheckedChange = { viewModel.toggleActionEnabled(action) },
                            modifier = Modifier.testTag("overlay_btn_toggle_${action.name.lowercase()}")
                        )
                    }
                    if (index < config.buttonOrder.lastIndex) {
                        BrandDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }

            // Auto-hide & Recording Exclusion Behavior
            BrandSectionHeader(title = "Auto-Hide & Recording Behavior")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SwitchSettingRow(
                        title = "Idle Auto-Hide & Edge Dock",
                        subtitle = "Dims and half-docks bubble to the screen edge when untouched",
                        checked = config.idleAutoHideEnabled,
                        onCheckedChange = viewModel::setIdleAutoHideEnabled,
                        testTag = "overlay_idle_autohide_switch"
                    )

                    if (config.idleAutoHideEnabled) {
                        BrandSlider(
                            value = config.idleAutoHideSeconds.toFloat(),
                            onValueChange = { viewModel.setIdleAutoHideSeconds(it.roundToInt()) },
                            valueRange = 3f..15f,
                            steps = 11,
                            label = "Auto-Hide Delay",
                            valueLabel = "${config.idleAutoHideSeconds}s",
                            modifier = Modifier.testTag("overlay_autohide_seconds_slider")
                        )
                    }

                    BrandDivider()

                    SwitchSettingRow(
                        title = "Hide Bubble During Recording",
                        subtitle = "Automatically hides floating bubble when capture starts; pause or stop from the notification shade",
                        checked = config.hideDuringRecording,
                        onCheckedChange = viewModel::setHideDuringRecording,
                        testTag = "overlay_hide_during_rec_switch"
                    )

                    BrandDivider()

                    SwitchSettingRow(
                        title = "Exclude Overlay (FLAG_SECURE)",
                        subtitle = "Marks overlay surface secure so external capture tools hide it. On Android 12–16, some devices still capture same-app overlays; use 'Hide Bubble During Recording' for guaranteed clean clips.",
                        checked = config.excludeFromRecording,
                        onCheckedChange = viewModel::setExcludeFromRecording,
                        testTag = "overlay_flag_secure_switch"
                    )
                }
            }

            // Stop Methods & Shake-to-Stop
            BrandSectionHeader(title = "Stop Methods")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Vibration,
                            contentDescription = null,
                            tint = extended.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shake-to-Stop Recording",
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.textPrimary
                            )
                            Text(
                                text = "Shake phone briskly while recording to stop & save immediately",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        BrandSwitch(
                            checked = config.shakeToStopEnabled,
                            onCheckedChange = viewModel::setShakeToStopEnabled,
                            modifier = Modifier.testTag("overlay_shake_stop_switch")
                        )
                    }

                    if (config.shakeToStopEnabled) {
                        BrandSlider(
                            value = config.shakeSensitivityG,
                            onValueChange = viewModel::setShakeSensitivityG,
                            valueRange = 1.2f..3.0f,
                            label = "Shake Threshold",
                            valueLabel = String.format(Locale.US, "%.1fG", config.shakeSensitivityG),
                            modifier = Modifier.testTag("overlay_shake_sensitivity_slider")
                        )
                        Text(
                            text = "Lower G triggers easier • Higher G prevents accidental stops in action",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.warning
                        )
                    }

                    BrandDivider()

                    Text(
                        text = "Always Available: Floating Bubble Stop, Notification Stop Action, and the 'Captura Record' Quick Settings Tile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.textSecondary
                    )
                }
            }

            BrandOutlinedButton(
                text = "Reset Floating HUD to Defaults",
                icon = Icons.Outlined.RestartAlt,
                onClick = viewModel::resetToDefaults,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overlay_reset_bottom_button")
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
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
    val extended = LocalCapturaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = extended.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        BrandSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun actionIcon(action: OverlayAction): ImageVector = when (action) {
    OverlayAction.RECORD_STOP -> Icons.Outlined.FiberManualRecord
    OverlayAction.PAUSE_RESUME -> Icons.Outlined.Pause
    OverlayAction.SCREENSHOT -> Icons.Outlined.CameraAlt
    OverlayAction.SETTINGS -> Icons.Outlined.Settings
    OverlayAction.HIDE -> Icons.Outlined.VisibilityOff
}
