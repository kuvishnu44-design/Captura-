package com.brand.gamerec.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.brand.gamerec.settings.FilenameTemplateParser
import com.brand.gamerec.settings.VideoContainer
import com.brand.gamerec.settings.WatermarkConfig
import com.brand.gamerec.settings.WatermarkMode
import com.brand.gamerec.settings.WatermarkPosition
import com.brand.gamerec.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

enum class AboutDocType(val title: String) {
    ABOUT("About Captura"),
    PRIVACY("Privacy Policy"),
    TERMS("Terms of Use"),
    DISCLAIMER("Disclaimer"),
    LICENSES("Open-Source Licenses")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilenameTemplateDialog(
    currentTemplate: String,
    activeGameName: String,
    resolutionLabel: String,
    fps: Int,
    container: VideoContainer,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(currentTemplate) { mutableStateOf(currentTemplate) }
    val preview = remember(draft, activeGameName, resolutionLabel, fps, container) {
        FilenameTemplateParser.preview(
            template = draft,
            gameName = activeGameName,
            resolutionLabel = resolutionLabel,
            fps = fps,
            extension = container.extension
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filename Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Template pattern") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("filename_template_input")
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "LIVE PREVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("filename_template_preview")
                        )
                    }
                }

                Text(
                    text = "Tap a token to append:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilenameTemplateParser.availableTokens.forEach { spec ->
                        FilterChip(
                            selected = draft.contains(spec.token, ignoreCase = true),
                            onClick = {
                                draft = if (draft.isBlank()) {
                                    spec.token
                                } else {
                                    "${draft}_${spec.token}"
                                }
                            },
                            label = {
                                Text(
                                    text = spec.token,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(draft.ifBlank { FilenameTemplateParser.DEFAULT_TEMPLATE })
                    onDismiss()
                },
                modifier = Modifier.testTag("filename_template_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaveFolderDialog(
    currentFolder: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(currentFolder) { mutableStateOf(currentFolder) }
    val presets = listOf("Captura", "Highlights", "Esports", "Ranked")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Subfolder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Recordings are stored in Movies/Captura (or a nested subfolder) via MediaStore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = draft.equals(preset, ignoreCase = true),
                            onClick = { draft = preset },
                            label = { Text(preset) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(draft)
                onDismiss()
            }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatermarkStudioDialog(
    config: WatermarkConfig,
    onModeChange: (WatermarkMode) -> Unit,
    onTextChange: (String) -> Unit,
    onImagePicked: (Uri?) -> Unit,
    onPositionChange: (WatermarkPosition) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onTextSizeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var localText by remember(config.text) { mutableStateOf(config.text) }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImagePicked(uri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Optional Watermark") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Watermarks are completely optional and disabled by default.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    WatermarkMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = config.mode == mode,
                            onClick = { onModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = WatermarkMode.entries.size
                            ),
                            modifier = Modifier.testTag("watermark_mode_${mode.name.lowercase()}")
                        ) {
                            Text(mode.label, maxLines = 1)
                        }
                    }
                }

                // Live mini stage preview
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = Color(0xFF0A0F1A),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                ) {
                    val alignment = when (config.position) {
                        WatermarkPosition.TOP_LEFT -> Alignment.TopStart
                        WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
                        WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
                        WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                    }
                    Box(modifier = Modifier.padding(12.dp)) {
                        when (config.mode) {
                            WatermarkMode.NONE -> {
                                Text(
                                    text = "No watermark overlay",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF9AA5BE),
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                            WatermarkMode.TEXT -> {
                                Text(
                                    text = localText.ifBlank { "@YourHandle" },
                                    fontSize = config.textSizeSp.sp,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(alignment)
                                        .alpha(config.opacity)
                                )
                            }
                            WatermarkMode.IMAGE -> {
                                if (config.imageUri != null) {
                                    AsyncImage(
                                        model = Uri.parse(config.imageUri),
                                        contentDescription = "Watermark preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .align(alignment)
                                            .alpha(config.opacity)
                                    )
                                } else {
                                    Text(
                                        text = "Pick an optional badge/logo image below",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9AA5BE),
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }
                            }
                        }
                    }
                }

                if (config.mode == WatermarkMode.TEXT) {
                    OutlinedTextField(
                        value = localText,
                        onValueChange = {
                            localText = it.take(40)
                            onTextChange(localText)
                        },
                        label = { Text("Watermark text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Text Size (${config.textSizeSp.roundToInt()} sp)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = config.textSizeSp,
                        onValueChange = onTextSizeChange,
                        valueRange = 10f..28f
                    )
                }

                if (config.mode == WatermarkMode.IMAGE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Image, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Choose Image")
                        }
                        if (config.imageUri != null) {
                            TextButton(onClick = { onImagePicked(null) }) {
                                Text("Clear")
                            }
                        }
                    }
                }

                if (config.mode != WatermarkMode.NONE) {
                    Text(
                        text = "Corner Position",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatermarkPosition.entries.forEach { pos ->
                            FilterChip(
                                selected = config.position == pos,
                                onClick = { onPositionChange(pos) },
                                label = { Text(pos.label) }
                            )
                        }
                    }

                    Text(
                        text = "Opacity (${(config.opacity * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = config.opacity,
                        onValueChange = onOpacityChange,
                        valueRange = 0.15f..1.0f
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
fun CustomAccentHexDialog(
    initialPrimaryHex: Long,
    initialSecondaryHex: Long,
    onDismiss: () -> Unit,
    onApply: (Long, Long) -> Unit
) {
    val primaryStr = remember(initialPrimaryHex) {
        String.format("%06X", initialPrimaryHex and 0x00FFFFFFL)
    }
    val secondaryStr = remember(initialSecondaryHex) {
        String.format("%06X", initialSecondaryHex and 0x00FFFFFFL)
    }
    var primaryDraft by remember(primaryStr) { mutableStateOf(primaryStr) }
    var secondaryDraft by remember(secondaryStr) { mutableStateOf(secondaryStr) }

    val parsedPrimary = remember(primaryDraft) {
        val clean = primaryDraft.trim().removePrefix("#")
        if (clean.length == 6) clean.toLongOrNull(16)?.let { 0xFF000000L or it } else null
    }
    val parsedSecondary = remember(secondaryDraft) {
        val clean = secondaryDraft.trim().removePrefix("#")
        if (clean.length == 6) clean.toLongOrNull(16)?.let { 0xFF000000L or it } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Dual Gradient") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val pColor = parsedPrimary?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                val sColor = parsedSecondary?.let { Color(it) } ?: MaterialTheme.colorScheme.secondary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(pColor, sColor)))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(parsedPrimary?.let { Color(it) } ?: MaterialTheme.colorScheme.outline)
                            .border(1.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                    )
                    OutlinedTextField(
                        value = primaryDraft,
                        onValueChange = { input ->
                            primaryDraft = input.filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }.take(6).uppercase()
                        },
                        prefix = { Text("#") },
                        label = { Text("Primary (RRGGBB)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_primary_hex_input")
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(parsedSecondary?.let { Color(it) } ?: MaterialTheme.colorScheme.outline)
                            .border(1.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                    )
                    OutlinedTextField(
                        value = secondaryDraft,
                        onValueChange = { input ->
                            secondaryDraft = input.filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }.take(6).uppercase()
                        },
                        prefix = { Text("#") },
                        label = { Text("Secondary (RRGGBB)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_secondary_hex_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedPrimary != null && parsedSecondary != null) {
                        onApply(parsedPrimary, parsedSecondary)
                        onDismiss()
                    }
                },
                enabled = parsedPrimary != null && parsedSecondary != null,
                modifier = Modifier.testTag("custom_dual_hex_apply")
            ) {
                Text("Apply Gradient")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun BackupRestoreDialog(
    exportedJson: String,
    onSaveToFile: () -> Unit,
    onOpenFromFile: () -> Unit,
    onShareJson: () -> Unit,
    onRestoreJson: (String, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var importMode by remember { mutableStateOf(false) }
    var importDraft by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings JSON Backup") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !importMode,
                        onClick = {
                            importMode = false
                            statusMessage = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Export") }
                    SegmentedButton(
                        selected = importMode,
                        onClick = {
                            importMode = true
                            statusMessage = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Restore") }
                }

                if (!importMode) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 180.dp)
                    ) {
                        Text(
                            text = exportedJson,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(exportedJson))
                                statusMessage = "JSON copied to clipboard."
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = onShareJson,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                    Button(
                        onClick = onSaveToFile,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save .json File")
                    }
                } else {
                    OutlinedTextField(
                        value = importDraft,
                        onValueChange = { importDraft = it },
                        label = { Text("Paste Captura JSON backup") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_input")
                    )
                    OutlinedButton(
                        onClick = { onOpenFromFile() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Load .json From Storage")
                    }
                    Button(
                        onClick = {
                            onRestoreJson(importDraft) { ok, msg ->
                                statusMessage = msg
                                if (ok) onDismiss()
                            }
                        },
                        enabled = importDraft.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_apply_button")
                    ) {
                        Text("Restore All Settings")
                    }
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ResetAllSettingsDialog(
    onConfirmReset: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset All Settings?") },
        text = {
            Text(
                "This restores Video, Audio, Recording, Storage, Appearance, Watermark, and Floating HUD preferences back to factory defaults. Your saved clips in Movies/Captura will not be touched."
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmReset()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_reset_all_button")
            ) {
                Text("Reset All")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AboutDocumentDialog(
    docType: AboutDocType,
    onDismiss: () -> Unit
) {
    val body = when (docType) {
        AboutDocType.ABOUT -> """
            Captura Studio — Precision Mobile Screen & Gameplay Recorder
            Paid Edition • All Features Unlocked • Zero Ads • Zero Tracking

            Captura is engineered natively in Kotlin and Jetpack Compose for gamers, creators, and mobile QA workflows.

            • Hardware-Accelerated Encoding: Direct Surface-to-MediaCodec H.264 / H.265 capture up to 4K, 1–100 Mbps (CBR/VBR), and up to 120 FPS (subject to device display refresh & encoder capabilities).
            • Dual-Track Audio Engine: Independent 44.1 / 48 kHz AAC capture for internal playback audio and microphone commentary with noise suppression and live gain sliders.
            • Adaptive No-Overlay Architecture: Works seamlessly with an optional Floating HUD or in No-Overlay Mode using notification actions, Quick Settings tile, Shake-to-Stop, and in-app controls.
            • Local-First Media Library: Built-in Media3 playback, frame-accurate trimmer, compression, and scoped MediaStore export under Movies/Captura.

            Support: support@captura.studio
        """.trimIndent()

        AboutDocType.PRIVACY -> """
            Captura Studio Privacy Policy
            Effective Date: December 2026

            1. Summary — Zero Data Collection
            Captura is a standalone paid application operated on an offline-first, 100% on-device model. We do not collect, transmit, sell, rent, or share personal information, usage telemetry, crash logs, advertising identifiers, or media recordings.

            2. Audio, Video & Camera Data
            • Screen Capture (MediaProjection): Activated strictly after explicit per-session Android system consent. Frames are encoded locally and never leave your device unless you choose to share a clip.
            • Microphone & Internal Audio (RECORD_AUDIO): Processed strictly in memory and written only to your local recording file.
            • Optional Facecam (CAMERA): Used only when you enable Facecam; frames are composited locally onto your video and never uploaded or analyzed externally.

            3. Storage & Backups
            Captura uses Android Scoped Storage (MediaStore) under Movies/Captura and Pictures/Captura without requesting broad storage permissions. Preferences stay inside private DataStore storage; JSON backups are exported only when you initiate a save or share action.

            4. Third-Party SDKs
            Captura contains NO advertising SDKs, NO cross-app tracking SDKs, NO user-identifying analytics, and NO cloud accounts. Optional Google Play distribution checks rely solely on standard Google Play services.

            5. Children's Privacy & Contact
            Because Captura collects no personal data, it does not knowingly collect data from users of any age. Questions: support@captura.studio.
        """.trimIndent()

        AboutDocType.TERMS -> """
            Captura Studio Terms of Use

            1. Paid Application License
            Your one-time purchase through Google Play grants a personal, non-exclusive license to use all features of Captura Studio with no subscriptions, locked tiers, or third-party advertisements.

            2. User Consent & Lawful Use
            Screen, audio, and camera capture is strictly user-initiated. You are solely responsible for complying with applicable privacy, wiretapping, copyright, and intellectual property laws, as well as securing consent from participants when recording calls, voice chat, or third-party broadcasts.

            3. Prohibited Uses
            You agree not to use Captura to bypass Digital Rights Management (DRM), capture restricted or confidential content without authorization, or redistribute captured material in violation of third-party rights.

            4. Local Files & Warranty
            All media files are stored locally under your control. Always maintain independent backups of critical footage before deleting clips or clearing app storage. To the maximum extent permitted by law, the software is provided "as is" without implied warranties.
        """.trimIndent()

        AboutDocType.DISCLAIMER -> """
            Captura Studio Technical & Legal Disclaimer

            • DRM & Protected Content: Android's MediaProjection framework enforces system-level FLAG_SECURE and hardware DRM protections. Protected streaming apps, banking screens, and secure windows appear black in recordings by OS design; Captura never attempts to bypass DRM.
            • Internal Audio Restrictions: Third-party apps and games may opt out of AudioPlaybackCapture via Android's manifest flags or play protected audio. When blocked by an app or OS policy, internal game audio will record as silence.
            • Display Refresh vs. Encoder FPS: While hardware encoders may support 90 or 120 FPS profiles, real screen capture frame delivery cannot exceed your device's active display refresh rate (e.g., 60 Hz panels deliver up to 60 distinct frames per second).
            • Thermal & Device Limits: Sustained high-resolution/high-bitrate capture depends on device thermal headroom, SoC encoder hardware, and available storage speed.
            • Third-Party Trademarks: Game names or launcher titles referenced on your device remain the property of their respective owners.
        """.trimIndent()

        AboutDocType.LICENSES -> """
            Open-Source Attributions

            • AndroidX Jetpack (Compose, Navigation, DataStore, Room, WorkManager, Paging, CameraX, ProfileInstaller) — Apache License 2.0
            • AndroidX Media3 (ExoPlayer, Transformer, Effect) — Apache License 2.0
            • Dagger Hilt — Apache License 2.0
            • Kotlin Coroutines & kotlinx.serialization — Apache License 2.0
            • Coil Compose & Coil Video — Apache License 2.0
            • Orbitron, Chakra Petch, Space Grotesk, Rajdhani, Plus Jakarta Sans & JetBrains Mono Fonts — SIL Open Font License 1.1
        """.trimIndent()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(docType.title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}
