package com.brand.screenrec.ui.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.brand.screenrec.R
import com.brand.screenrec.settings.AccentPreset
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandLogoMark
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.BrandProgressBar
import com.brand.screenrec.ui.theme.BrandSectionHeader
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric
import kotlinx.coroutines.launch

private data class OnboardingPageSpec(
    val badge: String,
    val titleRes: Int,
    val bodyRes: Int
)

private val onboardingPages = listOf(
    OnboardingPageSpec(
        badge = "WELCOME • PRO EDITION",
        titleRes = R.string.onboarding_welcome_title,
        bodyRes = R.string.onboarding_welcome_body
    ),
    OnboardingPageSpec(
        badge = "01 / 4K 120 FPS ENGINE",
        titleRes = R.string.onboarding_page1_title,
        bodyRes = R.string.onboarding_page1_body
    ),
    OnboardingPageSpec(
        badge = "02 / DUAL AUDIO & WATERMARK",
        titleRes = R.string.onboarding_page2_title,
        bodyRes = R.string.onboarding_page2_body
    ),
    OnboardingPageSpec(
        badge = "03 / STUDIO THEMES & CONTROLS",
        titleRes = R.string.onboarding_page3_title,
        bodyRes = R.string.onboarding_page3_body
    )
)

@Composable
fun OnboardingScreen(
    onFinishOnboarding: () -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { onboardingPages.size })
    val scope = rememberCoroutineScope()
    val extended = LocalCapturaColors.current
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(extended.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("onboarding_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandLogoMark(size = 34.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = extended.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.tagline),
                            style = MaterialTheme.typography.labelSmall,
                            color = extended.textSecondary
                        )
                    }
                }
                BrandOutlinedButton(
                    text = stringResource(R.string.onboarding_skip),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onFinishOnboarding()
                    },
                    modifier = Modifier.testTag("onboarding_skip_button")
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { pageIndex ->
                val spec = onboardingPages[pageIndex]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    when (pageIndex) {
                        0 -> WelcomeThankYouVisual()
                        1 -> StudioEngineVisual()
                        2 -> ProAudioMixerVisual()
                        else -> ThemeAndOverlayVisual()
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    BrandSectionHeader(
                        title = spec.badge,
                        modifier = Modifier.widthIn(max = 260.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(spec.titleRes),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.textPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(spec.bodyRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = extended.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 16.dp)
            ) {
                repeat(onboardingPages.size) { index ->
                    val isSelected = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (isSelected) 28.dp else 8.dp,
                        label = "dot_width"
                    )
                    val color by animateColorAsState(
                        targetValue = if (isSelected) extended.gradientStart else extended.cardBorder,
                        label = "dot_color"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }

            val isLastPage = pagerState.currentPage == onboardingPages.lastIndex
            BrandButton(
                text = stringResource(
                    if (isLastPage) R.string.onboarding_get_started else R.string.onboarding_next
                ),
                icon = Icons.AutoMirrored.Outlined.ArrowForward,
                onClick = {
                    if (isLastPage) {
                        onFinishOnboarding()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_next_button")
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun WelcomeThankYouVisual() {
    val extended = LocalCapturaColors.current
    BrandCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(248.dp),
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandChip(
                    label = "PRO TOOLS UNLOCKED",
                    selected = true,
                    onClick = {}
                )
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(extended.surface)
                        .border(1.dp, extended.cardBorder, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = extended.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "ON-DEVICE",
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.success
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(extended.surface)
                    .border(1.dp, extended.cardBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = null,
                    tint = extended.gradientStart,
                    modifier = Modifier.size(36.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TrustMiniItem("No Ads")
                TrustMiniItem("No Subscriptions")
                TrustMiniItem("No Tracking")
            }
        }
    }
}

@Composable
private fun TrustMiniItem(text: String) {
    val extended = LocalCapturaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = extended.success,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = extended.textPrimary
        )
    }
}

@Composable
private fun StudioEngineVisual() {
    val extended = LocalCapturaColors.current
    BrandCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(248.dp),
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandSectionHeader(title = "HARDWARE ENCODER ENGINE")

            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(extended.surface)
                    .border(2.dp, extended.primaryGradient, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.FiberManualRecord,
                    contentDescription = null,
                    tint = extended.gradientStart,
                    modifier = Modifier.size(36.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrandChip(label = "4K UHD", selected = false, onClick = {})
                BrandChip(label = "120 FPS", selected = false, onClick = {})
                BrandChip(label = "H.264 / HEVC", selected = false, onClick = {})
            }
        }
    }
}

@Composable
private fun ProAudioMixerVisual() {
    val extended = LocalCapturaColors.current
    BrandCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(248.dp),
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = extended.gradientStart,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "INTERNAL + MIC MIXER",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.textPrimary
                    )
                }
                Text(
                    text = "48 kHz STEREO",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.textSecondary
                )
            }

            val bars = listOf(0.45f, 0.85f, 0.65f, 0.95f, 0.55f, 0.78f, 0.40f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Bottom
            ) {
                bars.forEachIndexed { idx, fraction ->
                    val barColor = if (idx % 2 == 0) extended.gradientStart else extended.success
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height((68f * fraction).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(barColor)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioChannelRow(
                    icon = Icons.Outlined.GraphicEq,
                    label = "INTERNAL AUDIO",
                    level = 0.85f,
                    color = extended.gradientStart
                )
                AudioChannelRow(
                    icon = Icons.Outlined.Mic,
                    label = "VOICE MIC",
                    level = 0.68f,
                    color = extended.success
                )
            }
        }
    }
}

@Composable
private fun ThemeAndOverlayVisual() {
    val extended = LocalCapturaColors.current
    BrandCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(248.dp),
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = extended.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "CONTROLS, ICONS & THEME",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(extended.surface)
                        .border(1.dp, extended.cardBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = null,
                        tint = extended.gradientStart,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .background(extended.surface)
                    .border(1.dp, extended.cardBorder, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(extended.recordRed)
                )
                Text(
                    text = "04:18",
                    style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.textPrimary
                )
                Icon(Icons.Outlined.Pause, null, tint = extended.textSecondary, modifier = Modifier.size(20.dp))
                Icon(Icons.Outlined.Screenshot, null, tint = extended.textSecondary, modifier = Modifier.size(20.dp))
                Icon(Icons.Outlined.Stop, null, tint = extended.recordRed, modifier = Modifier.size(20.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
            ) {
                AccentPreset.entries.filter { it != AccentPreset.CUSTOM }.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(preset.color)
                            .border(1.dp, extended.cardBorder, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioChannelRow(
    icon: ImageVector,
    label: String,
    level: Float,
    color: Color
) {
    val extended = LocalCapturaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = extended.textSecondary,
            modifier = Modifier.width(114.dp)
        )
        BrandProgressBar(
            progress = level,
            modifier = Modifier.weight(1f)
        )
    }
}
