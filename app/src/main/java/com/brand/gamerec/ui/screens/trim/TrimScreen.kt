package com.brand.gamerec.ui.screens.trim

import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import com.brand.gamerec.recorder.trim.TrimExportMode
import com.brand.gamerec.recorder.trim.ZoomWindow
import com.brand.gamerec.ui.theme.BrandButton
import com.brand.gamerec.ui.theme.BrandCard
import com.brand.gamerec.ui.theme.BrandCardShape
import com.brand.gamerec.ui.theme.BrandChip
import com.brand.gamerec.ui.theme.BrandLoadingView
import com.brand.gamerec.ui.theme.BrandOutlinedButton
import com.brand.gamerec.ui.theme.BrandProgressBar
import com.brand.gamerec.ui.theme.BrandSectionHeader
import com.brand.gamerec.ui.theme.BrandTopBar
import com.brand.gamerec.ui.theme.LocalCapturaColors
import com.brand.gamerec.ui.theme.asTabularNumeric
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TrimScreen(
    onNavigateBack: () -> Unit,
    onOpenClipInPlayer: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TrimViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val extended = LocalCapturaColors.current

    LaunchedEffect((uiState as? TrimUiState.Ready)?.exportError) {
        val err = (uiState as? TrimUiState.Ready)?.exportError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        viewModel.clearExportBanner()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("trim_screen"),
        containerColor = extended.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val ready = uiState as? TrimUiState.Ready
            BrandTopBar(
                title = "Precision Trimmer",
                subtitle = ready?.recording?.title,
                onNavigateBack = onNavigateBack,
                actions = {
                    BrandButton(
                        text = "Export",
                        icon = Icons.Outlined.ContentCut,
                        onClick = viewModel::startExport,
                        enabled = ready != null && ready.exportWorkId == null,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("trim_export_button")
                    )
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
                    BrandLoadingView(message = "Loading trimmer…")
                }
            }

            is TrimUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BrandCard(
                        borderColor = extended.recordRed,
                        contentPadding = PaddingValues(24.dp),
                        modifier = Modifier.widthIn(max = 460.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = extended.recordRed
                            )
                            BrandButton(
                                text = "Go Back",
                                onClick = onNavigateBack
                            )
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
    val extended = LocalCapturaColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Export success banner
            if (state.exportCompletedClipId != null) {
                BrandCard(
                    backgroundColor = extended.surface,
                    borderColor = extended.success.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = extended.success,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Saved to Library",
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.textPrimary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.exportMode != TrimExportMode.GIF) {
                                BrandOutlinedButton(
                                    text = "Play",
                                    onClick = { onOpenClipInPlayer(state.exportCompletedClipId) },
                                    modifier = Modifier.testTag("trim_open_exported_player")
                                )
                            }
                            BrandOutlinedButton(
                                text = "Library",
                                onClick = onNavigateBack
                            )
                        }
                    }
                }
            }

            // Video Preview Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(BrandCardShape)
                    .background(Color.Black)
                    .border(1.dp, extended.cardBorder, BrandCardShape)
            ) {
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
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(extended.surface.copy(alpha = 0.85f))
                        .border(1.dp, extended.cardBorder, RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = formatPreciseTime(state.currentPositionMs),
                        style = MaterialTheme.typography.labelMedium.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.textPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Selection duration pill
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(extended.surface.copy(alpha = 0.90f))
                        .border(1.dp, extended.cardBorder, RoundedCornerShape(8.dp))
                ) {
                    val selectedDuration = (state.endMs - state.startMs).coerceAtLeast(0L)
                    Text(
                        text = "Clip ${formatPreciseTime(selectedDuration)}",
                        style = MaterialTheme.typography.labelMedium.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.gradientStart,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Transport & Preview Range Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandButton(
                    text = if (state.isPlaying) "Pause" else "Play",
                    icon = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    onClick = viewModel::togglePlayPause,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trim_play_pause_button")
                )

                BrandOutlinedButton(
                    text = "Preview Selection",
                    icon = Icons.Outlined.Replay,
                    onClick = viewModel::previewSelectedRange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trim_preview_range_button")
                )
            }

            // Zoom Mode Bar & Filmstrip
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ZoomIn,
                                contentDescription = null,
                                tint = extended.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Precise Timeline Zoom",
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.textPrimary
                            )
                        }
                        Text(
                            text = "${formatPreciseTime(state.zoomWindow.startMs)} – ${formatPreciseTime(state.zoomWindow.endMs)}",
                            style = MaterialTheme.typography.labelMedium.asTabularNumeric().copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = extended.textSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1f, 2f, 4f, 8f).forEach { factor ->
                            val selected = kotlin.math.abs(state.zoomFactor - factor) < 0.05f
                            BrandChip(
                                label = "${factor.toInt()}x",
                                selected = selected,
                                onClick = { viewModel.setZoomFactor(factor) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trim_zoom_${factor.toInt()}x")
                            )
                        }
                    }

                    FilmstripTrimTimeline(
                        thumbnails = state.thumbnails,
                        isLoadingThumbnails = state.isLoadingThumbnails,
                        zoomWindow = state.zoomWindow,
                        startMs = state.startMs,
                        endMs = state.endMs,
                        currentPositionMs = state.currentPositionMs,
                        keyframesMs = state.keyframesMs,
                        accentColor = extended.gradientStart,
                        onStartMsChanged = viewModel::updateStartMs,
                        onEndMsChanged = viewModel::updateEndMs,
                        onSeek = viewModel::seekTo
                    )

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
                        Text(
                            text = "Lossless keyframe snap: starts at ${formatPreciseTime(state.snappedPreviewRange.startMs)} (nearest preceding I-frame)",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.textSecondary
                        )
                    }
                }
            }

            // Export Mode Selector
            BrandSectionHeader(title = "Export Mode")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrimExportMode.entries.forEach { mode ->
                        val selected = state.exportMode == mode
                        BrandCard(
                            backgroundColor = extended.surface,
                            borderColor = if (selected) extended.gradientStart else extended.cardBorder,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            onClick = { viewModel.setExportMode(mode) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("trim_mode_${mode.name}")
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) extended.gradientStart else extended.textPrimary
                            )
                            Text(
                                text = mode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.textSecondary
                            )
                        }
                    }

                    if (state.exportMode != TrimExportMode.GIF) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BrandChip(
                                label = "Save as New",
                                selected = !state.replaceOriginal,
                                onClick = { viewModel.setReplaceOriginal(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trim_save_as_new")
                            )
                            BrandChip(
                                label = "Replace Original",
                                selected = state.replaceOriginal,
                                onClick = { viewModel.setReplaceOriginal(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trim_replace_original")
                            )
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
            shape = BrandCardShape,
            containerColor = extended.card,
            titleContentColor = extended.textPrimary,
            textContentColor = extended.textSecondary,
            title = {
                Text(
                    text = "Exporting ${state.exportMode.label}",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = state.exportStatusText.ifBlank { "Processing..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = extended.textSecondary
                    )
                    if (state.exportProgressPct > 0) {
                        BrandProgressBar(
                            progress = state.exportProgressPct / 100f,
                            height = 6.dp
                        )
                        Text(
                            text = "${state.exportProgressPct}%",
                            style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = extended.gradientStart
                        )
                    } else {
                        CircularProgressIndicator(
                            color = extended.gradientStart,
                            trackColor = extended.cardBorder,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            },
            confirmButton = {
                BrandOutlinedButton(
                    text = "Cancel",
                    onClick = viewModel::cancelExport,
                    modifier = Modifier.testTag("trim_cancel_export_button")
                )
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
                        .background(Color(0xFF05060C))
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
                        .background(Color(0xFF05060C))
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
    val extended = LocalCapturaColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "$label ${formatPreciseTime(timeMs)}",
            style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = extended.textPrimary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandOutlinedButton(
                text = "-0.1s",
                onClick = onMinus,
                modifier = Modifier.testTag("${testTagPrefix}_minus_100ms")
            )
            BrandOutlinedButton(
                text = "+0.1s",
                onClick = onPlus,
                modifier = Modifier.testTag("${testTagPrefix}_plus_100ms")
            )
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
