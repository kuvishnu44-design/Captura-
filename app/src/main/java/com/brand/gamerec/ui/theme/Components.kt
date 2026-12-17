package com.brand.gamerec.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.brand.gamerec.ui.navigation.TopLevelDestination

/**
 * Shared Captura UI kit — strictly enforces the design system:
 * - Surfaces: #07070D background, #0F0F18 surface, #161622 card, #262638 1dp border, #1E1E2E divider
 * - Gradient (#00E5FF -> #7C4DFF) ONLY on: record button, primary button, active slider track,
 *   selected chips, and active nav item
 * - Glow ONLY on the record button; all other surfaces are flat with a 1dp border
 * - Icons: Outlined set, 24dp, #9A9AB0 inactive, gradient active
 * - Spacing: 8dp grid, 20dp screen horizontal padding
 */

@Composable
fun BrandLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val extended = LocalCapturaColors.current
    val gradient = Brush.horizontalGradient(listOf(extended.gradientStart, extended.gradientEnd))

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (w * 0.11f).coerceAtLeast(2.4f)

        val bracketLen = w * 0.28f
        val pad = strokeW * 0.7f
        val r = w * 0.12f

        val tl = Path().apply {
            moveTo(pad, pad + bracketLen)
            lineTo(pad, pad + r)
            quadraticTo(pad, pad, pad + r, pad)
            lineTo(pad + bracketLen, pad)
        }
        drawPath(
            path = tl,
            brush = gradient,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val br = Path().apply {
            moveTo(w - pad - bracketLen, h - pad)
            lineTo(w - pad - r, h - pad)
            quadraticTo(w - pad, h - pad, w - pad, h - pad - r)
            lineTo(w - pad, h - pad - bracketLen)
        }
        drawPath(
            path = br,
            brush = gradient,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val cx = w * 0.50f
        val cy = h * 0.50f
        drawCircle(
            brush = gradient,
            radius = w * 0.27f,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW * 0.85f)
        )

        val playPath = Path().apply {
            moveTo(cx - w * 0.08f, cy - h * 0.12f)
            lineTo(cx + w * 0.14f, cy)
            lineTo(cx - w * 0.08f, cy + h * 0.12f)
            close()
        }
        drawPath(path = playPath, brush = gradient)
    }
}

@Composable
fun BrandCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val extended = LocalCapturaColors.current
    val cardBg = backgroundColor ?: extended.card
    val strokeColor = borderColor ?: extended.cardBorder

    val baseMod = modifier
        .clip(BrandCardShape)
        .background(cardBg, BrandCardShape)
        .border(width = 1.dp, color = strokeColor, shape = BrandCardShape)

    val interactiveMod = if (onClick != null) {
        baseMod.clickable(onClick = onClick)
    } else {
        baseMod
    }

    Column(
        modifier = interactiveMod.padding(contentPadding),
        content = content
    )
}

@Composable
fun BrandButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    destructive: Boolean = false
) {
    val extended = LocalCapturaColors.current
    val contentColor = when {
        !enabled -> extended.textDisabled
        destructive -> Color.White
        else -> Color(0xFF05060C)
    }

    val shape = BrandButtonShape
    val boxMod = modifier
        .heightIn(min = 48.dp)
        .clip(shape)
        .then(
            when {
                !enabled -> Modifier
                    .background(extended.card, shape)
                    .border(1.dp, extended.cardBorder, shape)
                destructive -> Modifier.background(extended.recordRed, shape)
                else -> Modifier.background(extended.primaryGradient, shape)
            }
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp)

    Row(
        modifier = boxMod,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BrandOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    borderColor: Color? = null,
    textColor: Color? = null
) {
    val extended = LocalCapturaColors.current
    val resolvedText = when {
        !enabled -> extended.textDisabled
        textColor != null -> textColor
        else -> extended.textPrimary
    }
    val resolvedBorder = when {
        !enabled -> extended.divider
        borderColor != null -> borderColor
        else -> extended.cardBorder
    }

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(BrandButtonShape)
            .background(extended.card, BrandButtonShape)
            .border(1.dp, resolvedBorder, BrandButtonShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedText,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            ),
            color = resolvedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BrandTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showLogoMark: Boolean = false,
    onNavigateBack: (() -> Unit)? = null,
    navigationIcon: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack,
    navigationContentDescription: String = "Back",
    actions: @Composable RowScope.() -> Unit = {}
) {
    val extended = LocalCapturaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(extended.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(
                    start = if (onNavigateBack != null) 8.dp else 20.dp,
                    end = 12.dp,
                    top = 8.dp,
                    bottom = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onNavigateBack != null) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("top_bar_back_button")
                ) {
                    Icon(
                        imageVector = navigationIcon,
                        contentDescription = navigationContentDescription,
                        tint = extended.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
            } else if (showLogoMark) {
                BrandLogoMark(size = 32.dp)
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = extended.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions
            )
        }

        BrandDivider()
    }
}

@Composable
fun BrandSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    label: String? = null,
    valueLabel: String? = null,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val extended = LocalCapturaColors.current
    val rangeSpan = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / rangeSpan).coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null || valueLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.textPrimary
                    )
                }
                if (valueLabel != null) {
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.gradientStart
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(extended.cardBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(
                            if (enabled) extended.primaryGradient
                            else Brush.horizontalGradient(listOf(extended.textDisabled, extended.textDisabled))
                        )
                )
            }

            Slider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                steps = steps,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = if (enabled) extended.gradientStart else extended.textDisabled,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                    disabledThumbColor = extended.textDisabled,
                    disabledActiveTrackColor = Color.Transparent,
                    disabledInactiveTrackColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun BrandChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    val extended = LocalCapturaColors.current
    val contentColor = when {
        !enabled -> extended.textDisabled
        selected -> Color(0xFF05060C)
        else -> extended.textSecondary
    }

    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 38.dp)
            .clip(BrandChipShape)
            .then(
                when {
                    selected && enabled -> Modifier.background(extended.primaryGradient, BrandChipShape)
                    selected && !enabled -> Modifier.background(extended.cardBorder, BrandChipShape)
                    else -> Modifier
                        .background(extended.card, BrandChipShape)
                        .border(1.dp, extended.cardBorder, BrandChipShape)
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.15.sp
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BrandSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val extended = LocalCapturaColors.current
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> extended.divider
            checked -> extended.gradientStart
            else -> extended.card
        },
        animationSpec = tween(180),
        label = "brand_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = tween(180),
        label = "brand_switch_thumb"
    )
    val borderColor = when {
        !enabled -> extended.divider
        checked -> extended.gradientStart
        else -> extended.cardBorder
    }
    val thumbColor = when {
        !enabled -> extended.textDisabled
        checked -> Color(0xFF05060C)
        else -> extended.textSecondary
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .width(50.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(thumbColor, CircleShape)
        )
    }
}

@Composable
fun BrandBottomBar(
    destinations: List<TopLevelDestination>,
    currentDestination: NavDestination?,
    onSelectDestination: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalCapturaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(extended.surface)
    ) {
        BrandDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { tab ->
                val selected = currentDestination?.hierarchy?.any {
                    it.hasRoute(tab.route::class)
                } == true

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectDestination(tab) }
                        )
                        .testTag(tab.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.55f)
                                .height(2.5.dp)
                                .background(extended.primaryGradient, CircleShape)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        BrandNavIcon(
                            icon = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            selected = selected,
                            gradient = extended.primaryGradient,
                            inactiveColor = extended.textSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(tab.labelRes).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.7.sp
                            ),
                            color = if (selected) extended.textPrimary else extended.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BrandNavigationRail(
    destinations: List<TopLevelDestination>,
    currentDestination: NavDestination?,
    onSelectDestination: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalCapturaColors.current
    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(80.dp)
                .fillMaxHeight()
                .background(extended.surface)
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrandLogoMark(size = 32.dp)
            Spacer(Modifier.height(8.dp))
            destinations.forEach { tab ->
                val selected = currentDestination?.hierarchy?.any {
                    it.hasRoute(tab.route::class)
                } == true
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clickable { onSelectDestination(tab) }
                        .testTag(tab.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(3.dp)
                                .height(32.dp)
                                .background(extended.primaryGradient, CircleShape)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BrandNavIcon(
                            icon = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            selected = selected,
                            gradient = extended.primaryGradient,
                            inactiveColor = extended.textSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(tab.labelRes).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp
                            ),
                            color = if (selected) extended.textPrimary else extended.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(extended.divider)
        )
    }
}

@Composable
private fun BrandNavIcon(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    gradient: Brush,
    inactiveColor: Color
) {
    if (selected) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(brush = gradient, blendMode = BlendMode.SrcIn)
                }
        )
    } else {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = inactiveColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * The ONLY element in the entire app with glow.
 * Renders a radial neon aura behind the signature gradient ring around the center record disc.
 */
@Composable
fun BrandRecordButton(
    isRecording: Boolean,
    isPaused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    enabled: Boolean = true,
    contentDescription: String = if (isRecording) "Stop Recording" else "Start Recording"
) {
    val extended = LocalCapturaColors.current
    val infinite = rememberInfiniteTransition(label = "brand_record_button")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "record_pulse"
    )

    val ringColors = if (isRecording) {
        listOf(extended.recordRed, Color(0xFFFF6B8B))
    } else {
        listOf(extended.gradientStart, extended.gradientEnd)
    }
    val glowPrimary = if (isRecording) extended.recordRed else extended.gradientStart
    val glowSecondary = if (isRecording) Color(0xFFFF6B8B) else extended.gradientEnd

    Box(
        modifier = modifier
            .size(size + 36.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .drawBehind {
                val radius = (this.size.minDimension * 0.5f) * (if (isRecording) pulse else 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowPrimary.copy(alpha = if (isRecording) 0.34f else 0.24f),
                            glowSecondary.copy(alpha = if (isRecording) 0.14f else 0.10f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(extended.surface, CircleShape)
                .border(
                    width = 3.5.dp,
                    brush = Brush.horizontalGradient(ringColors),
                    shape = CircleShape
                )
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(size - 20.dp)
                    .clip(CircleShape)
                    .background(
                        brush = if (isRecording) {
                            Brush.horizontalGradient(listOf(extended.recordRed, extended.recordRed))
                        } else {
                            extended.primaryGradient
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Outlined.Stop else Icons.Outlined.FiberManualRecord,
                    contentDescription = contentDescription,
                    tint = if (isRecording) Color.White else Color(0xFF05060C),
                    modifier = Modifier.size(if (isRecording) 34.dp else 32.dp)
                )
            }
        }
    }
}

@Composable
fun BrandSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null
) {
    val extended = LocalCapturaColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.5.sp
            ),
            color = extended.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing.uppercase(),
                style = MaterialTheme.typography.labelSmall.asTabularNumeric().copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.4.sp
                ),
                color = extended.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BrandDivider(
    modifier: Modifier = Modifier
) {
    val extended = LocalCapturaColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(extended.divider)
    )
}

@Composable
fun BrandTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailingClear: Boolean = false,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val extended = LocalCapturaColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = singleLine,
        isError = isError,
        label = label?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        placeholder = placeholder?.let {
            { Text(it, style = MaterialTheme.typography.bodyMedium, color = extended.textDisabled) }
        },
        leadingIcon = leadingIcon?.let { icon ->
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = extended.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        },
        trailingIcon = if (trailingClear && value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear",
                        tint = extended.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else null,
        shape = BrandButtonShape,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = extended.textPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = extended.textPrimary,
            unfocusedTextColor = extended.textPrimary,
            disabledTextColor = extended.textDisabled,
            focusedContainerColor = extended.card,
            unfocusedContainerColor = extended.card,
            disabledContainerColor = extended.surface,
            focusedBorderColor = extended.gradientStart,
            unfocusedBorderColor = extended.cardBorder,
            disabledBorderColor = extended.divider,
            errorBorderColor = extended.recordRed,
            cursorColor = extended.gradientStart,
            focusedLabelColor = extended.gradientStart,
            unfocusedLabelColor = extended.textSecondary
        ),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions
    )
}

@Composable
fun BrandProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val extended = LocalCapturaColors.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(extended.cardBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .fillMaxHeight()
                .background(extended.primaryGradient)
        )
    }
}

@Composable
fun BrandEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val extended = LocalCapturaColors.current
    BrandCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(extended.surface)
                        .border(1.dp, extended.cardBorder, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = extended.textSecondary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            } else {
                BrandLogoMark(size = 48.dp)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = extended.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = extended.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp)
            )
            if (!actionText.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(4.dp))
                BrandButton(
                    text = actionText,
                    onClick = onAction
                )
            }
        }
    }
}

@Composable
fun BrandLoadingView(
    message: String = "Saving…",
    modifier: Modifier = Modifier
) {
    val extended = LocalCapturaColors.current
    BrandCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                color = extended.gradientStart,
                trackColor = extended.cardBorder,
                strokeWidth = 3.dp,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = extended.textPrimary
            )
        }
    }
}
