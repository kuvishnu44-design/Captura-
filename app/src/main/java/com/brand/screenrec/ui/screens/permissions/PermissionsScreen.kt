package com.brand.screenrec.ui.screens.permissions

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.screenrec.R
import com.brand.screenrec.core.permissions.PermissionGrantStatus
import com.brand.screenrec.core.permissions.PermissionState
import com.brand.screenrec.core.permissions.PermissionStep
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.BrandTopBar
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric

@Composable
fun PermissionsScreen(
    fromSettings: Boolean,
    onFinishPermissions: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: PermissionViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val extended = LocalCapturaColors.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (fromSettings) {
        BackHandler { onNavigateBack() }
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val active = (uiState as? PermissionStepUiState.StepActive)?.step
        val permissionName = active?.manifestPermission ?: return@rememberLauncherForActivityResult
        val shouldShowRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, permissionName)
        } ?: false
        viewModel.onRuntimePermissionResult(
            permission = permissionName,
            isGranted = isGranted,
            shouldShowRationale = shouldShowRationale
        )
    }

    val stepText = when (val s = uiState) {
        is PermissionStepUiState.StepActive -> "${s.stepIndex + 1} / ${s.totalSteps}"
        is PermissionStepUiState.AllSet -> "${s.totalSteps} / ${s.totalSteps}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(extended.background)
            .testTag("permissions_screen")
    ) {
        BrandTopBar(
            title = stringResource(R.string.perm_header),
            onNavigateBack = if (fromSettings) onNavigateBack else null,
            actions = {
                Text(
                    text = stepText,
                    style = MaterialTheme.typography.labelLarge.asTabularNumeric(),
                    color = extended.textSecondary,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val totalDots = when (val s = uiState) {
                is PermissionStepUiState.StepActive -> s.totalSteps + 1
                is PermissionStepUiState.AllSet -> s.totalSteps + 1
            }
            val activeDot = when (val s = uiState) {
                is PermissionStepUiState.StepActive -> s.stepIndex
                is PermissionStepUiState.AllSet -> s.totalSteps
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                repeat(totalDots) { idx ->
                    val isSelected = idx == activeDot
                    val isPassed = idx < activeDot
                    val width by animateDpAsState(
                        targetValue = if (isSelected) 28.dp else 8.dp,
                        label = "perm_dot_w"
                    )
                    val color = when {
                        isSelected -> extended.gradientStart
                        isPassed -> extended.gradientStart.copy(alpha = 0.55f)
                        else -> extended.cardBorder
                    }
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }

            AnimatedContent(
                targetState = uiState,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                modifier = Modifier.weight(1f),
                label = "permission_step_anim"
            ) { state ->
                when (state) {
                    is PermissionStepUiState.StepActive -> {
                        PermissionStepCard(
                            step = state.step,
                            status = state.status,
                            onAllowClick = {
                                when (state.step) {
                                    PermissionStep.RECORD_AUDIO,
                                    PermissionStep.POST_NOTIFICATIONS,
                                    PermissionStep.CAMERA -> {
                                        if (state.status == PermissionGrantStatus.PermanentlyDenied) {
                                            context.startActivity(
                                                viewModel.permissionManager.createAppSettingsIntent()
                                            )
                                        } else {
                                            state.step.manifestPermission?.let {
                                                runtimeLauncher.launch(it)
                                            }
                                        }
                                    }

                                    PermissionStep.SYSTEM_ALERT_WINDOW -> {
                                        context.startActivity(
                                            viewModel.permissionManager.createOverlaySettingsIntent()
                                        )
                                    }

                                    PermissionStep.BATTERY_OPTIMIZATION -> {
                                        context.startActivity(
                                            viewModel.permissionManager.createBatteryOptimizationIntent()
                                        )
                                    }
                                }
                            },
                            onSkipClick = { viewModel.skipStep(state.step) },
                            onContinueIfGranted = { viewModel.advanceToNextStep() }
                        )
                    }

                    is PermissionStepUiState.AllSet -> {
                        AllSetCard(
                            permissionState = state.permissionState,
                            onEnterStudio = {
                                viewModel.completePermissionsSetup()
                                if (fromSettings) {
                                    onNavigateBack()
                                } else {
                                    onFinishPermissions()
                                }
                            },
                            onReviewRevoked = {
                                viewModel.jumpToFirstPendingStep()
                            }
                        )
                    }
                }
            }

            BrandCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.let { WindowInsets(0, 0, 0, 0) }),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = extended.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.perm_projection_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PermissionStepCard(
    step: PermissionStep,
    status: PermissionGrantStatus,
    onAllowClick: () -> Unit,
    onSkipClick: () -> Unit,
    onContinueIfGranted: () -> Unit
) {
    val extended = LocalCapturaColors.current

    val (icon, titleRes, reasonRes) = when (step) {
        PermissionStep.RECORD_AUDIO -> Triple(
            Icons.Outlined.Mic,
            R.string.perm_audio_title,
            R.string.perm_audio_reason
        )
        PermissionStep.POST_NOTIFICATIONS -> Triple(
            Icons.Outlined.NotificationsActive,
            R.string.perm_notif_title,
            R.string.perm_notif_reason
        )
        PermissionStep.SYSTEM_ALERT_WINDOW -> Triple(
            Icons.Outlined.Layers,
            R.string.perm_overlay_title,
            R.string.perm_overlay_reason
        )
        PermissionStep.CAMERA -> Triple(
            Icons.Outlined.Videocam,
            R.string.perm_camera_title,
            R.string.perm_camera_reason
        )
        PermissionStep.BATTERY_OPTIMIZATION -> Triple(
            Icons.Outlined.BatteryChargingFull,
            R.string.perm_battery_title,
            R.string.perm_battery_reason
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (status == PermissionGrantStatus.Granted) extended.success else null,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BrandChip(
                    label = stringResource(
                        when {
                            status == PermissionGrantStatus.Granted -> R.string.perm_granted_badge
                            step.isOptional -> R.string.perm_optional_badge
                            else -> R.string.perm_required_badge
                        }
                    ),
                    selected = status == PermissionGrantStatus.Granted,
                    onClick = {}
                )

                Spacer(modifier = Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(extended.surface)
                        .border(1.dp, extended.cardBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(titleRes),
                        tint = if (status == PermissionGrantStatus.Granted) extended.success else extended.gradientStart,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(reasonRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.textSecondary,
                    textAlign = TextAlign.Center
                )

                if (status == PermissionGrantStatus.PermanentlyDenied) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Permission was previously denied. Enable it in App Settings to continue.",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.recordRed,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (status == PermissionGrantStatus.Granted) {
                    BrandButton(
                        text = stringResource(R.string.perm_continue),
                        onClick = onContinueIfGranted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("perm_continue_button_${step.name.lowercase()}")
                    )
                } else {
                    BrandButton(
                        text = stringResource(
                            if (status == PermissionGrantStatus.PermanentlyDenied ||
                                step == PermissionStep.SYSTEM_ALERT_WINDOW
                            ) {
                                R.string.perm_open_settings
                            } else {
                                R.string.perm_allow
                            }
                        ),
                        onClick = onAllowClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("perm_allow_button_${step.name.lowercase()}")
                    )

                    if (step.isOptional) {
                        Spacer(modifier = Modifier.height(8.dp))
                        BrandOutlinedButton(
                            text = stringResource(R.string.perm_skip),
                            onClick = onSkipClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("perm_skip_button_${step.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllSetCard(
    permissionState: PermissionState,
    onEnterStudio: () -> Unit,
    onReviewRevoked: () -> Unit
) {
    val extended = LocalCapturaColors.current
    val ready = permissionState.allRequiredGranted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (ready) extended.success else extended.recordRed,
            contentPadding = PaddingValues(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(extended.surface)
                        .border(1.dp, extended.cardBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (ready) Icons.Outlined.Verified else Icons.Outlined.Security,
                        contentDescription = null,
                        tint = if (ready) extended.success else extended.recordRed,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.perm_all_set_title),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.perm_all_set_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = extended.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PermissionSummaryRow("Audio Capture", permissionState.recordAudio)
                    if (permissionState.postNotifications != PermissionGrantStatus.NotRequired) {
                        PermissionSummaryRow("Recording Controls", permissionState.postNotifications)
                    }
                    PermissionSummaryRow("Facecam (Optional)", permissionState.camera)
                    PermissionSummaryRow("Battery Unrestricted (Optional)", permissionState.batteryOptimization)
                    if (permissionState.isNoOverlayMode) {
                        PermissionSummaryRow(
                            label = "Controls Mode",
                            status = PermissionGrantStatus.Granted,
                            customActiveText = "No-Overlay Mode"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (ready) {
                    BrandButton(
                        text = stringResource(R.string.perm_enter_studio),
                        onClick = onEnterStudio,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("permissions_enter_studio_button")
                    )
                } else {
                    BrandOutlinedButton(
                        text = "Grant Required Permissions",
                        onClick = onReviewRevoked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("permissions_review_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionSummaryRow(
    label: String,
    status: PermissionGrantStatus,
    customActiveText: String? = null
) {
    val extended = LocalCapturaColors.current
    val isGranted = status == PermissionGrantStatus.Granted
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = extended.textPrimary
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = if (isGranted) extended.success else extended.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = customActiveText ?: if (isGranted) "Active" else "Skipped",
                style = MaterialTheme.typography.labelMedium,
                color = if (isGranted) extended.success else extended.textSecondary
            )
        }
    }
}
