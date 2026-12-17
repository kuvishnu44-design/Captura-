package com.brand.screenrec.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.brand.screenrec.recorder.capabilities.DeviceCapabilities
import com.brand.screenrec.recorder.capabilities.EffectiveOutputSummary
import com.brand.screenrec.settings.BitrateMode
import com.brand.screenrec.settings.RecordingOrientation
import com.brand.screenrec.settings.RecordingSettings
import com.brand.screenrec.settings.ResolutionTier
import com.brand.screenrec.settings.VideoCodec
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandDivider
import com.brand.screenrec.ui.theme.BrandSlider
import com.brand.screenrec.ui.theme.BrandTextField
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric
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
    val extended = LocalCapturaColors.current

    BrandCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("effective_output_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Speed,
                        contentDescription = null,
                        tint = extended.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "EFFECTIVE OUTPUT",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.textSecondary
                    )
                }
                Text(
                    text = summary.estimatedSizeLabel,
                    style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.gradientStart
                )
            }

            Text(
                text = summary.compactLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = extended.textPrimary,
                modifier = Modifier.testTag("effective_output_text")
            )

            if (summary.codecFallbackActive) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = extended.warning,
                        modifier = Modifier.size(18.dp)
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
                        imageVector = Icons.Outlined.Warning,
                        contentDescription = null,
                        tint = extended.warning,
                        modifier = Modifier.size(18.dp)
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
    onAutoBitrateClicked: () -> Unit = {},
    onBitrateModeSelected: (BitrateMode) -> Unit,
    onOrientationSelected: (RecordingOrientation) -> Unit,
    onCodecSelected: (VideoCodec) -> Unit,
    modifier: Modifier = Modifier
) {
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
                    Text("Resolution", style = MaterialTheme.typography.titleSmall, color = extended.textPrimary)
                    Text(
                        text = settings.resolvedResolutionLabel,
                        style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.gradientStart
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResolutionTier.presetList.forEach { tier ->
                        val supported = tier == ResolutionTier.NATIVE ||
                            tier == ResolutionTier.CUSTOM ||
                            tier in capabilities.supportedResolutions
                        val isSelected = settings.resolution == tier
                        BrandChip(
                            label = if (supported) tier.label else "${tier.label} (N/A)",
                            selected = isSelected,
                            enabled = enabled && supported,
                            onClick = { onResolutionSelected(tier) },
                            modifier = Modifier
                                .alpha(if (supported) 1f else 0.45f)
                                .testTag("video_res_${tier.name.lowercase()}")
                        )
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

                    BrandCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = extended.surface,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Custom Dimensions (even-aligned against ${capabilities.resolveCodecWithFallback(settings.codec).label})",
                                style = MaterialTheme.typography.labelMedium,
                                color = extended.textSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BrandTextField(
                                    value = widthDraft,
                                    onValueChange = { input ->
                                        widthDraft = input.filter { it.isDigit() }.take(4)
                                    },
                                    label = "Width",
                                    enabled = enabled,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("custom_res_width_input")
                                )
                                Text("×", style = MaterialTheme.typography.titleMedium, color = extended.textPrimary)
                                BrandTextField(
                                    value = heightDraft,
                                    onValueChange = { input ->
                                        heightDraft = input.filter { it.isDigit() }.take(4)
                                    },
                                    label = "Height",
                                    enabled = enabled,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("custom_res_height_input")
                                )
                                BrandButton(
                                    text = "Apply",
                                    onClick = {
                                        onCustomResolutionApplied(validation.roundedWidth, validation.roundedHeight)
                                        widthDraft = validation.roundedWidth.toString()
                                        heightDraft = validation.roundedHeight.toString()
                                    },
                                    enabled = enabled && validation.isSupported,
                                    modifier = Modifier.testTag("custom_res_apply_button")
                                )
                            }
                            if (validation.isSupported) {
                                Text(
                                    text = "Aligned output: ${validation.roundedWidth}×${validation.roundedHeight}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.gradientStart
                                )
                            } else {
                                Text(
                                    text = validation.reason ?: "Unsupported custom dimensions",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.recordRed,
                                    modifier = Modifier.testTag("custom_res_error")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showFps) {
            BrandDivider()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Frame Rate (${capabilities.supportedDisplayRefreshRatesHz.joinToString("/")}Hz)",
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.textPrimary
                    )
                    Text(
                        text = "${settings.fps} FPS",
                        style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.gradientStart
                    )
                }

                val fpsPresets = listOf(24, 30, 45, 60, 90, 120)
                val unsupportedReasons = mutableListOf<String>()

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fpsPresets.forEach { fps ->
                        val info = capabilities.checkFpsSupport(settings.codec, fps)
                        if (!info.encoderSupported && info.encoderReason != null) {
                            unsupportedReasons += "$fps fps: ${info.encoderReason}"
                        }
                        BrandChip(
                            label = "$fps FPS",
                            selected = settings.fps == fps,
                            enabled = enabled && info.encoderSupported,
                            onClick = { onFpsSelected(fps) },
                            modifier = Modifier
                                .alpha(if (info.encoderSupported) 1f else 0.45f)
                                .testTag("video_fps_$fps")
                        )
                    }
                }

                BrandSlider(
                    value = settings.fps.toFloat().coerceIn(15f, 120f),
                    onValueChange = { value ->
                        val rounded = value.roundToInt().coerceIn(15, 120)
                        if (capabilities.checkFpsSupport(settings.codec, rounded).encoderSupported) {
                            onFpsSelected(rounded)
                        }
                    },
                    enabled = enabled,
                    valueRange = 15f..120f,
                    label = "Custom FPS",
                    valueLabel = "${settings.fps} fps (15–120)",
                    modifier = Modifier.testTag("video_custom_fps_slider")
                )

                val currentFpsInfo = capabilities.checkFpsSupport(settings.codec, settings.fps)
                currentFpsInfo.displayNote?.let { note ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = extended.warning,
                            modifier = Modifier.size(18.dp)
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
                        text = "Disabled: ${unsupportedReasons.first()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.textSecondary
                    )
                }
            }
        }

        if (showBitrate) {
            BrandDivider()
            val effectiveMbps = if (settings.isManualBitrateOverride) {
                settings.bitrateMbps
            } else {
                summary.bitrateMbps
            }.coerceIn(1f, 100f)
            val recommendedMbps = RecordingSettings.recommendedBitrateMbps(
                resolution = settings.resolution,
                fps = settings.fps,
                customWidth = settings.customWidth,
                customHeight = settings.customHeight,
                nativeWidth = capabilities.nativeDisplayWidthPx,
                nativeHeight = capabilities.nativeDisplayHeightPx
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                var mbpsText by remember(effectiveMbps.roundToInt()) {
                    mutableStateOf(effectiveMbps.roundToInt().toString())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (settings.isManualBitrateOverride) {
                                "Bitrate (Manual Override)"
                            } else {
                                "Bitrate (Auto Default)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        Text(
                            text = "Estimated size: ${summary.estimatedSizeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.textSecondary,
                            modifier = Modifier.testTag("bitrate_file_size_estimate")
                        )
                    }
                    BrandTextField(
                        value = mbpsText,
                        onValueChange = { input ->
                            val clean = input.filter { it.isDigit() }.take(3)
                            mbpsText = clean
                            clean.toIntOrNull()?.let { value ->
                                onBitrateChange(value.coerceIn(1, 100).toFloat())
                            }
                        },
                        label = "Mbps",
                        enabled = enabled,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(104.dp)
                            .testTag("video_bitrate_numeric_input")
                    )
                }

                BrandSlider(
                    value = effectiveMbps,
                    onValueChange = { onBitrateChange(it.roundToInt().coerceIn(1, 100).toFloat()) },
                    enabled = enabled,
                    valueRange = 1f..100f,
                    modifier = Modifier.testTag("video_bitrate_slider")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrandChip(
                        label = "Auto (${recommendedMbps.roundToInt()} Mbps)",
                        selected = !settings.isManualBitrateOverride,
                        enabled = enabled,
                        onClick = onAutoBitrateClicked,
                        modifier = Modifier.testTag("video_bitrate_auto_chip")
                    )
                    BitrateMode.entries.forEach { mode ->
                        val modeSupported = mode == BitrateMode.VBR || capabilities.supportsCbr
                        BrandChip(
                            label = if (modeSupported) mode.label else "${mode.label} (N/A)",
                            selected = settings.bitrateMode == mode,
                            enabled = enabled && modeSupported,
                            onClick = { onBitrateModeSelected(mode) },
                            modifier = Modifier.testTag("video_bitrate_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (showOrientation) {
            BrandDivider()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Orientation", style = MaterialTheme.typography.titleSmall, color = extended.textPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecordingOrientation.entries.forEach { orientation ->
                        BrandChip(
                            label = orientation.label,
                            selected = settings.orientation == orientation,
                            enabled = enabled,
                            onClick = { onOrientationSelected(orientation) },
                            modifier = Modifier.testTag("video_orientation_${orientation.name.lowercase()}")
                        )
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
                    color = extended.textSecondary
                )
            }
        }

        if (showCodec) {
            BrandDivider()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Video Codec", style = MaterialTheme.typography.titleSmall, color = extended.textPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoCodec.entries.forEach { codec ->
                        val supported = codec in capabilities.supportedCodecs
                        BrandChip(
                            label = if (supported) codec.label else "${codec.label} (N/A → H.264)",
                            selected = settings.codec == codec,
                            enabled = enabled && supported,
                            onClick = { onCodecSelected(codec) },
                            modifier = Modifier.testTag("video_codec_${codec.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}
