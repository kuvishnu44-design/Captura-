package com.brand.gamerec.ui.screens.permissions

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.gamerec.R
import com.brand.gamerec.core.permissions.PermissionGrantStatus
import com.brand.gamerec.core.permissions.PermissionState
import com.brand.gamerec.core.permissions.PermissionStep
import com.brand.gamerec.ui.theme.LocalCapturaColors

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

    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("permissions_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (fromSettings) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("permissions_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.perm_header).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = primary
                    )
                }

                val stepText = when (val s = uiState) {
                    is PermissionStepUiState.StepActive -> "${s.stepIndex + 1} / ${s.totalSteps}"
                    is PermissionStepUiState.AllSet -> "${s.totalSteps} / ${s.totalSteps}"
                }
                Text(
                    text = stepText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Progress Dots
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
                modifier = Modifier.padding(vertical = 18.dp)
            ) {
                repeat(totalDots) { idx ->
                    val isSelected = idx == activeDot
                    val isPassed = idx < activeDot
                    val width by animateDpAsState(
                        targetValue = if (isSelected) 28.dp else 8.dp,
                        label = "perm_dot_w"
                    )
                    val color = when {
                        isSelected -> primary
                        isPassed -> primary.copy(alpha = 0.55f)
                        else -> MaterialTheme.colorScheme.outline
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

            // Step Content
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

            // MediaProjection runtime-only compliance note
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.medium
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.perm_projection_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current
    val transition = rememberInfiniteTransition(label = "perm_icon_pulse")
    val iconScale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "icon_scale"
    )

    val (icon, titleRes, reasonRes) = when (step) {
        PermissionStep.RECORD_AUDIO -> Triple(
            Icons.Filled.Mic,
            R.string.perm_audio_title,
            R.string.perm_audio_reason
        )
        PermissionStep.POST_NOTIFICATIONS -> Triple(
            Icons.Filled.NotificationsActive,
            R.string.perm_notif_title,
            R.string.perm_notif_reason
        )
        PermissionStep.SYSTEM_ALERT_WINDOW -> Triple(
            Icons.Filled.Layers,
            R.string.perm_overlay_title,
            R.string.perm_overlay_reason
        )
        PermissionStep.CAMERA -> Triple(
            Icons.Filled.Videocam,
            R.string.perm_camera_title,
            R.string.perm_camera_reason
        )
        PermissionStep.BATTERY_OPTIMIZATION -> Triple(
            Icons.Filled.BatteryChargingFull,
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
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(primary.copy(alpha = 0.55f), MaterialTheme.colorScheme.outlineVariant)
                    ),
                    shape = MaterialTheme.shapes.extraLarge
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (status == PermissionGrantStatus.Granted) {
                        extended.success.copy(alpha = 0.16f)
                    } else {
                        primary.copy(alpha = 0.14f)
                    }
                ) {
                    Text(
                        text = stringResource(
                            when {
                                status == PermissionGrantStatus.Granted -> R.string.perm_granted_badge
                                step.isOptional -> R.string.perm_optional_badge
                                else -> R.string.perm_required_badge
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == PermissionGrantStatus.Granted) extended.success else primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .scale(iconScale)
                        .clip(CircleShape)
                        .background(primary.copy(alpha = 0.14f))
                        .border(1.5.dp, primary.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(titleRes),
                        tint = primary,
                        modifier = Modifier.size(46.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(reasonRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (status == PermissionGrantStatus.PermanentlyDenied) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Permission was previously denied. Enable it in App Settings to continue.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                if (status == PermissionGrantStatus.Granted) {
                    Button(
                        onClick = onContinueIfGranted,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extended.success,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("perm_continue_button_${step.name.lowercase()}")
                    ) {
                        Text(
                            text = stringResource(R.string.perm_continue),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                } else {
                    Button(
                        onClick = onAllowClick,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("perm_allow_button_${step.name.lowercase()}")
                    ) {
                        Text(
                            text = stringResource(
                                if (status == PermissionGrantStatus.PermanentlyDenied ||
                                    step == PermissionStep.SYSTEM_ALERT_WINDOW
                                ) {
                                    R.string.perm_open_settings
                                } else {
                                    R.string.perm_allow
                                }
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (step.isOptional) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            onClick = onSkipClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("perm_skip_button_${step.name.lowercase()}")
                        ) {
                            Text(
                                text = stringResource(R.string.perm_skip),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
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
    val primary = MaterialTheme.colorScheme.primary
    val extended = LocalCapturaColors.current
    val ready = permissionState.allRequiredGranted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (ready) extended.success.copy(alpha = 0.6f) else MaterialTheme.colorScheme.error,
                    MaterialTheme.shapes.extraLarge
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(
                            (if (ready) extended.success else MaterialTheme.colorScheme.error)
                                .copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (ready) Icons.Filled.Verified else Icons.Filled.Security,
                        contentDescription = null,
                        tint = if (ready) extended.success else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = stringResource(R.string.perm_all_set_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.perm_all_set_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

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
                    Button(
                        onClick = onEnterStudio,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("permissions_enter_studio_button")
                    ) {
                        Text(
                            text = stringResource(R.string.perm_enter_studio),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onReviewRevoked,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("permissions_review_button")
                    ) {
                        Text(
                            text = "Grant Required Permissions",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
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
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (isGranted) extended.success else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = customActiveText ?: if (isGranted) "Active" else "Skipped",
                style = MaterialTheme.typography.labelMedium,
                color = if (isGranted) extended.success else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
