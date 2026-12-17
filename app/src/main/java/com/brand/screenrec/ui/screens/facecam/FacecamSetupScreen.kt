package com.brand.screenrec.ui.screens.facecam

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.screenrec.R
import com.brand.screenrec.settings.FacecamConfig
import com.brand.screenrec.settings.FacecamCornerSnap
import com.brand.screenrec.settings.FacecamShape
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandDivider
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.BrandSectionHeader
import com.brand.screenrec.ui.theme.BrandSlider
import com.brand.screenrec.ui.theme.BrandSwitch
import com.brand.screenrec.ui.theme.BrandTopBar
import com.brand.screenrec.ui.theme.LocalCapturaColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FacecamSetupScreen(
    onNavigateBack: () -> Unit,
    onOpenOverlaySettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: FacecamSetupViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val config = uiState.config
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val extended = LocalCapturaColors.current
    val density = LocalDensity.current

    var previewPortrait by remember { mutableStateOf(true) }
    var cameraBusyError by remember { mutableStateOf<String?>(null) }
    var previewWidthPx by remember { mutableFloatStateOf(1080f) }
    var previewHeightPx by remember { mutableFloatStateOf(1920f) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val rationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
        } ?: false
        viewModel.onCameraPermissionResult(granted = granted, shouldShowRationale = rationale)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(extended.background)
            .testTag("facecam_setup_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandTopBar(
            title = stringResource(R.string.facecam_setup_title),
            subtitle = "DRAG, PINCH-RESIZE & SHAPE",
            onNavigateBack = onNavigateBack,
            actions = {
                IconButton(
                    onClick = viewModel::resetDefaults,
                    modifier = Modifier.testTag("facecam_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = "Reset facecam layout",
                        tint = extended.textSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mock Screen Preview with Drag & Pinch-Resize
            BrandCard(
                backgroundColor = extended.surface,
                borderColor = extended.cardBorder,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("facecam_mock_preview_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MOCK SCREEN PREVIEW (${config.sizePercentageInt}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = extended.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrandChip(
                            label = "9:16",
                            selected = previewPortrait,
                            onClick = { previewPortrait = true }
                        )
                        BrandChip(
                            label = "16:9",
                            selected = !previewPortrait,
                            onClick = { previewPortrait = false }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (previewPortrait) 9f / 14f else 16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(extended.background)
                        .border(1.dp, extended.cardBorder, RoundedCornerShape(16.dp))
                        .align(Alignment.CenterHorizontally)
                ) {
                    val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                    previewWidthPx = containerW
                    previewHeightPx = containerH

                    // Simulated screen background content
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(12.dp)
                                    .clip(CircleShape)
                                    .background(extended.cardBorder)
                            )
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(12.dp)
                                    .clip(CircleShape)
                                    .background(extended.cardBorder)
                            )
                        }
                        Text(
                            text = "Drag or pinch the Facecam frame.\nPosition & size are saved as percentages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(extended.card)
                                        .border(1.dp, extended.cardBorder, RoundedCornerShape(8.dp))
                                )
                            }
                        }
                    }

                    val initialBounds = config.computeBoundsPx(containerW, containerH)
                    var localLeftPx by remember(
                        config.xPercent,
                        config.yPercent,
                        config.sizePercent,
                        config.cornerSnap,
                        config.shape,
                        containerW,
                        containerH
                    ) {
                        mutableFloatStateOf(initialBounds.leftPx)
                    }
                    var localTopPx by remember(
                        config.xPercent,
                        config.yPercent,
                        config.sizePercent,
                        config.cornerSnap,
                        config.shape,
                        containerW,
                        containerH
                    ) {
                        mutableFloatStateOf(initialBounds.topPx)
                    }
                    var localSizePercent by remember(config.sizePercent) {
                        mutableFloatStateOf(config.sizePercent)
                    }

                    val pipW = (minOf(containerW, containerH) * localSizePercent)
                        .coerceIn(48f.coerceAtMost(containerW), containerW * 0.65f)
                    val pipH = if (config.shape == FacecamShape.RECTANGLE) {
                        (pipW * 0.75f).coerceAtMost(containerH * 0.65f)
                    } else {
                        pipW
                    }
                    val maxLeft = (containerW - pipW).coerceAtLeast(0f)
                    val maxTop = (containerH - pipH).coerceAtLeast(0f)
                    val clampedLeft = localLeftPx.coerceIn(0f, maxLeft)
                    val clampedTop = localTopPx.coerceIn(0f, maxTop)

                    val previewShape = resolveFacecamComposeShape(config.shape)
                    val borderColor = Color(config.borderColorHex)

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(clampedLeft.roundToInt(), clampedTop.roundToInt()) }
                            .size(
                                width = with(density) { pipW.toDp() },
                                height = with(density) { pipH.toDp() }
                            )
                            .alpha(config.opacity)
                            .clip(previewShape)
                            .background(extended.surface)
                            .border(
                                width = config.borderWidthDp.dp,
                                color = borderColor,
                                shape = previewShape
                            )
                            .pointerInput(containerW, containerH, config.shape) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextSize = (localSizePercent * zoom).coerceIn(
                                        FacecamConfig.MIN_SIZE_PERCENT,
                                        FacecamConfig.MAX_SIZE_PERCENT
                                    )
                                    val nextW = (minOf(containerW, containerH) * nextSize)
                                        .coerceIn(48f.coerceAtMost(containerW), containerW * 0.65f)
                                    val nextH = if (config.shape == FacecamShape.RECTANGLE) {
                                        (nextW * 0.75f).coerceAtMost(containerH * 0.65f)
                                    } else {
                                        nextW
                                    }
                                    val nextMaxL = (containerW - nextW).coerceAtLeast(0f)
                                    val nextMaxT = (containerH - nextH).coerceAtLeast(0f)

                                    localSizePercent = nextSize
                                    localLeftPx = (localLeftPx + pan.x).coerceIn(0f, nextMaxL)
                                    localTopPx = (localTopPx + pan.y).coerceIn(0f, nextMaxT)

                                    viewModel.updateDragAndPinch(
                                        xPercent = (localLeftPx / containerW).coerceIn(0f, 1f),
                                        yPercent = (localTopPx / containerH).coerceIn(0f, 1f),
                                        sizePercent = localSizePercent
                                    )
                                }
                            }
                            .testTag("facecam_draggable_preview"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.hasCameraPermission && cameraBusyError == null) {
                            FacecamSetupCameraPreview(
                                mirrored = config.mirrored,
                                onCameraBusyOrError = { msg -> cameraBusyError = msg },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (cameraBusyError != null) {
                                        Icons.Outlined.VideocamOff
                                    } else {
                                        Icons.Outlined.Person
                                    },
                                    contentDescription = "Facecam preview placeholder",
                                    tint = extended.gradientStart,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = if (cameraBusyError != null) "Busy" else "Cam",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Enable + Permission & Overlay Status Card
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = null,
                            tint = extended.gradientStart,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable Facecam in Recordings",
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.textPrimary
                            )
                            Text(
                                text = if (uiState.hasCameraPermission) {
                                    "Composited into recorded MP4/MKV via OpenGL pipeline"
                                } else {
                                    "Camera permission required for Facecam (optional)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.textSecondary
                            )
                        }
                        BrandSwitch(
                            checked = uiState.facecamEnabled,
                            onCheckedChange = { enable ->
                                if (enable && !uiState.hasCameraPermission) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                } else {
                                    viewModel.setFacecamEnabled(enable)
                                }
                            },
                            modifier = Modifier.testTag("facecam_enable_switch")
                        )
                    }

                    if (!uiState.hasCameraPermission) {
                        BrandOutlinedButton(
                            text = "Grant Camera Permission",
                            icon = Icons.Outlined.Videocam,
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("facecam_grant_camera_button")
                        )
                    }

                    cameraBusyError?.let { err ->
                        Text(
                            text = "Camera preview unavailable ($err). Recording continues safely without crashing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.warning
                        )
                    }

                    BrandDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Layers,
                            contentDescription = null,
                            tint = extended.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (uiState.hasOverlayPermission) {
                                "Overlay permission granted — a movable live Facecam preview displays over other apps."
                            } else {
                                "Overlay permission not granted — floating preview is skipped; Facecam still composites cleanly into your recorded video."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = extended.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!uiState.hasOverlayPermission) {
                        BrandOutlinedButton(
                            text = "Optional: Floating Overlay Settings",
                            onClick = onOpenOverlaySettings,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Shape & Corner Snap
            BrandSectionHeader(title = "Frame Shape & Corner Snap")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Frame Shape",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FacecamShape.entries.forEach { shape ->
                                BrandChip(
                                    label = shape.label,
                                    selected = config.shape == shape,
                                    onClick = { viewModel.setShape(shape) },
                                    modifier = Modifier.testTag("facecam_shape_${shape.name.lowercase()}")
                                )
                            }
                        }
                    }

                    BrandDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Corner Snap",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FacecamCornerSnap.entries.forEach { corner ->
                                BrandChip(
                                    label = corner.label,
                                    selected = config.cornerSnap == corner,
                                    onClick = {
                                        viewModel.snapToCorner(
                                            corner = corner,
                                            previewWidthPx = previewWidthPx,
                                            previewHeightPx = previewHeightPx
                                        )
                                    },
                                    modifier = Modifier.testTag("facecam_corner_${corner.name.lowercase()}")
                                )
                            }
                        }
                    }

                    BrandDivider()

                    BrandSlider(
                        value = config.sizePercent,
                        onValueChange = viewModel::setSizePercent,
                        valueRange = FacecamConfig.MIN_SIZE_PERCENT..FacecamConfig.MAX_SIZE_PERCENT,
                        label = "Frame Size",
                        valueLabel = "${config.sizePercentageInt}%",
                        modifier = Modifier.testTag("facecam_size_slider")
                    )

                    Text(
                        text = String.format(
                            Locale.US,
                            "Saved position: X %.0f%% • Y %.0f%% • Size %d%%",
                            config.xPercent * 100f,
                            config.yPercent * 100f,
                            config.sizePercentageInt
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.gradientStart
                    )
                }
            }

            // Border Color, Width, Opacity & Mirror
            BrandSectionHeader(title = "Border, Opacity & Camera")
            BrandCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Border Color",
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FacecamConfig.borderPaletteHex.forEachIndexed { idx, hex ->
                                val selected = config.borderColorHex == hex
                                val color = Color(hex)
                                val checkTint = if (color.luminance() > 0.52f) Color(0xFF05060C) else Color.White
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) extended.textPrimary else extended.cardBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { viewModel.setBorderColorHex(hex) }
                                        .testTag("facecam_border_color_$idx")
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected border color",
                                            tint = checkTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    BrandSlider(
                        value = config.borderWidthDp,
                        onValueChange = viewModel::setBorderWidthDp,
                        valueRange = 0f..8f,
                        label = "Border Width",
                        valueLabel = String.format(Locale.US, "%.1f dp", config.borderWidthDp),
                        modifier = Modifier.testTag("facecam_border_width_slider")
                    )

                    BrandSlider(
                        value = config.opacity,
                        onValueChange = viewModel::setOpacity,
                        valueRange = 0.25f..1.0f,
                        label = "Facecam Opacity",
                        valueLabel = "${(config.opacity * 100f).roundToInt()}%",
                        modifier = Modifier.testTag("facecam_opacity_slider")
                    )

                    BrandDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flip,
                            contentDescription = null,
                            tint = extended.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mirror Front Camera",
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.textPrimary
                            )
                            Text(
                                text = "Horizontally flip preview and recorded facecam frame",
                                style = MaterialTheme.typography.bodySmall,
                                color = extended.textSecondary
                            )
                        }
                        BrandSwitch(
                            checked = config.mirrored,
                            onCheckedChange = viewModel::setMirrored,
                            modifier = Modifier.testTag("facecam_mirror_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FacecamSetupCameraPreview(
    mirrored: Boolean,
    onCameraBusyOrError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null

        future.addListener({
            runCatching {
                val provider = future.get()
                boundProvider = provider
                val preview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview
                )
            }.onFailure { err ->
                onCameraBusyOrError(err.localizedMessage ?: "Camera unavailable")
            }
        }, executor)

        onDispose {
            runCatching { boundProvider?.unbindAll() }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier.graphicsLayer {
            scaleX = if (mirrored) -1f else 1f
        }
    )
}

private fun resolveFacecamComposeShape(shape: FacecamShape): Shape = when (shape) {
    FacecamShape.CIRCLE -> CircleShape
    FacecamShape.ROUNDED_SQUARE -> RoundedCornerShape(16.dp)
    FacecamShape.RECTANGLE -> RectangleShape
    FacecamShape.HEXAGON -> GenericShape { size, _ ->
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = size.width / 2f
        val ry = size.height / 2f
        for (i in 0 until 6) {
            val angle = (PI / 3.0) * i - (PI / 2.0)
            val px = (cx + rx * cos(angle)).toFloat()
            val py = (cy + ry * sin(angle)).toFloat()
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
}
