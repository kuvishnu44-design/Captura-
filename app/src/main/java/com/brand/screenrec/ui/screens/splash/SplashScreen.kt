package com.brand.screenrec.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brand.screenrec.R
import com.brand.screenrec.ui.theme.AmoledBackground
import com.brand.screenrec.ui.theme.BrandLogoMark
import com.brand.screenrec.ui.theme.BrandProgressBar
import com.brand.screenrec.ui.theme.LocalCapturaColors
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onboardingDone: Boolean?,
    permissionsSetupDone: Boolean?,
    allRequiredPermissionsGranted: Boolean,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onNavigateToHome: () -> Unit
) {
    val fadeAlpha = remember { Animatable(0f) }
    val extended = LocalCapturaColors.current

    LaunchedEffect(Unit) {
        fadeAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(onboardingDone, permissionsSetupDone, allRequiredPermissionsGranted) {
        if (onboardingDone != null && permissionsSetupDone != null) {
            delay(1350L)
            when {
                !onboardingDone -> onNavigateToOnboarding()
                !permissionsSetupDone || !allRequiredPermissionsGranted -> onNavigateToPermissions()
                else -> onNavigateToHome()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBackground)
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .alpha(fadeAlpha.value)
                .padding(horizontal = 32.dp)
        ) {
            BrandLogoMark(size = 96.dp)

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.app_name).uppercase(),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 5.sp
                ),
                color = extended.textPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.2.sp
                ),
                color = extended.gradientStart
            )

            Spacer(modifier = Modifier.height(40.dp))

            BrandProgressBar(
                progress = fadeAlpha.value.coerceIn(0.15f, 1f),
                modifier = Modifier.width(180.dp)
            )
        }
    }
}
