package com.brand.gamerec.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.brand.gamerec.recorder.capabilities.DeviceCapabilities
import com.brand.gamerec.recorder.capabilities.EffectiveOutputSummary
import com.brand.gamerec.settings.BitrateMode
import com.brand.gamerec.settings.RecordingOrientation
import com.brand.gamerec.settings.RecordingSettings
import com.brand.gamerec.settings.ResolutionTier
import com.brand.gamerec.settings.VideoCodec
import com.brand.gamerec.ui.theme.GlassSurfaceCard
import com.brand.gamerec.ui.theme.JetBrainsMonoFamily
import com.brand.gamerec.ui.theme.LocalCapturaColors
import kotlin.math.roundToInt

/**
 * Displays the resolved capture dimensions, FPS, bitrate, codec, orientation, file size estimate,
 * and any display refresh rate or fallback notes.
 */
@Composable
fun EffectiveOutputCard(
    summary: EffectiveOutputSummary,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current

    GlassSurfaceCard(
        highlightBorder = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("effective_output_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            primary.copy(alpha = 0.14f),
                            extended.secondaryAccent.copy(alpha = 0.08f)
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "EFFECTIVE OUTPUT",
                        style = MaterialTheme.typography.labelSmall,
                        color = primary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = primary.copy(alpha = 0.16f),
                    modifier = Modifier.border(1.dp, primary.copy(alpha = 0.4f), CircleShape)
                ) {
                    Text(
                        text = summary.estimatedSizeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = summary.compactLabel,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("effective_output_text")
            )

            if (summary.codecFallbackActive) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = extended.warning,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "H.265 encoder unavailable on this device — automatically falling back to H.264.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.warning
                    )
                }
            }

            summary.displayRefreshNote?.let { note ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = extended.warning,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.warning,
                        modifier = Modifier.testTag("effective_output_refresh_note")
                    )
                }
            }
        }
    }
}

/**
 * Full manual recording configuration controls shared by both Home and Settings screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoManualControls(
    settings: RecordingSettings,
    capabilities: DeviceCapabilities,
    summary: EffectiveOutputSummary,
    enabled: Boolean,
    showResolution: Boolean = true,
    showFps: Boolean = true,
    showBitrate: Boolean = true,
    showOrientation: Boolean = true,
    showCodec: Boolean = true,
    onResolutionSelected: (ResolutionTier) -> Unit,
    onCustomResolutionApplied: (Int, Int) -> Unit,
    onFpsSelected: (Int) -> Unit,
    onBitrateChange: (Float) -> Unit,
    onBitrateModeSelected: (BitrateMode) -> Unit,
    onOrientationSelected: (RecordingOrientation) -> Unit,
    onCodecSelected: (VideoCodec) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (showResolution) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Resolution", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = settings.resolvedResolutionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = primary
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ResolutionTier.presetList.forEach { tier ->
                        val supported = tier == ResolutionTier.NATIVE ||
                            tier == ResolutionTier.CUSTOM ||
                            tier in capabilities.supportedResolutions
                        val isSelected = settings.resolution == tier
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) {
                                primary.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .alpha(if (supported) 1f else 0.45f)
                                .clip(MaterialTheme.shapes.small)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = MaterialTheme.shapes.small
                                )
                                .clickable(enabled = enabled && supported) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onResolutionSelected(tier)
                                }
                                .testTag("video_res_${tier.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = tier.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface
                                )
                                if (!supported) {
                                    Text(
                                        text = "Exceeds encoder",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = settings.resolution == ResolutionTier.CUSTOM) {
                    var widthDraft by remember(settings.customWidth) {
                        mutableStateOf(settings.customWidth.toString())
                    }
                    var heightDraft by remember(settings.customHeight) {
                        mutableStateOf(settings.customHeight.toString())
                    }
                    val parsedW = widthDraft.toIntOrNull() ?: settings.customWidth
                    val parsedH = heightDraft.toIntOrNull() ?: settings.customHeight
                    val validation = capabilities.validateCustomResolution(
                        codec = settings.codec,
                        rawWidth = parsedW,
                        rawHeight = parsedH
                    )

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Custom Dimensions (even-aligned against ${capabilities.resolveCodecWithFallback(settings.codec).label})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = widthDraft,
                                    onValueChange = { input ->
                                        widthDraft = input.filter { it.isDigit() }.take(4)
                                    },
                                    label = { Text("Width") },
                                    singleLine = true,
                                    enabled = enabled,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("custom_res_width_input")
                                )
                                Text("×", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = heightDraft,
                                    onValueChange = { input ->
                                        heightDraft = input.filter { it.isDigit() }.take(4)
                                    },
                                    label = { Text("Height") },
                                    singleLine = true,
                                    enabled = enabled,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("custom_res_height_input")
                                )
                                Button(
                                    onClick = {
                                        onCustomResolutionApplied(validation.roundedWidth, validation.roundedHeight)
                                        widthDraft = validation.roundedWidth.toString()
                                        heightDraft = validation.roundedHeight.toString()
                                    },
                                    enabled = enabled && validation.isSupported,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("custom_res_apply_button")
                                ) {
                                    Text("Apply")
                                }
                            }
                            if (validation.isSupported) {
                                Text(
                                    text = "Aligned output: ${validation.roundedWidth}×${validation.roundedHeight}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = primary
                                )
                            } else {
                                Text(
                                    text = validation.reason ?: "Unsupported custom dimensions",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("custom_res_error")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showFps) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Frame Rate (Display: ${capabilities.supportedDisplayRefreshRatesHz.joinToString("/")}Hz)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${settings.fps} FPS",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = primary
                    )
                }

                val fpsPresets = listOf(24, 30, 45, 60, 90, 120)
                val unsupportedReasons = mutableListOf<String>()

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    fpsPresets.forEach { fps ->
                        val info = capabilities.checkFpsSupport(settings.codec, fps)
                        if (!info.encoderSupported && info.encoderReason != null) {
                            unsupportedReasons += "$fps fps: ${info.encoderReason}"
                        }
                        val isSelected = settings.fps == fps
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onFpsSelected(fps)
                            },
                            enabled = enabled && info.encoderSupported,
                            label = {
                                Column {
                                    Text("$fps FPS", style = MaterialTheme.typography.labelLarge)
                                    if (!info.encoderSupported) {
                                        Text(
                                            text = "Encoder N/A",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    } else if (info.exceedsDisplayRefresh) {
                                        Text(
                                            text = ">${capabilities.maxDisplayRefreshHz}Hz display",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .alpha(if (info.encoderSupported) 1f else 0.45f)
                                .testTag("video_fps_$fps")
                        )
                    }
                }

                // Custom FPS slider (never capped at 60)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Custom FPS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${settings.fps} fps (15–120)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = primary
                        )
                    }
                    Slider(
                        value = settings.fps.toFloat().coerceIn(15f, 120f),
                        onValueChange = { value ->
                            val rounded = value.roundToInt().coerceIn(15, 120)
                            if (capabilities.checkFpsSupport(settings.codec, rounded).encoderSupported) {
                                onFpsSelected(rounded)
                            }
                        },
                        enabled = enabled,
                        valueRange = 15f..120f,
                        modifier = Modifier.testTag("video_custom_fps_slider")
                    )
                }

                val currentFpsInfo = capabilities.checkFpsSupport(settings.codec, settings.fps)
                currentFpsInfo.displayNote?.let { note ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = extended.warning,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.warning,
                            modifier = Modifier.testTag("fps_display_refresh_warning")
                        )
                    }
                }

                if (unsupportedReasons.isNotEmpty()) {
                    Text(
                        text = "Greyed out: ${unsupportedReasons.first()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (showBitrate) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                var mbpsText by remember(settings.bitrateMbps.roundToInt()) {
                    mutableStateOf(settings.bitrateMbps.roundToInt().toString())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Bitrate (1–100 Mbps)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Estimated size: ${summary.estimatedSizeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = primary,
                            modifier = Modifier.testTag("bitrate_file_size_estimate")
                        )
                    }
                    OutlinedTextField(
                        value = mbpsText,
                        onValueChange = { input ->
                            val clean = input.filter { it.isDigit() }.take(3)
                            mbpsText = clean
                            clean.toIntOrNull()?.let { value ->
                                onBitrateChange(value.coerceIn(1, 100).toFloat())
                            }
                        },
                        suffix = { Text("Mbps") },
                        singleLine = true,
                        enabled = enabled,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(120.dp)
                            .testTag("video_bitrate_numeric_input")
                    )
                }

                Slider(
                    value = settings.bitrateMbps.coerceIn(1f, 100f),
                    onValueChange = { onBitrateChange(it.roundToInt().coerceIn(1, 100).toFloat()) },
                    enabled = enabled,
                    valueRange = 1f..100f,
                    modifier = Modifier.testTag("video_bitrate_slider")
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BitrateMode.entries.forEachIndexed { idx, mode ->
                        val modeSupported = mode == BitrateMode.VBR || capabilities.supportsCbr
                        SegmentedButton(
                            selected = settings.bitrateMode == mode,
                            onClick = { if (modeSupported && enabled) onBitrateModeSelected(mode) },
                            enabled = enabled && modeSupported,
                            shape = SegmentedButtonDefaults.itemShape(idx, BitrateMode.entries.size),
                            modifier = Modifier.testTag("video_bitrate_mode_${mode.name.lowercase()}")
                        ) {
                            Text(if (modeSupported) mode.label else "${mode.label} (N/A)")
                        }
                    }
                }
            }
        }

        if (showOrientation) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Orientation", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    RecordingOrientation.entries.forEachIndexed { idx, orientation ->
                        SegmentedButton(
                            selected = settings.orientation == orientation,
                            onClick = { if (enabled) onOrientationSelected(orientation) },
                            enabled = enabled,
                            shape = SegmentedButtonDefaults.itemShape(idx, RecordingOrientation.entries.size),
                            modifier = Modifier.testTag("video_orientation_${orientation.name.lowercase()}")
                        ) {
                            Text(orientation.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
                Text(
                    text = when (settings.orientation) {
                        RecordingOrientation.ORIGINAL -> "Follows live device rotation automatically during capture."
                        RecordingOrientation.PORTRAIT -> "Locks output frame in Portrait aspect."
                        RecordingOrientation.LANDSCAPE -> "Locks output frame in Landscape aspect."
                        RecordingOrientation.AUTO -> "Selects orientation at capture start."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showCodec) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Video Codec", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    VideoCodec.entries.forEachIndexed { idx, codec ->
                        val supported = codec in capabilities.supportedCodecs
                        SegmentedButton(
                            selected = settings.codec == codec,
                            onClick = { if (enabled) onCodecSelected(codec) },
                            enabled = enabled && supported,
                            shape = SegmentedButtonDefaults.itemShape(idx, VideoCodec.entries.size),
                            modifier = Modifier.testTag("video_codec_${codec.name.lowercase()}")
                        ) {
                            Text(if (supported) codec.label else "${codec.label} (N/A → H.264)")
                        }
                    }
                }
            }
        }
    }
}
