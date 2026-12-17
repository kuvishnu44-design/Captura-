package com.brand.gamerec.ui.screens.trim

import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import com.brand.gamerec.recorder.trim.TrimExportMode
import com.brand.gamerec.recorder.trim.ZoomWindow
import com.brand.gamerec.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimScreen(
    onNavigateBack: () -> Unit,
    onOpenClipInPlayer: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TrimViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect((uiState as? TrimUiState.Ready)?.exportError) {
        val err = (uiState as? TrimUiState.Ready)?.exportError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        viewModel.clearExportBanner()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("trim_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("trim_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    val title = (uiState as? TrimUiState.Ready)?.recording?.title ?: "Precision Trimmer"
                    Column {
                        Text(
                            text = "Precision Trimmer",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    val ready = uiState as? TrimUiState.Ready
                    Button(
                        onClick = viewModel::startExport,
                        enabled = ready != null && ready.exportWorkId == null,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("trim_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCut,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export")
                    }
                }
            )
        }
    ) { innerPadding ->
        when (val state = uiState) {
            TrimUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is TrimUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onNavigateBack) {
                            Text("Go Back")
                        }
                    }
                }
            }

            is TrimUiState.Ready -> {
                TrimEditorContent(
                    state = state,
                    viewModel = viewModel,
                    onOpenClipInPlayer = onOpenClipInPlayer,
                    onNavigateBack = onNavigateBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun TrimEditorContent(
    state: TrimUiState.Ready,
    viewModel: TrimViewModel,
    onOpenClipInPlayer: (Long) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Export success banner
            if (state.exportCompletedClipId != null) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = primary
                            )
                            Text(
                                text = "Saved to Library",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.exportMode != TrimExportMode.GIF) {
                                TextButton(
                                    onClick = { onOpenClipInPlayer(state.exportCompletedClipId) },
                                    modifier = Modifier.testTag("trim_open_exported_player")
                                ) {
                                    Text("Play")
                                }
                            }
                            TextButton(onClick = onNavigateBack) {
                                Text("Library")
                            }
                        }
                    }
                }
            }

            // Video Preview Viewport
            Surface(
                shape = MaterialTheme.shapes.large,
                color = Color.Black,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                player = viewModel.exoPlayer
                            }
                        },
                        update = { pv ->
                            if (pv.player !== viewModel.exoPlayer) {
                                pv.player = viewModel.exoPlayer
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Playhead timestamp pill
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = formatPreciseTime(state.currentPositionMs),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Selection duration pill
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = primary.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        val selectedDuration = (state.endMs - state.startMs).coerceAtLeast(0L)
                        Text(
                            text = "Clip ${formatPreciseTime(selectedDuration)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Transport & Preview Range Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = viewModel::togglePlayPause,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trim_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isPlaying) "Pause" else "Play")
                }

                OutlinedButton(
                    onClick = viewModel::previewSelectedRange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trim_preview_range_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Replay,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Preview Selection")
                }
            }

            // Zoom Mode Bar
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ZoomIn,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Precise Timeline Zoom",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            text = "${formatPreciseTime(state.zoomWindow.startMs)} – ${formatPreciseTime(state.zoomWindow.endMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1f, 2f, 4f, 8f).forEach { factor ->
                            val selected = kotlin.math.abs(state.zoomFactor - factor) < 0.05f
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setZoomFactor(factor) },
                                label = {
                                    Text(
                                        text = "${factor.toInt()}x",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trim_zoom_${factor.toInt()}x")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Filmstrip Timeline with draggable start & end handles
                    FilmstripTrimTimeline(
                        thumbnails = state.thumbnails,
                        isLoadingThumbnails = state.isLoadingThumbnails,
                        zoomWindow = state.zoomWindow,
                        startMs = state.startMs,
                        endMs = state.endMs,
                        currentPositionMs = state.currentPositionMs,
                        keyframesMs = state.keyframesMs,
                        accentColor = primary,
                        onStartMsChanged = viewModel::updateStartMs,
                        onEndMsChanged = viewModel::updateEndMs,
                        onSeek = viewModel::seekTo
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Fine-tune +/- 100ms steppers & handle readouts
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HandleFineTuneControl(
                            label = "Start",
                            timeMs = state.startMs,
                            onMinus = { viewModel.nudgeStartMs(-100L) },
                            onPlus = { viewModel.nudgeStartMs(+100L) },
                            testTagPrefix = "trim_start"
                        )
                        HandleFineTuneControl(
                            label = "End",
                            timeMs = state.endMs,
                            onMinus = { viewModel.nudgeEndMs(-100L) },
                            onPlus = { viewModel.nudgeEndMs(+100L) },
                            testTagPrefix = "trim_end"
                        )
                    }

                    if (state.exportMode == TrimExportMode.LOSSLESS && state.keyframesMs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Lossless keyframe snap: starts at ${formatPreciseTime(state.snappedPreviewRange.startMs)} (nearest preceding I-frame)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Export Mode Selector
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Export Mode",
                        style = MaterialTheme.typography.titleSmall
                    )

                    TrimExportMode.entries.forEach { mode ->
                        val selected = state.exportMode == mode
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .border(
                                    width = if (selected) 1.5.dp else 0.dp,
                                    color = if (selected) primary else Color.Transparent,
                                    shape = MaterialTheme.shapes.medium
                                )
                                .clickable { viewModel.setExportMode(mode) }
                                .testTag("trim_mode_${mode.name}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }

                    // Save as New vs Replace Original
                    if (state.exportMode != TrimExportMode.GIF) {
                        Spacer(modifier = Modifier.height(4.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !state.replaceOriginal,
                                onClick = { viewModel.setReplaceOriginal(false) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier.testTag("trim_save_as_new")
                            ) {
                                Text("Save as New")
                            }
                            SegmentedButton(
                                selected = state.replaceOriginal,
                                onClick = { viewModel.setReplaceOriginal(true) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier.testTag("trim_replace_original")
                            ) {
                                Text("Replace Original")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Export Progress Modal
    if (state.exportWorkId != null) {
        AlertDialog(
            onDismissRequest = { /* Keep modal until cancelled or complete */ },
            title = { Text("Exporting ${state.exportMode.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = state.exportStatusText.ifBlank { "Processing..." },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (state.exportProgressPct > 0) {
                        LinearProgressIndicator(
                            progress = { state.exportProgressPct / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${state.exportProgressPct}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = primary
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::cancelExport,
                    modifier = Modifier.testTag("trim_cancel_export_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FilmstripTrimTimeline(
    thumbnails: List<Bitmap>,
    isLoadingThumbnails: Boolean,
    zoomWindow: ZoomWindow,
    startMs: Long,
    endMs: Long,
    currentPositionMs: Long,
    keyframesMs: List<Long>,
    accentColor: Color,
    onStartMsChanged: (Long) -> Unit,
    onEndMsChanged: (Long) -> Unit,
    onSeek: (Long) -> Unit
) {
    val density = LocalDensity.current
    val handleHitWidthDp = 48.dp
    val handleVisualWidthDp = 16.dp

    val currentWindow by rememberUpdatedState(zoomWindow)
    val currentStartMs by rememberUpdatedState(startMs)
    val currentEndMs by rememberUpdatedState(endMs)
    val onStartCallback by rememberUpdatedState(onStartMsChanged)
    val onEndCallback by rememberUpdatedState(onEndMsChanged)
    val onSeekCallback by rememberUpdatedState(onSeek)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .testTag("trim_timeline")
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val handleHitPx = with(density) { handleHitWidthDp.toPx() }
        val spanMs = zoomWindow.spanMs.toFloat().coerceAtLeast(1f)

        fun msToX(ms: Long): Float =
            (((ms - zoomWindow.startMs).toFloat() / spanMs) * totalWidthPx).coerceIn(0f, totalWidthPx)

        val startX = msToX(startMs)
        val endX = msToX(endMs)
        val playheadX = msToX(currentPositionMs)

        // Filmstrip frames background + tap to seek
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.Center)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
                .pointerInput(totalWidthPx, zoomWindow) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / totalWidthPx).coerceIn(0f, 1f)
                        val target = currentWindow.startMs + (currentWindow.spanMs * frac).toLong()
                        onSeekCallback(target)
                    }
                }
        ) {
            if (thumbnails.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    thumbnails.forEach { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else if (isLoadingThumbnails) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            // Dim outside selection + selection bracket + keyframe ticks + playhead
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (startX > 0f) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.62f),
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(startX, size.height)
                    )
                }
                if (endX < size.width) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.62f),
                        topLeft = Offset(endX, 0f),
                        size = androidx.compose.ui.geometry.Size((size.width - endX).coerceAtLeast(0f), size.height)
                    )
                }

                // Keyframe dots along bottom edge
                keyframesMs.forEach { kf ->
                    if (kf in zoomWindow.startMs..zoomWindow.endMs) {
                        val kx = msToX(kf)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.5f),
                            radius = 2.5f,
                            center = Offset(kx, size.height - 6f)
                        )
                    }
                }

                // Top & bottom neon border between handles
                val rectW = (endX - startX).coerceAtLeast(2f)
                drawRect(
                    color = accentColor,
                    topLeft = Offset(startX, 0f),
                    size = androidx.compose.ui.geometry.Size(rectW, 4f)
                )
                drawRect(
                    color = accentColor,
                    topLeft = Offset(startX, size.height - 4f),
                    size = androidx.compose.ui.geometry.Size(rectW, 4f)
                )

                // Playhead line
                drawLine(
                    color = Color.White,
                    start = Offset(playheadX, 0f),
                    end = Offset(playheadX, size.height),
                    strokeWidth = 3f
                )
            }
        }

        // Start handle (48dp wide hit box centered on startX)
        var dragStartOriginMs by remember { mutableFloatStateOf(0f) }
        var dragStartAccumPx by remember { mutableFloatStateOf(0f) }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (startX - handleHitPx / 2f).roundToInt(),
                        y = 0
                    )
                }
                .size(width = handleHitWidthDp, height = 82.dp)
                .pointerInput(totalWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragStartOriginMs = currentStartMs.toFloat()
                            dragStartAccumPx = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragStartAccumPx += dragAmount
                            val deltaMs = (dragStartAccumPx / totalWidthPx) * currentWindow.spanMs.toFloat()
                            onStartCallback((dragStartOriginMs + deltaMs).toLong())
                        }
                    )
                }
                .testTag("trim_start_handle")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = handleVisualWidthDp, height = 72.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(accentColor)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onPrimary)
                )
            }
        }

        // End handle (48dp wide hit box centered on endX)
        var dragEndOriginMs by remember { mutableFloatStateOf(0f) }
        var dragEndAccumPx by remember { mutableFloatStateOf(0f) }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (endX - handleHitPx / 2f).roundToInt(),
                        y = 0
                    )
                }
                .size(width = handleHitWidthDp, height = 82.dp)
                .pointerInput(totalWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragEndOriginMs = currentEndMs.toFloat()
                            dragEndAccumPx = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragEndAccumPx += dragAmount
                            val deltaMs = (dragEndAccumPx / totalWidthPx) * currentWindow.spanMs.toFloat()
                            onEndCallback((dragEndOriginMs + deltaMs).toLong())
                        }
                    )
                }
                .testTag("trim_end_handle")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = handleVisualWidthDp, height = 72.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(accentColor)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onPrimary)
                )
            }
        }
    }
}

@Composable
private fun HandleFineTuneControl(
    label: String,
    timeMs: Long,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    testTagPrefix: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$label ${formatPreciseTime(timeMs)}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = onMinus,
                modifier = Modifier.testTag("${testTagPrefix}_minus_100ms")
            ) {
                Text("-0.1s", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onPlus,
                modifier = Modifier.testTag("${testTagPrefix}_plus_100ms")
            ) {
                Text("+0.1s", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun formatPreciseTime(durationMs: Long): String {
    val safe = durationMs.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val tenths = (safe % 1000L) / 100L
    val mins = (totalSec / 60L) % 60L
    val hours = totalSec / 3600L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d.%d", hours, mins, secs, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
    }
}
