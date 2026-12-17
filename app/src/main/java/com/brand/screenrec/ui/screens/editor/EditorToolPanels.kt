package com.brand.screenrec.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RotateRight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.brand.screenrec.recorder.editor.CropAspectPreset
import com.brand.screenrec.recorder.editor.EditorTool
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.BrandSlider
import com.brand.screenrec.ui.theme.BrandSwitch
import com.brand.screenrec.ui.theme.BrandTextField
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorToolInspectorContent(
    state: EditorUiState.Ready,
    viewModel: EditorViewModel,
    onLaunchMergePicker: () -> Unit,
    onLaunchMusicPicker: () -> Unit
) {
    val project = state.project
    val extended = LocalCapturaColors.current
    val segIndex = state.activeSegmentIndex.coerceIn(0, project.segments.lastIndex)
    val activeSegment = project.segments[segIndex]

    when (state.selectedTool) {
        EditorTool.TRIM -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolHeader("Trim Clip #${segIndex + 1}", "${formatEditorTime(activeSegment.activeDurationMs)} active")
                BrandSlider(
                    value = activeSegment.trimStartMs.toFloat(),
                    onValueChange = { viewModel.updateSegmentTrim(segIndex, it.toLong(), activeSegment.trimEndMs) },
                    valueRange = 0f..(activeSegment.sourceDurationMs - 300L).coerceAtLeast(1L).toFloat(),
                    label = "Start",
                    valueLabel = formatEditorTime(activeSegment.trimStartMs)
                )
                BrandSlider(
                    value = activeSegment.trimEndMs.toFloat(),
                    onValueChange = { viewModel.updateSegmentTrim(segIndex, activeSegment.trimStartMs, it.toLong()) },
                    valueRange = (activeSegment.trimStartMs + 300L).toFloat()..activeSegment.sourceDurationMs.coerceAtLeast(300L).toFloat(),
                    label = "End",
                    valueLabel = formatEditorTime(activeSegment.trimEndMs)
                )
            }
        }

        EditorTool.SPLIT -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Split at Playhead", formatEditorTime(state.playheadMs))
                Text(
                    text = "Scrub the timeline to the exact cut point, then split into independent segments.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.textSecondary
                )
                BrandButton(
                    text = "Split Segment Here",
                    icon = Icons.Outlined.CallSplit,
                    onClick = viewModel::splitAtPlayhead,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_split_action")
                )
            }
        }

        EditorTool.MERGE -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Merge & Reorder Clips", "${project.segments.size} segments")
                BrandButton(
                    text = "Add Video Clips to Timeline",
                    icon = Icons.Outlined.LibraryAdd,
                    onClick = onLaunchMergePicker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_merge_pick_button")
                )
                project.segments.forEachIndexed { idx, seg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}. ${seg.label} (${formatEditorTime(seg.activeDurationMs)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (idx == segIndex) extended.gradientStart else extended.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.moveSegment(idx, idx - 1) },
                            enabled = idx > 0
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Move earlier",
                                tint = extended.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.moveSegment(idx, idx + 1) },
                            enabled = idx < project.segments.lastIndex
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowForward,
                                contentDescription = "Move later",
                                tint = extended.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.removeSegment(idx) },
                            enabled = project.segments.size > 1
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "Remove clip",
                                tint = extended.recordRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        EditorTool.CROP -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Crop & Aspect Ratio", project.crop.preset.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CropAspectPreset.entries.forEach { preset ->
                        BrandChip(
                            label = preset.label,
                            selected = project.crop.preset == preset,
                            onClick = { viewModel.setCropAspect(preset) }
                        )
                    }
                }
                if (project.crop.preset == CropAspectPreset.FREE) {
                    Text("Left / Right inset", style = MaterialTheme.typography.labelSmall, color = extended.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BrandSlider(
                            value = project.crop.leftFraction,
                            onValueChange = { viewModel.updateFreeCrop(it, project.crop.topFraction, project.crop.rightFraction, project.crop.bottomFraction) },
                            valueRange = 0f..0.45f,
                            modifier = Modifier.weight(1f)
                        )
                        BrandSlider(
                            value = project.crop.rightFraction,
                            onValueChange = { viewModel.updateFreeCrop(project.crop.leftFraction, project.crop.topFraction, it, project.crop.bottomFraction) },
                            valueRange = 0.55f..1f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Top / Bottom inset", style = MaterialTheme.typography.labelSmall, color = extended.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BrandSlider(
                            value = project.crop.topFraction,
                            onValueChange = { viewModel.updateFreeCrop(project.crop.leftFraction, it, project.crop.rightFraction, project.crop.bottomFraction) },
                            valueRange = 0f..0.45f,
                            modifier = Modifier.weight(1f)
                        )
                        BrandSlider(
                            value = project.crop.bottomFraction,
                            onValueChange = { viewModel.updateFreeCrop(project.crop.leftFraction, project.crop.topFraction, project.crop.rightFraction, it) },
                            valueRange = 0.55f..1f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        EditorTool.ROTATE_FLIP -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Rotate & Flip", "${project.rotationDegrees}°")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrandOutlinedButton(
                        text = "Rotate 90°",
                        icon = Icons.Outlined.RotateRight,
                        onClick = viewModel::rotate90,
                        modifier = Modifier.weight(1f)
                    )
                    BrandChip(
                        label = "Flip H",
                        selected = project.flipHorizontal,
                        onClick = viewModel::toggleFlipHorizontal,
                        leadingIcon = Icons.Outlined.Flip
                    )
                    BrandChip(
                        label = "Flip V",
                        selected = project.flipVertical,
                        onClick = viewModel::toggleFlipVertical,
                        leadingIcon = Icons.Outlined.Flip
                    )
                }
            }
        }

        EditorTool.SPEED -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Playback Speed", String.format(Locale.US, "%.2fx", project.speed))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f).forEach { spd ->
                        BrandChip(
                            label = "${spd}x",
                            selected = kotlin.math.abs(project.speed - spd) < 0.03f,
                            onClick = { viewModel.setSpeed(spd) }
                        )
                    }
                }
                BrandSlider(
                    value = project.speed,
                    onValueChange = viewModel::setSpeed,
                    valueRange = 0.25f..4.0f
                )
            }
        }

        EditorTool.VOLUME -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolHeader("Track Mix Volumes", if (project.muted) "Muted" else "Active")
                BrandSlider(
                    value = project.internalVolume,
                    onValueChange = viewModel::setInternalVolume,
                    valueRange = 0f..2f,
                    label = "Internal Device Audio",
                    valueLabel = "${(project.internalVolume * 100).roundToInt()}%"
                )
                BrandSlider(
                    value = project.micVolume,
                    onValueChange = viewModel::setMicVolume,
                    valueRange = 0f..2f,
                    label = "Mic Commentary Track",
                    valueLabel = "${(project.micVolume * 100).roundToInt()}%"
                )
                if (project.musicUri != null) {
                    BrandSlider(
                        value = project.musicVolume,
                        onValueChange = viewModel::setMusicVolume,
                        valueRange = 0f..2f,
                        label = "Music Track",
                        valueLabel = "${(project.musicVolume * 100).roundToInt()}%"
                    )
                }
            }
        }

        EditorTool.MUTE -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (project.muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = null,
                    tint = extended.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mute Original Clip Audio", style = MaterialTheme.typography.titleSmall, color = extended.textPrimary)
                    Text(
                        text = "Strips recorded device & microphone audio on export (music track still plays if added).",
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.textSecondary
                    )
                }
                BrandSwitch(
                    checked = project.muted,
                    onCheckedChange = { viewModel.toggleMute() },
                    modifier = Modifier.testTag("editor_mute_switch")
                )
            }
        }

        EditorTool.TEXT -> {
            var draftText by remember { mutableStateOf("") }
            var selectedColor by remember { mutableStateOf(0xFFFFFFFFL) }
            val palette = listOf(0xFFFFFFFFL, 0xFF00E5FFL, 0xFF7C4DFFL, 0xFFFFB300L, 0xFFFF2D55L, 0xFF00E676L)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Text Overlays", "${project.textOverlays.size} on stage")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrandTextField(
                        value = draftText,
                        onValueChange = { draftText = it.take(48) },
                        label = "Overlay caption",
                        modifier = Modifier.weight(1f)
                    )
                    BrandButton(
                        text = "Add",
                        icon = Icons.Outlined.Add,
                        enabled = draftText.isNotBlank(),
                        onClick = {
                            viewModel.addTextOverlay(draftText, selectedColor)
                            draftText = ""
                        }
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    palette.forEach { hex ->
                        BrandChip(
                            label = if (hex == 0xFFFFFFFFL) "White" else "#${String.format("%06X", hex and 0xFFFFFF)}",
                            selected = selectedColor == hex,
                            onClick = { selectedColor = hex }
                        )
                    }
                }
                project.textOverlays.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "\"${item.text}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(item.colorHex),
                            modifier = Modifier.weight(1f)
                        )
                        BrandSlider(
                            value = item.scale,
                            onValueChange = { viewModel.updateTextOverlayScale(item.id, it) },
                            valueRange = 0.5f..2.2f,
                            modifier = Modifier.width(120.dp)
                        )
                        IconButton(onClick = { viewModel.removeTextOverlay(item.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete text", tint = extended.recordRed, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }

        EditorTool.STICKER -> {
            val emojis = listOf("🔥", "🏆", "⚡", "🎯", "💥", "✨", "🎬", "🚀", "👑", "💯")
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Stickers & Emoji", "Drag directly on video")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    emojis.forEach { emoji ->
                        BrandChip(
                            label = emoji,
                            selected = false,
                            onClick = { viewModel.addSticker(emoji) }
                        )
                    }
                }
                project.stickers.forEach { sticker ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sticker.emoji, modifier = Modifier.padding(end = 8.dp))
                        BrandSlider(
                            value = sticker.scale,
                            onValueChange = { viewModel.updateStickerScale(sticker.id, it) },
                            valueRange = 0.5f..2.5f,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.removeSticker(sticker.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Remove sticker", tint = extended.recordRed, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }

        EditorTool.FILTERS -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolHeader("Color Filters", if (project.filter.isNeutral) "Original" else "Custom")
                    BrandOutlinedButton(
                        text = "Reset",
                        icon = Icons.Outlined.RestartAlt,
                        onClick = viewModel::resetFilter
                    )
                }
                BrandSlider(
                    value = project.filter.brightness,
                    onValueChange = { viewModel.updateFilter(brightness = it) },
                    valueRange = -0.5f..0.5f,
                    label = "Brightness",
                    valueLabel = "${(project.filter.brightness * 100).roundToInt()}%"
                )
                BrandSlider(
                    value = project.filter.contrast,
                    onValueChange = { viewModel.updateFilter(contrast = it) },
                    valueRange = -0.5f..0.5f,
                    label = "Contrast",
                    valueLabel = "${(project.filter.contrast * 100).roundToInt()}%"
                )
                BrandSlider(
                    value = project.filter.saturation,
                    onValueChange = { viewModel.updateFilter(saturation = it) },
                    valueRange = -1.0f..1.0f,
                    label = "Saturation",
                    valueLabel = "${(project.filter.saturation * 100).roundToInt()}%"
                )
            }
        }

        EditorTool.FADE -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolHeader("Fade In & Fade Out", "${project.fadeInMs}ms / ${project.fadeOutMs}ms")
                BrandSlider(
                    value = project.fadeInMs.toFloat(),
                    onValueChange = { viewModel.setFadeInMs(it.roundToInt()) },
                    valueRange = 0f..3000f,
                    label = "Fade In",
                    valueLabel = String.format(Locale.US, "%.1fs", project.fadeInMs / 1000f)
                )
                BrandSlider(
                    value = project.fadeOutMs.toFloat(),
                    onValueChange = { viewModel.setFadeOutMs(it.roundToInt()) },
                    valueRange = 0f..3000f,
                    label = "Fade Out",
                    valueLabel = String.format(Locale.US, "%.1fs", project.fadeOutMs / 1000f)
                )
            }
        }

        EditorTool.MUSIC -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Background Music", project.musicLabel ?: "None")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrandButton(
                        text = if (project.musicUri == null) "Choose Audio Track" else "Change Music",
                        icon = Icons.Outlined.MusicNote,
                        onClick = onLaunchMusicPicker,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_music_pick_button")
                    )
                    if (project.musicUri != null) {
                        BrandOutlinedButton(
                            text = "Remove",
                            borderColor = extended.recordRed,
                            textColor = extended.recordRed,
                            onClick = viewModel::clearMusicTrack
                        )
                    }
                }
                if (project.musicUri != null) {
                    BrandSlider(
                        value = project.musicVolume,
                        onValueChange = viewModel::setMusicVolume,
                        valueRange = 0f..2f,
                        label = "Music Volume",
                        valueLabel = "${(project.musicVolume * 100).roundToInt()}%"
                    )
                }
            }
        }

        EditorTool.EXTRACT_AUDIO -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Extract Audio", "M4A / AAC 192 kbps")
                Text(
                    text = "Exports the timeline audio tracks (with current volume & fade effects) directly to Music/Captura.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.textSecondary
                )
                BrandButton(
                    text = if (state.isBusy) "Extracting Audio…" else "Extract Audio to Music/Captura",
                    icon = Icons.Outlined.Audiotrack,
                    enabled = !state.isBusy,
                    onClick = viewModel::extractAudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_extract_audio_button")
                )
            }
        }

        EditorTool.SCREENSHOT -> {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolHeader("Screenshot Frame", formatEditorTime(state.playheadMs))
                Text(
                    text = "Captures the exact frame at the current playhead with your crop, rotation, and color filters applied.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.textSecondary
                )
                BrandButton(
                    text = if (state.isBusy) "Capturing Frame…" else "Save Frame PNG to Pictures/Captura",
                    icon = Icons.Outlined.CameraAlt,
                    enabled = !state.isBusy,
                    onClick = viewModel::captureScreenshotFrame,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_screenshot_frame_button")
                )
            }
        }
    }
}

@Composable
private fun ToolHeader(title: String, badge: String) {
    val extended = LocalCapturaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = extended.textPrimary
        )
        Text(
            text = badge,
            style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = extended.gradientStart
        )
    }
}
