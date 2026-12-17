package com.brand.screenrec.ui.screens.editor

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FilterBAndW
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.PlayerView
import com.brand.screenrec.recorder.editor.EditorTool
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandButtonShape
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandDivider
import com.brand.screenrec.ui.theme.BrandLoadingView
import com.brand.screenrec.ui.theme.BrandProgressBar
import com.brand.screenrec.ui.theme.BrandSectionHeader
import com.brand.screenrec.ui.theme.BrandSlider
import com.brand.screenrec.ui.theme.BrandTopBar
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    onNavigateBack: () -> Unit,
    onOpenExport: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditorViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val extended = LocalCapturaColors.current

    val mergeClipsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.appendClipUris(uris)
    }

    val musicPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.setMusicTrack(uri)
    }

    BackHandler(onBack = onNavigateBack)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is EditorUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = extended.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("editor_screen")
    ) { innerPadding ->
        when (val state = uiState) {
            is EditorUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    BrandLoadingView(message = "Loading Timeline Project…")
                }
            }

            is EditorUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    BrandCard(
                        borderColor = extended.recordRed,
                        contentPadding = PaddingValues(24.dp)
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.titleMedium,
                            color = extended.recordRed
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        BrandButton(text = "Back", onClick = onNavigateBack)
                    }
                }
            }

            is EditorUiState.Ready -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    BrandTopBar(
                        title = state.recording.title,
                        subtitle = state.autosaveLabel,
                        onNavigateBack = onNavigateBack,
                        actions = {
                            IconButton(
                                onClick = viewModel::undo,
                                enabled = state.canUndo,
                                modifier = Modifier.testTag("editor_undo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                                    contentDescription = "Undo",
                                    tint = if (state.canUndo) extended.textPrimary else extended.textDisabled,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            IconButton(
                                onClick = viewModel::redo,
                                enabled = state.canRedo,
                                modifier = Modifier.testTag("editor_redo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Redo,
                                    contentDescription = "Redo",
                                    tint = if (state.canRedo) extended.textPrimary else extended.textDisabled,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            BrandButton(
                                text = "Export",
                                icon = Icons.Outlined.FileDownload,
                                onClick = {
                                    if (state.isPlaying) viewModel.togglePlayPause()
                                    onOpenExport(state.recording.id)
                                },
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .testTag("editor_open_export_button")
                            )
                        }
                    )

                    if (state.isBusy) {
                        BrandProgressBar(progress = 0.65f)
                        Text(
                            text = state.busyLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.gradientStart,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        EditorPreviewStage(
                            exoPlayer = viewModel.exoPlayer,
                            state = state,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSelectOverlay = viewModel::selectOverlay,
                            onDragText = viewModel::moveTextOverlay,
                            onDragSticker = viewModel::moveSticker
                        )

                        EditorTimelineStrip(
                            state = state,
                            onSeekGlobal = viewModel::seekToGlobal,
                            onSelectSegment = viewModel::selectSegment
                        )

                        BrandCard(
                            contentPadding = PaddingValues(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_tool_inspector")
                        ) {
                            EditorToolInspectorContent(
                                state = state,
                                viewModel = viewModel,
                                onLaunchMergePicker = {
                                    mergeClipsLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                onLaunchMusicPicker = {
                                    musicPickerLauncher.launch(arrayOf("audio/*"))
                                }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(extended.surface)
                            .navigationBarsPadding()
                    ) {
                        BrandDivider()
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("editor_bottom_toolbar")
                        ) {
                            items(EditorTool.entries, key = { it.name }) { tool ->
                                val selected = state.selectedTool == tool
                                val tint = if (selected) extended.textPrimary else extended.textSecondary
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(BrandButtonShape)
                                        .background(
                                            if (selected) extended.card else Color.Transparent,
                                            BrandButtonShape
                                        )
                                        .border(
                                            width = if (selected) 1.dp else 0.dp,
                                            color = if (selected) extended.gradientStart else Color.Transparent,
                                            shape = BrandButtonShape
                                        )
                                        .clickable { viewModel.selectTool(tool) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("editor_tool_${tool.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = toolIcon(tool),
                                            contentDescription = tool.label,
                                            tint = if (selected) extended.gradientStart else tint,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = tool.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tint,
                                            maxLines = 1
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

@Composable
private fun EditorPreviewStage(
    exoPlayer: androidx.media3.exoplayer.ExoPlayer,
    state: EditorUiState.Ready,
    onTogglePlayPause: () -> Unit,
    onSelectOverlay: (String?) -> Unit,
    onDragText: (String, Float, Float) -> Unit,
    onDragSticker: (String, Float, Float) -> Unit
) {
    val project = state.project
    val extended = LocalCapturaColors.current

    val fadeAlpha = remember(state.playheadMs, project.rawTotalDurationMs, project.fadeInMs, project.fadeOutMs) {
        val inAlpha = if (project.fadeInMs > 0) (state.playheadMs.toFloat() / project.fadeInMs).coerceIn(0f, 1f) else 1f
        val remaining = (project.rawTotalDurationMs - state.playheadMs).coerceAtLeast(0L)
        val outAlpha = if (project.fadeOutMs > 0) (remaining.toFloat() / project.fadeOutMs).coerceIn(0f, 1f) else 1f
        minOf(inAlpha, outAlpha)
    }

    val brightnessOffset = project.filter.brightness

    BrandCard(
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(extended.background)
                .clickable { onSelectOverlay(null) }
        ) {
            val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = project.rotationDegrees.toFloat()
                        scaleX = if (project.flipHorizontal) -1f else 1f
                        scaleY = if (project.flipVertical) -1f else 1f
                        alpha = fadeAlpha * (1f - kotlin.math.abs(brightnessOffset) * 0.15f)
                    }
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            player = exoPlayer
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (!project.filter.isNeutral) {
                val filterColor = when {
                    brightnessOffset > 0.02f -> Color.White.copy(alpha = (brightnessOffset * 0.45f).coerceIn(0f, 0.4f))
                    brightnessOffset < -0.02f -> Color.Black.copy(alpha = (-brightnessOffset * 0.65f).coerceIn(0f, 0.55f))
                    else -> Color.Transparent
                }
                val satTint = if (project.filter.saturation < -0.1f) {
                    Color.Gray.copy(alpha = (-project.filter.saturation * 0.4f).coerceIn(0f, 0.45f))
                } else Color.Transparent

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(filterColor)
                        .background(satTint)
                )
            }

            if (!project.crop.isIdentity) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val l = project.crop.leftFraction * size.width
                    val t = project.crop.topFraction * size.height
                    val r = project.crop.rightFraction * size.width
                    val b = project.crop.bottomFraction * size.height
                    val scrim = Color(0x99040710)
                    drawRect(scrim, Offset.Zero, Size(size.width, t))
                    drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
                    drawRect(scrim, Offset(0f, t), Size(l, b - t))
                    drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))
                    drawRect(
                        brush = extended.primaryGradient,
                        topLeft = Offset(l, t),
                        size = Size((r - l).coerceAtLeast(1f), (b - t).coerceAtLeast(1f)),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            project.textOverlays.forEach { item ->
                val isSelected = state.selectedOverlayId == item.id
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = ((item.xFraction * stageW) - 70f).roundToInt(),
                                y = ((item.yFraction * stageH) - 24f).roundToInt()
                            )
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (item.hasPillBackground) extended.surface.copy(alpha = 0.85f) else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) extended.gradientStart else extended.cardBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .pointerInput(item.id) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onSelectOverlay(item.id)
                                onDragText(item.id, dragAmount.x / stageW, dragAmount.y / stageH)
                            }
                        }
                        .clickable { onSelectOverlay(item.id) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = item.text,
                        color = Color(item.colorHex),
                        fontSize = (14f * item.scale).sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            project.stickers.forEach { sticker ->
                val isSelected = state.selectedOverlayId == sticker.id
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = ((sticker.xFraction * stageW) - 36f).roundToInt(),
                                y = ((sticker.yFraction * stageH) - 36f).roundToInt()
                            )
                        }
                        .clip(CircleShape)
                        .border(
                            width = if (isSelected) 1.5.dp else 0.dp,
                            color = if (isSelected) extended.gradientStart else Color.Transparent,
                            shape = CircleShape
                        )
                        .pointerInput(sticker.id) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onSelectOverlay(sticker.id)
                                onDragSticker(sticker.id, dragAmount.x / stageW, dragAmount.y / stageH)
                            }
                        }
                        .clickable { onSelectOverlay(sticker.id) }
                        .padding(4.dp)
                ) {
                    Text(
                        text = sticker.emoji,
                        fontSize = (28f * sticker.scale).sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(extended.surface, CircleShape)
                        .border(1.dp, extended.cardBorder, CircleShape)
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("editor_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = extended.gradientStart,
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (project.speed != 1f) {
                    BadgePill("${String.format(Locale.US, "%.2fx", project.speed)}")
                }
                if (project.muted) {
                    BadgePill("MUTED")
                }
                if (project.musicUri != null) {
                    BadgePill("MUSIC")
                }
            }
        }
    }
}

@Composable
private fun BadgePill(text: String) {
    val extended = LocalCapturaColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(extended.surface.copy(alpha = 0.9f), CircleShape)
            .border(1.dp, extended.cardBorder, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.asTabularNumeric().copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = extended.gradientStart
        )
    }
}

@Composable
private fun EditorTimelineStrip(
    state: EditorUiState.Ready,
    onSeekGlobal: (Long) -> Unit,
    onSelectSegment: (Int) -> Unit
) {
    val project = state.project
    val extended = LocalCapturaColors.current

    BrandCard(contentPadding = PaddingValues(16.dp)) {
        BrandSectionHeader(
            title = "TIMELINE (${project.segments.size} clip${if (project.segments.size > 1) "s" else ""})",
            trailing = "${formatEditorTime(state.playheadMs)} / ${formatEditorTime(project.rawTotalDurationMs)}" +
                if (project.speed != 1f) " (Out ${formatEditorTime(project.effectiveDurationMs)})" else ""
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(BrandButtonShape)
                .background(extended.surface),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val total = project.rawTotalDurationMs.coerceAtLeast(1L).toFloat()
            project.segments.forEachIndexed { idx, seg ->
                val weight = (seg.activeDurationMs / total).coerceAtLeast(0.08f)
                val selected = idx == state.activeSegmentIndex
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(weight)
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(extended.card)
                        .border(
                            width = 1.dp,
                            color = if (selected) extended.gradientStart else extended.cardBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectSegment(idx) }
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = "#${idx + 1} ${formatEditorTime(seg.activeDurationMs)}",
                        style = MaterialTheme.typography.labelSmall.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (selected) extended.gradientStart else extended.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        BrandSlider(
            value = state.playheadMs.toFloat().coerceIn(0f, project.rawTotalDurationMs.toFloat().coerceAtLeast(1f)),
            onValueChange = { onSeekGlobal(it.toLong()) },
            valueRange = 0f..project.rawTotalDurationMs.toFloat().coerceAtLeast(1f),
            modifier = Modifier.testTag("editor_timeline_scrubber")
        )
    }
}

private fun toolIcon(tool: EditorTool): ImageVector = when (tool) {
    EditorTool.TRIM -> Icons.Outlined.ContentCut
    EditorTool.SPLIT -> Icons.Outlined.CallSplit
    EditorTool.MERGE -> Icons.Outlined.LibraryAdd
    EditorTool.CROP -> Icons.Outlined.Crop
    EditorTool.ROTATE_FLIP -> Icons.Outlined.RotateRight
    EditorTool.SPEED -> Icons.Outlined.Speed
    EditorTool.VOLUME -> Icons.AutoMirrored.Outlined.VolumeUp
    EditorTool.MUTE -> Icons.AutoMirrored.Outlined.VolumeOff
    EditorTool.TEXT -> Icons.Outlined.TextFields
    EditorTool.STICKER -> Icons.Outlined.EmojiEmotions
    EditorTool.FILTERS -> Icons.Outlined.FilterBAndW
    EditorTool.FADE -> Icons.Outlined.Gradient
    EditorTool.MUSIC -> Icons.Outlined.MusicNote
    EditorTool.EXTRACT_AUDIO -> Icons.Outlined.Audiotrack
    EditorTool.SCREENSHOT -> Icons.Outlined.CameraAlt
}

internal fun formatEditorTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val tenths = ((ms % 1000L) / 100L).coerceIn(0L, 9L)
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}
