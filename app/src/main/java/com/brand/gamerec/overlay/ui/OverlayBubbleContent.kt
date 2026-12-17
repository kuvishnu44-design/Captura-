package com.brand.gamerec.overlay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brand.gamerec.overlay.model.OverlayAction
import com.brand.gamerec.overlay.model.OverlayConfig
import com.brand.gamerec.overlay.model.OverlayExpandDirection
import com.brand.gamerec.overlay.model.OverlayHandedness
import com.brand.gamerec.overlay.model.OverlayIconStyle
import com.brand.gamerec.overlay.model.OverlayTimerStyle
import com.brand.gamerec.recorder.controller.RecorderState
import com.brand.gamerec.ui.theme.JetBrainsMonoFamily
import com.brand.gamerec.ui.theme.RecordLiveRed
import com.brand.gamerec.ui.theme.WarningAmber
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders the floating bubble + optional live timer + expandable quick-action menu.
 * Shared identically between the WindowManager overlay service and the in-app Customization Live Preview.
 */
@Composable
fun OverlayBubbleHud(
    config: OverlayConfig,
    recorderState: RecorderState,
    expanded: Boolean,
    isIdleDocked: Boolean,
    isAnchoredRight: Boolean,
    themeAccentColor: Color,
    onToggleExpanded: () -> Unit,
    onActionClick: (OverlayAction) -> Unit,
    modifier: Modifier = Modifier,
    enableDrag: Boolean = false,
    onDragStart: () -> Unit = {},
    onDragDelta: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {}
) {
    val accent = config.customAccentHex?.let { Color(it) } ?: themeAccentColor
    val isRecording = recorderState is RecorderState.Recording
    val isPaused = recorderState is RecorderState.Paused
    val isCountdown = recorderState is RecorderState.Countdown

    val bubbleSize = config.bubbleSizeDp.dp
    val targetAlpha = when {
        expanded -> config.opacity.coerceAtLeast(0.85f)
        isIdleDocked && config.idleAutoHideEnabled -> (config.opacity * 0.42f).coerceIn(0.22f, 0.50f)
        else -> config.opacity
    }
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(260),
        label = "hud_alpha"
    )

    val dockShiftDp by animateDpAsState(
        targetValue = if (!expanded && isIdleDocked && config.idleAutoHideEnabled) {
            if (isAnchoredRight) (config.bubbleSizeDp * 0.28f).dp else -(config.bubbleSizeDp * 0.28f).dp
        } else {
            0.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "hud_dock_shift"
    )

    val bubbleShape: Shape = when (config.iconStyle) {
        OverlayIconStyle.NEON_RING -> CircleShape
        OverlayIconStyle.TACTICAL_HEX -> CutCornerShape(14.dp)
        OverlayIconStyle.MINIMAL_DOT -> RoundedCornerShape(18.dp)
    }

    val statusColor = when {
        isRecording -> RecordLiveRed
        isPaused -> WarningAmber
        else -> accent
    }

    val elapsedText = when (recorderState) {
        is RecorderState.Recording -> formatOverlayElapsed(recorderState.elapsedMs)
        is RecorderState.Paused -> formatOverlayElapsed(recorderState.elapsedMs)
        is RecorderState.Countdown -> "${recorderState.secondsRemaining}s"
        else -> "00:00"
    }

    val showTimer = config.timerStyle != OverlayTimerStyle.HIDDEN &&
        (isRecording || isPaused || isCountdown || !enableDrag)

    val actions = config.activeOrderedButtons
    val expandLeft = when (config.expandDirection) {
        OverlayExpandDirection.RADIAL -> isAnchoredRight
        OverlayExpandDirection.HORIZONTAL -> isAnchoredRight
        OverlayExpandDirection.VERTICAL -> config.handedness == OverlayHandedness.RIGHT
    }

    // Main layout container keeps bubble anchored cleanly while expanding inward
    Box(
        modifier = modifier
            .alpha(animatedAlpha)
            .offset(x = dockShiftDp),
        contentAlignment = if (expandLeft) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        when (config.expandDirection) {
            OverlayExpandDirection.RADIAL -> {
                RadialHudLayout(
                    bubbleSize = bubbleSize,
                    bubbleShape = bubbleShape,
                    config = config,
                    accent = accent,
                    statusColor = statusColor,
                    recorderState = recorderState,
                    expanded = expanded,
                    expandLeft = expandLeft,
                    showTimer = showTimer,
                    elapsedText = elapsedText,
                    actions = actions,
                    enableDrag = enableDrag,
                    onToggleExpanded = onToggleExpanded,
                    onActionClick = onActionClick,
                    onDragStart = onDragStart,
                    onDragDelta = onDragDelta,
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragCancel
                )
            }

            OverlayExpandDirection.HORIZONTAL -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (expandLeft) {
                        AnimatedVisibility(
                            visible = expanded && actions.isNotEmpty(),
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f),
                            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f)
                        ) {
                            LinearActionBar(
                                actions = actions,
                                recorderState = recorderState,
                                accent = accent,
                                vertical = false,
                                onActionClick = onActionClick
                            )
                        }
                    }

                    BubbleWithTimer(
                        bubbleSize = bubbleSize,
                        bubbleShape = bubbleShape,
                        config = config,
                        accent = accent,
                        statusColor = statusColor,
                        recorderState = recorderState,
                        showTimer = showTimer,
                        elapsedText = elapsedText,
                        enableDrag = enableDrag,
                        onToggleExpanded = onToggleExpanded,
                        onDragStart = onDragStart,
                        onDragDelta = onDragDelta,
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragCancel
                    )

                    if (!expandLeft) {
                        AnimatedVisibility(
                            visible = expanded && actions.isNotEmpty(),
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f),
                            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f)
                        ) {
                            LinearActionBar(
                                actions = actions,
                                recorderState = recorderState,
                                accent = accent,
                                vertical = false,
                                onActionClick = onActionClick
                            )
                        }
                    }
                }
            }

            OverlayExpandDirection.VERTICAL -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BubbleWithTimer(
                        bubbleSize = bubbleSize,
                        bubbleShape = bubbleShape,
                        config = config,
                        accent = accent,
                        statusColor = statusColor,
                        recorderState = recorderState,
                        showTimer = showTimer,
                        elapsedText = elapsedText,
                        enableDrag = enableDrag,
                        onToggleExpanded = onToggleExpanded,
                        onDragStart = onDragStart,
                        onDragDelta = onDragDelta,
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragCancel
                    )

                    AnimatedVisibility(
                        visible = expanded && actions.isNotEmpty(),
                        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f),
                        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f)
                    ) {
                        LinearActionBar(
                            actions = actions,
                            recorderState = recorderState,
                            accent = accent,
                            vertical = true,
                            onActionClick = onActionClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadialHudLayout(
    bubbleSize: Dp,
    bubbleShape: Shape,
    config: OverlayConfig,
    accent: Color,
    statusColor: Color,
    recorderState: RecorderState,
    expanded: Boolean,
    expandLeft: Boolean,
    showTimer: Boolean,
    elapsedText: String,
    actions: List<OverlayAction>,
    enableDrag: Boolean,
    onToggleExpanded: () -> Unit,
    onActionClick: (OverlayAction) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val radiusDp = (config.bubbleSizeDp * 0.85f + 46f).coerceIn(82f, 114f)
    val arcButtonSize = 44.dp
    val containerWidth = if (expanded) (config.bubbleSizeDp + radiusDp + 34f).dp else (config.bubbleSizeDp + 16f).dp
    val containerHeight = if (expanded) (radiusDp * 2f + 48f).dp else (config.bubbleSizeDp + if (showTimer) 28f else 6f).dp

    Box(
        modifier = Modifier.size(width = containerWidth, height = containerHeight),
        contentAlignment = if (expandLeft) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        if (expanded && actions.isNotEmpty()) {
            val count = actions.size
            val startDeg = if (expandLeft) 115.0 else -65.0
            val endDeg = if (expandLeft) 245.0 else 65.0

            actions.forEachIndexed { index, action ->
                val fraction = if (count <= 1) 0.5 else index.toDouble() / (count - 1).toDouble()
                val angleRad = Math.toRadians(startDeg + (endDeg - startDeg) * fraction)
                val offsetX = (cos(angleRad) * radiusDp).dp
                val offsetY = (sin(angleRad) * radiusDp).dp

                Box(
                    modifier = Modifier
                        .align(if (expandLeft) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(
                            end = if (expandLeft) (bubbleSize - arcButtonSize) / 2 else 0.dp,
                            start = if (!expandLeft) (bubbleSize - arcButtonSize) / 2 else 0.dp
                        )
                        .offset(x = offsetX, y = offsetY)
                ) {
                    OverlayActionChip(
                        action = action,
                        recorderState = recorderState,
                        accent = accent,
                        size = arcButtonSize,
                        onClick = { onActionClick(action) }
                    )
                }
            }
        }

        BubbleWithTimer(
            bubbleSize = bubbleSize,
            bubbleShape = bubbleShape,
            config = config,
            accent = accent,
            statusColor = statusColor,
            recorderState = recorderState,
            showTimer = showTimer,
            elapsedText = elapsedText,
            enableDrag = enableDrag,
            onToggleExpanded = onToggleExpanded,
            onDragStart = onDragStart,
            onDragDelta = onDragDelta,
            onDragEnd = onDragEnd,
            onDragCancel = onDragCancel
        )
    }
}

@Composable
private fun LinearActionBar(
    actions: List<OverlayAction>,
    recorderState: RecorderState,
    accent: Color,
    vertical: Boolean,
    onActionClick: (OverlayAction) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xEA0C1220),
        shadowElevation = 6.dp,
        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
    ) {
        if (vertical) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                actions.forEach { action ->
                    OverlayActionChip(
                        action = action,
                        recorderState = recorderState,
                        accent = accent,
                        size = 42.dp,
                        onClick = { onActionClick(action) }
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions.forEach { action ->
                    OverlayActionChip(
                        action = action,
                        recorderState = recorderState,
                        accent = accent,
                        size = 42.dp,
                        onClick = { onActionClick(action) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BubbleWithTimer(
    bubbleSize: Dp,
    bubbleShape: Shape,
    config: OverlayConfig,
    accent: Color,
    statusColor: Color,
    recorderState: RecorderState,
    showTimer: Boolean,
    elapsedText: String,
    enableDrag: Boolean,
    onToggleExpanded: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val isRecording = recorderState is RecorderState.Recording
    val isPaused = recorderState is RecorderState.Paused

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val gestureMod = if (enableDrag) {
            Modifier.pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragCancel() }
                )
            }
        } else {
            Modifier
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(bubbleSize)
                .then(gestureMod)
                .clip(bubbleShape)
                .background(
                    when (config.iconStyle) {
                        OverlayIconStyle.MINIMAL_DOT -> Color(0xCC0D1322)
                        else -> Color(0xEE0B101D)
                    }
                )
                .background(
                    Brush.radialGradient(
                        listOf(
                            statusColor.copy(alpha = 0.24f),
                            Color.Transparent
                        )
                    )
                )
                .border(
                    width = when (config.iconStyle) {
                        OverlayIconStyle.NEON_RING -> 2.dp
                        OverlayIconStyle.TACTICAL_HEX -> 1.8.dp
                        OverlayIconStyle.MINIMAL_DOT -> 1.dp
                    },
                    color = statusColor.copy(alpha = 0.85f),
                    shape = bubbleShape
                )
                .clickable(onClick = onToggleExpanded)
                .testTag("overlay_bubble_button")
        ) {
            when (config.iconStyle) {
                OverlayIconStyle.NEON_RING -> {
                    Box(
                        modifier = Modifier
                            .size(bubbleSize * 0.72f)
                            .border(1.dp, accent.copy(alpha = 0.45f), bubbleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        BubbleCoreGlyph(
                            isRecording = isRecording,
                            isPaused = isPaused,
                            recorderState = recorderState,
                            statusColor = statusColor,
                            bubbleSize = bubbleSize
                        )
                    }
                }

                OverlayIconStyle.TACTICAL_HEX -> {
                    BubbleCoreGlyph(
                        isRecording = isRecording,
                        isPaused = isPaused,
                        recorderState = recorderState,
                        statusColor = statusColor,
                        bubbleSize = bubbleSize
                    )
                }

                OverlayIconStyle.MINIMAL_DOT -> {
                    Box(
                        modifier = Modifier
                            .size(bubbleSize * 0.34f)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                }
            }
        }

        if (showTimer) {
            Spacer(modifier = Modifier.height(4.dp))
            when (config.timerStyle) {
                OverlayTimerStyle.PILL -> {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xE60B101D),
                        modifier = Modifier.border(
                            1.dp,
                            statusColor.copy(alpha = 0.55f),
                            CircleShape
                        )
                    ) {
                        Text(
                            text = elapsedText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                OverlayTimerStyle.TEXT_ONLY -> {
                    Text(
                        text = elapsedText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = statusColor
                    )
                }

                OverlayTimerStyle.HIDDEN -> Unit
            }
        }
    }
}

@Composable
private fun BubbleCoreGlyph(
    isRecording: Boolean,
    isPaused: Boolean,
    recorderState: RecorderState,
    statusColor: Color,
    bubbleSize: Dp
) {
    when {
        recorderState is RecorderState.Countdown -> {
            Text(
                text = "${recorderState.secondsRemaining}",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = statusColor
            )
        }

        isRecording -> {
            Box(
                modifier = Modifier
                    .size(bubbleSize * 0.30f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(RecordLiveRed)
            )
        }

        isPaused -> {
            Icon(
                imageVector = Icons.Filled.Pause,
                contentDescription = "Paused",
                tint = WarningAmber,
                modifier = Modifier.size(bubbleSize * 0.44f)
            )
        }

        else -> {
            Icon(
                imageVector = Icons.Filled.FiberManualRecord,
                contentDescription = "Captura HUD",
                tint = statusColor,
                modifier = Modifier.size(bubbleSize * 0.42f)
            )
        }
    }
}

@Composable
private fun OverlayActionChip(
    action: OverlayAction,
    recorderState: RecorderState,
    accent: Color,
    size: Dp,
    onClick: () -> Unit
) {
    val isActiveSession = recorderState is RecorderState.Recording ||
        recorderState is RecorderState.Paused ||
        recorderState is RecorderState.Countdown
    val isPaused = recorderState is RecorderState.Paused

    val (icon: ImageVector, tint: Color, label: String) = when (action) {
        OverlayAction.RECORD_STOP -> if (isActiveSession) {
            Triple(Icons.Filled.Stop, RecordLiveRed, "Stop recording")
        } else {
            Triple(Icons.Filled.FiberManualRecord, accent, "Start recording")
        }

        OverlayAction.PAUSE_RESUME -> if (isPaused) {
            Triple(Icons.Filled.PlayArrow, accent, "Resume recording")
        } else {
            Triple(Icons.Filled.Pause, WarningAmber, "Pause recording")
        }

        OverlayAction.SCREENSHOT -> Triple(Icons.Filled.CameraAlt, Color(0xFFE2E8F0), "Screenshot")
        OverlayAction.SETTINGS -> Triple(Icons.Filled.Settings, Color(0xFFE2E8F0), "Overlay settings")
        OverlayAction.HIDE -> Triple(Icons.Filled.VisibilityOff, Color(0xFF94A3B8), "Hide bubble")
    }

    val enabled = when (action) {
        OverlayAction.PAUSE_RESUME -> recorderState is RecorderState.Recording || recorderState is RecorderState.Paused
        else -> true
    }

    Surface(
        onClick = { if (enabled) onClick() },
        shape = CircleShape,
        color = Color(0xEE131C30),
        shadowElevation = 4.dp,
        modifier = Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.42f)
            .border(1.dp, tint.copy(alpha = 0.55f), CircleShape)
            .testTag("overlay_action_${action.name.lowercase()}")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun OverlayCloseZoneTarget(
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (isHighlighted) 1.18f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "close_zone_scale"
    )
    val bgColor = if (isHighlighted) Color(0xEEFF3B5C) else Color(0xD9101626)
    val borderColor = if (isHighlighted) Color.White else Color(0xFFFF3B5C)
    val contentColor = if (isHighlighted) Color.White else Color(0xFFFF3B5C)

    Surface(
        shape = CircleShape,
        color = bgColor,
        shadowElevation = 8.dp,
        modifier = modifier
            .scale(scale)
            .size(64.dp)
            .border(2.dp, borderColor, CircleShape)
            .testTag("overlay_drag_close_zone")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Drop here to close floating HUD",
                tint = contentColor,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

private fun formatOverlayElapsed(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
