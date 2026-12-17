package com.brand.gamerec.ui.screens.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.graphics.toRect
import androidx.core.util.Consumer
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.VideoSize
import androidx.media3.ui.PlayerView
import com.brand.gamerec.ui.theme.BrandButton
import com.brand.gamerec.ui.theme.BrandButtonShape
import com.brand.gamerec.ui.theme.BrandLoadingView
import com.brand.gamerec.ui.theme.BrandSlider
import com.brand.gamerec.ui.theme.BrandSwitch
import com.brand.gamerec.ui.theme.LocalCapturaColors
import com.brand.gamerec.ui.theme.asTabularNumeric
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onNavigateBack: () -> Unit,
    onOpenTrimmer: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val extended = LocalCapturaColors.current

    var controlsVisible by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var isInPipMode by remember { mutableStateOf(activity?.isInPictureInPictureMode == true) }
    var showAudioMixerSheet by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }

    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var seekBurstLabel by remember { mutableStateOf<String?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }

    // Listen to Android PiP mode changes
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
        }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    // Manage orientation & system bars for landscape fullscreen; always restore on exit
    DisposableEffect(isFullscreen, activity) {
        if (activity != null) {
            val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        activity.setPictureInPictureParams(
                            PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(seekBurstLabel) {
        if (seekBurstLabel != null) {
            delay(750L)
            seekBurstLabel = null
        }
    }
    LaunchedEffect(gestureHudLabel) {
        if (gestureHudLabel != null) {
            delay(900L)
            gestureHudLabel = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("player_screen")
    ) {
        when (val state = uiState) {
            is PlayerUiState.Loading -> {
                BrandLoadingView(
                    message = "Loading clip…",
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            is PlayerUiState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = extended.textPrimary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    BrandButton(
                        text = "Back to Library",
                        onClick = onNavigateBack
                    )
                }
            }

            is PlayerUiState.Ready -> {
                val pipModifier = Modifier.onGloballyPositioned { coords ->
                    if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val builder = PictureInPictureParams.Builder()
                        val size = state.videoSize
                        if (size != VideoSize.UNKNOWN && size.width > 0 && size.height > 0) {
                            val ratio = (size.width.toFloat() / size.height.toFloat())
                                .coerceIn(1f / 2.35f, 2.35f)
                            val w = (ratio * 1000f).roundToInt().coerceAtLeast(100)
                            val h = 1000
                            builder.setAspectRatio(Rational(w, h))
                        }
                        runCatching {
                            builder.setSourceRectHint(coords.boundsInWindow().toAndroidRectF().toRect())
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            builder.setAutoEnterEnabled(state.isPlaying)
                        }
                        runCatching { activity.setPictureInPictureParams(builder.build()) }
                    }
                }

                // Video Surface + Gesture Layer
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(pipModifier)
                        .pointerInput(state.durationMs) {
                            detectTapGestures(
                                onTap = { controlsVisible = !controlsVisible },
                                onDoubleTap = { offset ->
                                    val third = size.width / 3f
                                    when {
                                        offset.x < third -> {
                                            viewModel.seekRelative(-5_000L)
                                            seekBurstLabel = "-5s"
                                        }
                                        offset.x > third * 2f -> {
                                            viewModel.seekRelative(5_000L)
                                            seekBurstLabel = "+5s"
                                        }
                                        else -> viewModel.togglePlayPause()
                                    }
                                }
                            )
                        }
                        .pointerInput(activity, audioManager) {
                            detectVerticalDragGestures { change, dragAmount ->
                                change.consume()
                                val isLeftSide = change.position.x < size.width / 2f
                                val deltaFraction = -dragAmount / size.height.coerceAtLeast(1)
                                if (isLeftSide && activity != null) {
                                    val lp = activity.window.attributes
                                    val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                    val next = (current + deltaFraction * 1.4f).coerceIn(0.05f, 1.0f)
                                    lp.screenBrightness = next
                                    activity.window.attributes = lp
                                    gestureHudLabel = "Brightness ${(next * 100).roundToInt()}%"
                                } else if (!isLeftSide && audioManager != null) {
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val step = (deltaFraction * maxVol * 1.6f).roundToInt()
                                    if (step != 0) {
                                        val nextVol = (curVol + step).coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                        gestureHudLabel = "Volume ${(nextVol * 100f / maxVol).roundToInt()}%"
                                    } else {
                                        gestureHudLabel = "Volume ${(curVol * 100f / maxVol).roundToInt()}%"
                                    }
                                }
                            }
                        }
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                player = viewModel.exoPlayer
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { view ->
                            if (view.player !== viewModel.exoPlayer) {
                                view.player = viewModel.exoPlayer
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Transient Double-Tap / Gesture HUD Badges
                seekBurstLabel?.let { burst ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(extended.surface.copy(alpha = 0.92f), CircleShape)
                            .border(1.dp, extended.cardBorder, CircleShape)
                    ) {
                        Text(
                            text = burst,
                            style = MaterialTheme.typography.titleLarge.asTabularNumeric().copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = extended.gradientStart,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                        )
                    }
                }

                gestureHudLabel?.let { hud ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 72.dp)
                            .clip(BrandButtonShape)
                            .background(extended.surface.copy(alpha = 0.92f), BrandButtonShape)
                            .border(1.dp, extended.cardBorder, BrandButtonShape)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (hud.startsWith("Brightness")) {
                                    Icons.Outlined.Brightness6
                                } else {
                                    Icons.AutoMirrored.Outlined.VolumeUp
                                },
                                contentDescription = null,
                                tint = extended.gradientStart,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = hud,
                                style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = extended.textPrimary
                            )
                        }
                    }
                }

                // Custom Compose Player Controls (hidden in PiP)
                AnimatedVisibility(
                    visible = controlsVisible && !isInPipMode,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xB807070D),
                                        Color.Transparent,
                                        Color(0xD807070D)
                                    )
                                )
                            )
                    ) {
                        // Top App Overlay Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 12.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    isFullscreen = false
                                    onNavigateBack()
                                },
                                modifier = Modifier.testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = extended.textPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = state.recording.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = extended.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            IconButton(
                                onClick = {
                                    viewModel.pauseIfPlaying()
                                    isFullscreen = false
                                    onOpenTrimmer(state.recording.id)
                                },
                                modifier = Modifier.testTag("player_trim_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCut,
                                    contentDescription = "Trim clip",
                                    tint = extended.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            IconButton(
                                onClick = { showAudioMixerSheet = true },
                                modifier = Modifier.testTag("player_audio_mixer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GraphicEq,
                                    contentDescription = "Audio track mixer",
                                    tint = extended.gradientStart,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            activity.enterPictureInPictureMode(
                                                PictureInPictureParams.Builder().build()
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("player_pip_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PictureInPictureAlt,
                                        contentDescription = "Picture-in-picture",
                                        tint = extended.textSecondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { isFullscreen = !isFullscreen },
                                modifier = Modifier.testTag("player_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) {
                                        Icons.Outlined.FullscreenExit
                                    } else {
                                        Icons.Outlined.Fullscreen
                                    },
                                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                    tint = extended.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        // Center Transport Controls (-1 frame, Play/Pause, +1 frame)
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.stepFrame(forward = false) },
                                modifier = Modifier.testTag("player_step_back")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipPrevious,
                                    contentDescription = "Previous frame",
                                    tint = extended.textPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(extended.primaryGradient, CircleShape)
                                    .clickable(onClick = viewModel::togglePlayPause)
                                    .testTag("player_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = Color(0xFF05060C),
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            IconButton(
                                onClick = { viewModel.stepFrame(forward = true) },
                                modifier = Modifier.testTag("player_step_forward")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = "Next frame",
                                    tint = extended.textPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        // Bottom Timeline + Scrub Thumbnail Preview + Speed + Loop
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                        ) {
                            if (isScrubbing && state.scrubPreviewMs != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(extended.card.copy(alpha = 0.94f), RoundedCornerShape(12.dp))
                                        .border(1.dp, extended.cardBorder, RoundedCornerShape(12.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        state.scrubPreviewBitmap?.let { bmp ->
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Seek preview",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(width = 144.dp, height = 82.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                        }
                                        Text(
                                            text = formatPlayerTime(state.scrubPreviewMs),
                                            style = MaterialTheme.typography.labelMedium.asTabularNumeric().copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = extended.gradientStart
                                        )
                                    }
                                }
                            }

                            val sliderPos = if (isScrubbing) {
                                scrubPositionMs
                            } else {
                                state.currentPositionMs.toFloat()
                            }
                            BrandSlider(
                                value = sliderPos.coerceIn(0f, state.durationMs.toFloat().coerceAtLeast(1f)),
                                onValueChange = { value ->
                                    isScrubbing = true
                                    scrubPositionMs = value
                                    viewModel.requestScrubPreview(value.toLong())
                                },
                                onValueChangeFinished = {
                                    isScrubbing = false
                                    viewModel.seekTo(scrubPositionMs.toLong())
                                    viewModel.clearScrubPreview()
                                },
                                valueRange = 0f..state.durationMs.toFloat().coerceAtLeast(1f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("player_seek_slider")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${formatPlayerTime(state.currentPositionMs)} / ${formatPlayerTime(state.durationMs)}",
                                    style = MaterialTheme.typography.labelMedium.asTabularNumeric().copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = extended.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )

                                // Speed Picker
                                Box {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 36.dp)
                                            .clip(BrandButtonShape)
                                            .background(extended.card, BrandButtonShape)
                                            .border(1.dp, extended.cardBorder, BrandButtonShape)
                                            .clickable { showSpeedMenu = true }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .testTag("player_speed_button")
                                    ) {
                                        Text(
                                            text = "${state.playbackSpeed}x",
                                            style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = extended.gradientStart
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSpeedMenu,
                                        onDismissRequest = { showSpeedMenu = false },
                                        containerColor = extended.card
                                    ) {
                                        listOf(0.25f, 0.5f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "${speed}x",
                                                        style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                                                            fontWeight = FontWeight.SemiBold
                                                        ),
                                                        color = if (state.playbackSpeed == speed) {
                                                            extended.gradientStart
                                                        } else {
                                                            extended.textPrimary
                                                        }
                                                    )
                                                },
                                                onClick = {
                                                    showSpeedMenu = false
                                                    viewModel.setPlaybackSpeed(speed)
                                                }
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = viewModel::toggleLoop,
                                    modifier = Modifier.testTag("player_loop_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.isLooping) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                                        contentDescription = "Toggle loop",
                                        tint = if (state.isLooping) extended.gradientStart else extended.textSecondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Audio Track Mixer Sheet
                if (showAudioMixerSheet) {
                    ModalBottomSheet(
                        onDismissRequest = { showAudioMixerSheet = false },
                        containerColor = extended.surface,
                        contentColor = extended.textPrimary
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Playback Audio Mixer",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = extended.textPrimary
                            )

                            val dualTracks = state.audioTrackCount >= 2
                            AudioMixerTrackRow(
                                icon = Icons.AutoMirrored.Outlined.VolumeUp,
                                label = if (dualTracks) "Track 1 • Internal Audio" else "Master Audio Track",
                                volume = state.internalVolume,
                                muted = state.internalMuted,
                                onVolumeChange = viewModel::setInternalVolume,
                                onToggleMute = viewModel::toggleInternalMute
                            )

                            if (dualTracks) {
                                AudioMixerTrackRow(
                                    icon = Icons.Outlined.Mic,
                                    label = "Track 2 • Microphone Commentary",
                                    volume = state.micVolume,
                                    muted = state.micMuted,
                                    onVolumeChange = viewModel::setMicVolume,
                                    onToggleMute = viewModel::toggleMicMute
                                )
                            } else {
                                Text(
                                    text = "Tip: Record with Dual-Track mode enabled in Settings to mix system and voice tracks independently during playback.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.textSecondary
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioMixerTrackRow(
    icon: ImageVector,
    label: String,
    volume: Float,
    muted: Boolean,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    val extended = LocalCapturaColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = extended.textSecondary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = if (muted) {
                        Icons.AutoMirrored.Outlined.VolumeOff
                    } else {
                        Icons.AutoMirrored.Outlined.VolumeUp
                    },
                    contentDescription = if (muted) "Unmute" else "Mute",
                    tint = if (muted) extended.recordRed else extended.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            BrandSwitch(checked = !muted, onCheckedChange = { onToggleMute() })
        }
        BrandSlider(
            value = if (muted) 0f else volume,
            onValueChange = onVolumeChange,
            enabled = !muted,
            valueRange = 0f..1f
        )
    }
}

private fun formatPlayerTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
