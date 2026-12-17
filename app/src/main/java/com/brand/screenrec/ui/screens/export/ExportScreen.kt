package com.brand.screenrec.ui.screens.export

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.screenrec.recorder.editor.EditorExportOutput
import com.brand.screenrec.recorder.editor.ExportConfig
import com.brand.screenrec.recorder.editor.ExportPreset
import com.brand.screenrec.recorder.editor.ExportResolution
import com.brand.screenrec.settings.VideoCodec
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandDivider
import com.brand.screenrec.ui.theme.BrandLoadingView
import com.brand.screenrec.ui.theme.BrandLogoMark
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.BrandProgressBar
import com.brand.screenrec.ui.theme.BrandSectionHeader
import com.brand.screenrec.ui.theme.BrandSlider
import com.brand.screenrec.ui.theme.BrandTextField
import com.brand.screenrec.ui.theme.BrandTopBar
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ExportScreen(
    onNavigateBack: () -> Unit,
    onOpenClipInPlayer: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExportViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val extended = LocalCapturaColors.current

    BackHandler {
        val ready = uiState as? ExportUiState.Ready
        if (ready?.phase is ExportPhase.Exporting) {
            viewModel.cancelExport()
        } else {
            onNavigateBack()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ExportUiEvent.LaunchShareChooser -> {
                    runCatching { context.startActivity(event.intent) }
                }
                is ExportUiEvent.OpenPlayer -> onOpenClipInPlayer(event.entityId)
                is ExportUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is ExportUiEvent.DeletedAndBack -> onNavigateBack()
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = extended.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("export_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandTopBar(
                title = "Export Video",
                subtitle = "MEDIA3 TRANSCODER",
                onNavigateBack = {
                    val ready = uiState as? ExportUiState.Ready
                    if (ready?.phase is ExportPhase.Exporting) {
                        viewModel.cancelExport()
                    } else {
                        onNavigateBack()
                    }
                }
            )

            when (val state = uiState) {
                is ExportUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        BrandLoadingView(message = "Preparing Export Pipeline…")
                    }
                }

                is ExportUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BrandCard(
                            borderColor = extended.recordRed,
                            contentPadding = PaddingValues(24.dp)
                        ) {
                            Text(state.message, color = extended.recordRed)
                            Spacer(modifier = Modifier.height(16.dp))
                            BrandButton(text = "Go Back", onClick = onNavigateBack)
                        }
                    }
                }

                is ExportUiState.Ready -> {
                    AnimatedContent(
                        targetState = state.phase,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                        modifier = Modifier
                            .widthIn(max = 620.dp)
                            .fillMaxSize(),
                        label = "export_phase"
                    ) { phase ->
                        when (phase) {
                            is ExportPhase.Configuring -> {
                                ExportConfigureContent(
                                    state = state,
                                    viewModel = viewModel
                                )
                            }

                            is ExportPhase.Exporting -> {
                                ExportProgressContent(
                                    progressPct = phase.progressPct,
                                    config = state.config,
                                    onCancel = viewModel::cancelExport
                                )
                            }

                            is ExportPhase.Completed -> {
                                ExportResultContent(
                                    output = phase.output,
                                    onShare = { viewModel.shareOutput(phase.output) },
                                    onOpen = { viewModel.openOutput(phase.output) },
                                    onDelete = { viewModel.deleteOutput(phase.output) },
                                    onBackToEditor = onNavigateBack
                                )
                            }

                            is ExportPhase.Failed -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BrandCard(
                                        borderColor = extended.recordRed,
                                        contentPadding = PaddingValues(24.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Warning,
                                            contentDescription = null,
                                            tint = extended.recordRed,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "Export Failed",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = extended.recordRed
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = phase.errorMessage,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = extended.textSecondary
                                        )
                                        Spacer(modifier = Modifier.height(20.dp))
                                        BrandButton(
                                            text = "Adjust Export Settings",
                                            onClick = viewModel::retryConfigure,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExportConfigureContent(
    state: ExportUiState.Ready,
    viewModel: ExportViewModel
) {
    val context = LocalContext.current
    val extended = LocalCapturaColors.current
    val config = state.config
    val (outW, outH) = config.resolveOutputDimensions(state.recording.width, state.recording.height)
    val estBytes = config.estimatedFileSizeBytes(state.project.effectiveDurationMs)
    val estSizeText = Formatter.formatShortFileSize(context, estBytes)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        BrandCard(
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("export_estimate_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BrandSectionHeader(title = "Estimated File Size")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = estSizeText,
                        style = MaterialTheme.typography.headlineMedium.asTabularNumeric().copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = extended.textPrimary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${config.formatLabel} • ${config.codec.label}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = extended.gradientStart
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${outW}×${outH} • ${config.fps} FPS • ${String.format(Locale.US, "%.1f", config.bitrateMbps)} Mbps",
                        style = MaterialTheme.typography.labelSmall.asTabularNumeric(),
                        color = extended.textSecondary
                    )
                }
            }
        }

        BrandSectionHeader(title = "Export Presets")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ExportPreset.entries, key = { it.name }) { preset ->
                val selected = config.preset == preset
                BrandChip(
                    label = "${preset.label} • ${preset.subtitle}",
                    selected = selected,
                    onClick = { viewModel.applyPreset(preset) },
                    modifier = Modifier.testTag("export_preset_${preset.name.lowercase()}")
                )
            }
        }

        BrandCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BrandSectionHeader(title = "Resolution", trailing = "${outW}×${outH}")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportResolution.entries.forEach { res ->
                        BrandChip(
                            label = res.label,
                            selected = config.resolution == res,
                            onClick = { viewModel.setResolution(res) }
                        )
                    }
                }
                if (config.resolution == ExportResolution.CUSTOM) {
                    var wDraft by remember(config.customWidth) { mutableStateOf(config.customWidth.toString()) }
                    var hDraft by remember(config.customHeight) { mutableStateOf(config.customHeight.toString()) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BrandTextField(
                            value = wDraft,
                            onValueChange = {
                                wDraft = it.filter { c -> c.isDigit() }.take(4)
                                wDraft.toIntOrNull()?.let { w -> viewModel.setCustomDimensions(w, config.customHeight) }
                            },
                            label = "Width",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Text("×", color = extended.textPrimary)
                        BrandTextField(
                            value = hDraft,
                            onValueChange = {
                                hDraft = it.filter { c -> c.isDigit() }.take(4)
                                hDraft.toIntOrNull()?.let { h -> viewModel.setCustomDimensions(config.customWidth, h) }
                            },
                            label = "Height",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        BrandCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BrandSectionHeader(title = "Frame Rate", trailing = "${config.fps} FPS")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportConfig.standardFpsChoices.forEach { fps ->
                        BrandChip(
                            label = "$fps FPS",
                            selected = !config.isCustomFps && config.fps == fps,
                            onClick = { viewModel.setFps(fps, custom = false) }
                        )
                    }
                    BrandChip(
                        label = "Custom",
                        selected = config.isCustomFps,
                        onClick = { viewModel.setFps(config.fps, custom = true) }
                    )
                }
                if (config.isCustomFps) {
                    var fpsDraft by remember(config.fps) { mutableStateOf(config.fps.toString()) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BrandSlider(
                            value = config.fps.toFloat().coerceIn(24f, 120f),
                            onValueChange = { viewModel.setFps(it.roundToInt(), custom = true) },
                            valueRange = 24f..120f,
                            modifier = Modifier.weight(1f)
                        )
                        BrandTextField(
                            value = fpsDraft,
                            onValueChange = {
                                fpsDraft = it.filter { c -> c.isDigit() }.take(3)
                                fpsDraft.toIntOrNull()?.let { f ->
                                    if (f in 24..120) viewModel.setFps(f, custom = true)
                                }
                            },
                            label = "FPS",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(96.dp)
                        )
                    }
                }
            }
        }

        BrandCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var mbpsText by remember(config.bitrateMbps) {
                    mutableStateOf(config.bitrateMbps.roundToInt().toString())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Video Bitrate", style = MaterialTheme.typography.titleSmall, color = extended.textPrimary)
                        Text(
                            text = "1 – 80 Mbps",
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.textSecondary
                        )
                    }
                    BrandTextField(
                        value = mbpsText,
                        onValueChange = { input ->
                            val clean = input.filter { it.isDigit() }.take(2)
                            mbpsText = clean
                            clean.toIntOrNull()?.let { v ->
                                viewModel.setBitrateMbps(v.coerceIn(1, 80).toFloat())
                            }
                        },
                        label = "Mbps",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(104.dp)
                            .testTag("export_bitrate_input")
                    )
                }

                BrandSlider(
                    value = config.bitrateMbps.coerceIn(1f, 80f),
                    onValueChange = { viewModel.setBitrateMbps(it.roundToInt().toFloat()) },
                    valueRange = 1f..80f,
                    modifier = Modifier.testTag("export_bitrate_slider")
                )

                BrandDivider()
                BrandSectionHeader(title = "Video Codec")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodec.entries.forEach { codec ->
                        BrandChip(
                            label = codec.label,
                            selected = config.codec == codec,
                            onClick = { viewModel.setCodec(codec) }
                        )
                    }
                }

                BrandDivider()
                BrandSectionHeader(title = "Audio Bitrate (AAC)")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportConfig.audioBitrateChoicesKbps.forEach { kbps ->
                        BrandChip(
                            label = "$kbps kbps",
                            selected = config.audioBitrateKbps == kbps,
                            onClick = { viewModel.setAudioBitrateKbps(kbps) }
                        )
                    }
                }

                BrandDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Container Format", style = MaterialTheme.typography.titleSmall, color = extended.textPrimary)
                    BrandChip(
                        label = config.formatLabel,
                        selected = true,
                        onClick = {}
                    )
                }
            }
        }

        BrandButton(
            text = "Export Video (${config.formatLabel})",
            icon = Icons.Outlined.FileDownload,
            onClick = viewModel::startExport,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("export_start_button")
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ExportProgressContent(
    progressPct: Int,
    config: ExportConfig,
    onCancel: () -> Unit
) {
    val extended = LocalCapturaColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        BrandCard(
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("export_progress_card")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BrandLogoMark(size = 56.dp)
                Text(
                    text = "Rendering Edited Video…",
                    style = MaterialTheme.typography.titleLarge,
                    color = extended.textPrimary
                )
                Text(
                    text = "${config.resolution.label} • ${config.fps} FPS • ${config.codec.label} • ${config.formatLabel}",
                    style = MaterialTheme.typography.labelMedium.asTabularNumeric(),
                    color = extended.gradientStart
                )
                BrandProgressBar(progress = progressPct / 100f, height = 8.dp)
                Text(
                    text = "$progressPct%",
                    style = MaterialTheme.typography.headlineMedium.asTabularNumeric().copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = extended.gradientStart
                )
                BrandOutlinedButton(
                    text = "Cancel Export",
                    icon = Icons.Outlined.Close,
                    borderColor = extended.recordRed,
                    textColor = extended.recordRed,
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_cancel_button")
                )
            }
        }
    }
}

@Composable
private fun ExportResultContent(
    output: EditorExportOutput,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onBackToEditor: () -> Unit
) {
    val context = LocalContext.current
    val extended = LocalCapturaColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        BrandCard(
            borderColor = extended.success,
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("export_result_card")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(extended.surface)
                        .border(1.dp, extended.success, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = extended.success,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Text(
                    text = "Export Complete",
                    style = MaterialTheme.typography.headlineSmall,
                    color = extended.textPrimary
                )

                Text(
                    text = output.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = extended.gradientStart,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "${output.width}×${output.height} • ${Formatter.formatShortFileSize(context, output.sizeBytes)} • Saved to Movies/Captura",
                    style = MaterialTheme.typography.labelMedium,
                    color = extended.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                BrandButton(
                    text = "Open in Player",
                    icon = Icons.Outlined.PlayArrow,
                    onClick = onOpen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_result_open")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrandOutlinedButton(
                        text = "Share",
                        icon = Icons.Outlined.Share,
                        onClick = onShare,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_result_share")
                    )
                    BrandOutlinedButton(
                        text = "Delete",
                        icon = Icons.Outlined.Delete,
                        borderColor = extended.recordRed,
                        textColor = extended.recordRed,
                        onClick = onDelete,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_result_delete")
                    )
                }

                BrandOutlinedButton(
                    text = "Back to Editor",
                    onClick = onBackToEditor,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
