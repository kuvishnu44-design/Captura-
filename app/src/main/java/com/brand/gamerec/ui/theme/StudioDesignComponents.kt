package com.brand.gamerec.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.brand.gamerec.R
import com.brand.gamerec.settings.ThemeConfig

/**
 * Animated ambient cyber studio backdrop featuring shifting primary/secondary radial auras
 * and a crisp low-opacity tactical grid behind screens.
 */
@Composable
fun AnimatedStudioBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val extended = LocalCapturaColors.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = extended.secondaryAccent
    val bgColor = MaterialTheme.colorScheme.background

    val infinite = rememberInfiniteTransition(label = "studio_bg")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(8_500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bg_drift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val aura1Center = Offset(w * (0.2f + 0.55f * drift), h * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = if (extended.isDark) 0.16f else 0.10f),
                        Color.Transparent
                    ),
                    center = aura1Center,
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = aura1Center
            )

            val aura2Center = Offset(w * (0.85f - 0.5f * drift), h * 0.82f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondary.copy(alpha = if (extended.isDark) 0.13f else 0.08f),
                        Color.Transparent
                    ),
                    center = aura2Center,
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = aura2Center
            )

            val gridStep = 48.dp.toPx()
            val gridColor = primary.copy(alpha = if (extended.isDark) 0.038f else 0.028f)
            var x = 0f
            while (x < w) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                x += gridStep
            }
            var y = 0f
            while (y < h) {
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                y += gridStep
            }
        }
        content()
    }
}

/**
 * Glassmorphism card container with dual-accent gradient border and translucent backing.
 */
@Composable
fun GlassSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    highlightBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val extended = LocalCapturaColors.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = extended.secondaryAccent
    val borderBrush = if (highlightBorder) {
        Brush.linearGradient(listOf(primary.copy(alpha = 0.85f), secondary.copy(alpha = 0.75f)))
    } else {
        Brush.linearGradient(
            listOf(
                primary.copy(alpha = if (extended.isDark) 0.30f else 0.20f),
                secondary.copy(alpha = if (extended.isDark) 0.18f else 0.14f)
            )
        )
    }

    Surface(
        shape = shape,
        color = extended.glassSurface,
        border = BorderStroke(if (highlightBorder) 1.5.dp else 1.dp, borderBrush),
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(content = content)
    }
}

/**
 * Animated dual-gradient hero record button with sweeping neon halo and pulsing outer rings.
 */
@Composable
fun AnimatedGradientRecordButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current
    val secondary = extended.secondaryAccent

    val transition = rememberInfiniteTransition(label = "hero_rec_btn")
    val outerPulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outer_pulse"
    )
    val outerAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outer_alpha"
    )
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_sweep"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(174.dp)
    ) {
        // Outer expanding pulsing wave
        Box(
            modifier = Modifier
                .size(164.dp)
                .scale(outerPulse)
                .alpha(outerAlpha)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(primary.copy(alpha = 0.36f), secondary.copy(alpha = 0.08f), Color.Transparent)
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(primary, secondary)),
                    shape = CircleShape
                )
        )

        // Rotating gradient halo ring
        Canvas(
            modifier = Modifier
                .size(144.dp)
                .rotate(sweepAngle)
        ) {
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(primary, secondary, Color.Transparent, primary)
                ),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        // Interactive dual-gradient record button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(124.dp)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(primary.copy(alpha = 0.42f), Color.Transparent)
                        ),
                        radius = size.minDimension * 0.65f
                    )
                }
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(primary, secondary))
                )
                .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onClick)
                .testTag("home_record_button")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.FiberManualRecord,
                    contentDescription = stringResource(R.string.home_tap_to_record),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "REC",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

/**
 * Live interactive Theme Preview banner shown in Settings -> Appearance so users see
 * the active preset/custom dual gradient, font family, and surface styling immediately.
 */
@Composable
fun LiveThemePreviewCard(
    themeConfig: ThemeConfig,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current
    val secondary = extended.secondaryAccent

    GlassSurfaceCard(
        highlightBorder = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_live_theme_preview")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            primary.copy(alpha = 0.16f),
                            secondary.copy(alpha = 0.12f)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE THEME PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${themeConfig.accentPreset.label} • ${themeConfig.themeMode.label}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Font: ${themeConfig.fontChoice.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(primary, secondary)))
                            .border(1.5.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FiberManualRecord,
                            contentDescription = "Theme gradient preview",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
