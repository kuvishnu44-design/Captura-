package com.brand.screenrec.overlay.service

import android.Manifest
import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import com.brand.screenrec.MainActivity
import com.brand.screenrec.overlay.model.OverlayAction
import com.brand.screenrec.overlay.model.OverlayConfig
import com.brand.screenrec.overlay.model.OverlayEvent
import com.brand.screenrec.overlay.model.OverlayEventBus
import com.brand.screenrec.overlay.model.OverlayExpandDirection
import com.brand.screenrec.overlay.model.OverlayPositionMath
import com.brand.screenrec.overlay.ui.FloatingFacecamPreviewCard
import com.brand.screenrec.overlay.ui.OverlayBubbleHud
import com.brand.screenrec.overlay.ui.OverlayCloseZoneTarget
import com.brand.screenrec.overlay.ui.OverlayRecordingConfirmCard
import com.brand.screenrec.recorder.controller.RecorderController
import com.brand.screenrec.recorder.controller.RecorderState
import com.brand.screenrec.recorder.engine.FacecamLiveFrameBridge
import com.brand.screenrec.recorder.service.ScreenRecordService
import com.brand.screenrec.recorder.ui.ProjectionConsentActivity
import com.brand.screenrec.settings.FacecamCornerSnap
import com.brand.screenrec.settings.RecordingSettings
import com.brand.screenrec.settings.SettingsRepository
import com.brand.screenrec.settings.ThemeConfig
import com.brand.screenrec.ui.theme.CapturaTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * WindowManager overlay service hosting:
 * 1) Customizable Jetpack Compose floating control bubble & drag-to-close target
 * 2) Confirmation prompt when dismissing the bubble while a recording is active
 * 3) Live movable floating Facecam preview window (when overlay + camera permission are granted)
 * 4) Screenshot flash feedback
 */
@AndroidEntryPoint
class FloatingOverlayService : Service() {

    @Inject lateinit var recorderController: RecorderController
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var overlayEventBus: OverlayEventBus
    @Inject lateinit var facecamLiveFrameBridge: FacecamLiveFrameBridge

    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var bubbleView: ComposeView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var closeZoneView: ComposeView? = null
    private var closeZoneParams: WindowManager.LayoutParams? = null

    private var closeConfirmView: ComposeView? = null
    private var closeConfirmParams: WindowManager.LayoutParams? = null

    private var facecamView: ComposeView? = null
    private var facecamParams: WindowManager.LayoutParams? = null

    private var flashView: View? = null

    private var currentConfig by mutableStateOf(OverlayConfig())
    private var currentRecordingSettings by mutableStateOf(RecordingSettings())
    private var currentTheme by mutableStateOf(ThemeConfig())
    private var currentRecorderState by mutableStateOf<RecorderState>(RecorderState.Idle)
    private var currentFacecamBitmap by mutableStateOf<Bitmap?>(null)
    private var isExpanded by mutableStateOf(false)
    private var isIdleDocked by mutableStateOf(false)
    private var isAnchoredRight by mutableStateOf(true)
    private var isCloseZoneHighlighted by mutableStateOf(false)
    private var showCloseConfirmDialog by mutableStateOf(false)

    private var anchorX = 0
    private var anchorY = 0
    private var facecamAnchorX = 0
    private var facecamAnchorY = 0
    private var isDraggingFacecam = false
    private var isLandscape = false
    private var snapAnimator: ValueAnimator? = null
    private var idleAutoHideJob: Job? = null
    private var lastPositionApplied = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)

        if (!Settings.canDrawOverlays(this)) {
            handleOverlayPermissionRevoked()
            return
        }

        isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        lifecycleOwner = owner

        createBubbleWindow(owner)
        createCloseZoneWindow(owner)
        createCloseConfirmWindow(owner)
        createFacecamPreviewWindow(owner)

        observeStreams()
        startPermissionWatchdog()
        resetIdleAutoHideTimer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            handleOverlayPermissionRevoked()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val newLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (newLandscape != isLandscape) {
            isLandscape = newLandscape
            isExpanded = false
            applySavedPositionForOrientation(currentConfig, newLandscape)
            resetIdleAutoHideTimer()
        } else {
            reclampAnchorToScreen()
        }
        syncFacecamWindowGeometry(currentRecordingSettings)
    }

    override fun onDestroy() {
        idleAutoHideJob?.cancel()
        snapAnimator?.cancel()
        removeOverlayViews()
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createBubbleWindow(owner: OverlayLifecycleOwner) {
        val view = ComposeView(this).apply {
            setContent {
                CapturaTheme(themeConfig = currentTheme) {
                    OverlayBubbleHud(
                        config = currentConfig,
                        recorderState = currentRecorderState,
                        expanded = isExpanded,
                        isIdleDocked = isIdleDocked,
                        isAnchoredRight = isAnchoredRight,
                        themeAccentColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                        onToggleExpanded = {
                            performHapticTick()
                            isIdleDocked = false
                            isExpanded = !isExpanded
                            updateWindowLayoutForExpansion()
                            resetIdleAutoHideTimer()
                        },
                        onActionClick = { action ->
                            performHapticTick()
                            handleOverlayAction(action)
                        },
                        enableDrag = true,
                        onDragStart = {
                            snapAnimator?.cancel()
                            isIdleDocked = false
                            if (isExpanded) {
                                isExpanded = false
                                updateWindowLayoutForExpansion()
                            }
                            showCloseZone(true)
                            performHapticTick()
                        },
                        onDragDelta = { delta ->
                            val (screenW, screenH) = readDisplaySizePx()
                            val bubblePx = dpToPx(currentConfig.bubbleSizeDp)
                            val clamped = OverlayPositionMath.clampPosition(
                                x = anchorX + delta.x.roundToInt(),
                                y = anchorY + delta.y.roundToInt(),
                                windowWidthPx = bubblePx,
                                windowHeightPx = bubblePx,
                                screenWidthPx = screenW,
                                screenHeightPx = screenH,
                                edgeMarginPx = dpToPx(6f),
                                topSafeMarginPx = dpToPx(24f),
                                bottomSafeMarginPx = dpToPx(24f)
                            )
                            anchorX = clamped.x
                            anchorY = clamped.y
                            updateWindowCoordsFromAnchor()

                            val inClose = OverlayPositionMath.isInCloseZone(
                                x = anchorX,
                                y = anchorY,
                                windowWidthPx = bubblePx,
                                windowHeightPx = bubblePx,
                                screenWidthPx = screenW,
                                screenHeightPx = screenH,
                                closeZoneCenterBottomOffsetPx = dpToPx(80f),
                                closeZoneHitRadiusPx = dpToPx(72f).toFloat()
                            )
                            if (inClose && !isCloseZoneHighlighted) {
                                performHapticConfirm()
                            }
                            isCloseZoneHighlighted = inClose
                        },
                        onDragEnd = {
                            val wasInClose = isCloseZoneHighlighted
                            isCloseZoneHighlighted = false
                            showCloseZone(false)
                            if (wasInClose) {
                                requestBubbleDismissOrConfirm()
                            } else {
                                snapToNearestEdgeAndPersist()
                            }
                        },
                        onDragCancel = {
                            isCloseZoneHighlighted = false
                            showCloseZone(false)
                            snapToNearestEdgeAndPersist()
                        }
                    )
                }
            }
        }
        owner.attachToView(view)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            buildBubbleFlags(currentConfig.excludeFromRecording),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = dpToPx(180f)
        }

        bubbleView = view
        bubbleParams = params
        windowManager.addView(view, params)
    }

    private fun createCloseZoneWindow(owner: OverlayLifecycleOwner) {
        val view = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                CapturaTheme(themeConfig = currentTheme) {
                    OverlayCloseZoneTarget(isHighlighted = isCloseZoneHighlighted)
                }
            }
        }
        owner.attachToView(view)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dpToPx(48f)
        }

        closeZoneView = view
        closeZoneParams = params
        windowManager.addView(view, params)
    }

    private fun createCloseConfirmWindow(owner: OverlayLifecycleOwner) {
        val view = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                CapturaTheme(themeConfig = currentTheme) {
                    if (showCloseConfirmDialog) {
                        OverlayRecordingConfirmCard(
                            onHideBubbleOnly = {
                                showCloseConfirmDialog = false
                                closeConfirmView?.visibility = View.GONE
                                dismissBubbleOnlyKeepRecording()
                            },
                            onStopAndClose = {
                                showCloseConfirmDialog = false
                                closeConfirmView?.visibility = View.GONE
                                stopRecordingAndCloseEverything()
                            },
                            onCancel = {
                                showCloseConfirmDialog = false
                                closeConfirmView?.visibility = View.GONE
                                snapToNearestEdgeAndPersist()
                            }
                        )
                    }
                }
            }
        }
        owner.attachToView(view)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        closeConfirmView = view
        closeConfirmParams = params
        windowManager.addView(view, params)
    }

    private fun createFacecamPreviewWindow(owner: OverlayLifecycleOwner) {
        val view = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                CapturaTheme(themeConfig = currentTheme) {
                    val fc = currentRecordingSettings.facecamConfig
                    val (screenW, screenH) = readDisplaySizePx()
                    val bounds = fc.computeBoundsPx(screenW.toFloat(), screenH.toFloat())
                    val widthDp = pxToDp(bounds.widthPx).dp
                    val heightDp = pxToDp(bounds.heightPx).dp

                    FloatingFacecamPreviewCard(
                        config = fc,
                        widthDp = widthDp,
                        heightDp = heightDp,
                        liveBitmap = currentFacecamBitmap,
                        onDragStart = { isDraggingFacecam = true },
                        onDragDelta = { delta ->
                            val (sw, sh) = readDisplaySizePx()
                            val b = currentRecordingSettings.facecamConfig.computeBoundsPx(sw.toFloat(), sh.toFloat())
                            val maxLeft = (sw - b.widthPx.roundToInt()).coerceAtLeast(0)
                            val maxTop = (sh - b.heightPx.roundToInt()).coerceAtLeast(0)
                            facecamAnchorX = (facecamAnchorX + delta.x.roundToInt()).coerceIn(0, maxLeft)
                            facecamAnchorY = (facecamAnchorY + delta.y.roundToInt()).coerceIn(0, maxTop)
                            facecamParams?.let { params ->
                                params.x = facecamAnchorX
                                params.y = facecamAnchorY
                                safeUpdateViewLayout(facecamView, params)
                            }
                        },
                        onDragEnd = {
                            isDraggingFacecam = false
                            val (sw, sh) = readDisplaySizePx()
                            val newXPercent = (facecamAnchorX / sw.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            val newYPercent = (facecamAnchorY / sh.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            val sizePct = currentRecordingSettings.facecamConfig.sizePercent
                            serviceScope.launch {
                                settingsRepository.saveFacecamPositionAndSize(
                                    xPercent = newXPercent,
                                    yPercent = newYPercent,
                                    sizePercent = sizePct,
                                    cornerSnap = FacecamCornerSnap.NONE
                                )
                            }
                        }
                    )
                }
            }
        }
        owner.attachToView(view)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        facecamView = view
        facecamParams = params
        windowManager.addView(view, params)
    }

    private fun observeStreams() {
        serviceScope.launch {
            settingsRepository.themeConfig.collectLatest { theme ->
                currentTheme = theme
            }
        }

        serviceScope.launch {
            settingsRepository.recordingSettings.collectLatest { rec ->
                currentRecordingSettings = rec
                syncFacecamWindowGeometry(rec)
                stopIfNoOverlaysWanted()
            }
        }

        serviceScope.launch {
            facecamLiveFrameBridge.previewFrame.collectLatest { bmp ->
                currentFacecamBitmap = bmp
            }
        }

        serviceScope.launch {
            settingsRepository.overlayConfig.collectLatest { cfg ->
                val prev = currentConfig
                currentConfig = cfg

                if (!cfg.enabled) {
                    bubbleView?.visibility = View.GONE
                    stopIfNoOverlaysWanted()
                    return@collectLatest
                }

                if (!lastPositionApplied) {
                    lastPositionApplied = true
                    applySavedPositionForOrientation(cfg, isLandscape)
                } else if (prev.bubbleSizeDp != cfg.bubbleSizeDp || prev.expandDirection != cfg.expandDirection) {
                    reclampAnchorToScreen()
                }

                if (prev.excludeFromRecording != cfg.excludeFromRecording) {
                    bubbleParams?.let { params ->
                        params.flags = buildBubbleFlags(cfg.excludeFromRecording)
                        safeUpdateViewLayout(bubbleView, params)
                    }
                }

                if (prev.idleAutoHideEnabled != cfg.idleAutoHideEnabled ||
                    prev.idleAutoHideSeconds != cfg.idleAutoHideSeconds
                ) {
                    isIdleDocked = false
                    resetIdleAutoHideTimer()
                }

                updateBubbleVisibilityForRecording(cfg, currentRecorderState)
            }
        }

        serviceScope.launch {
            recorderController.state.collectLatest { state ->
                currentRecorderState = state
                updateBubbleVisibilityForRecording(currentConfig, state)
                if (state is RecorderState.Recording || state is RecorderState.Countdown) {
                    isIdleDocked = false
                    resetIdleAutoHideTimer()
                }
            }
        }

        serviceScope.launch {
            overlayEventBus.events.collect { event ->
                when (event) {
                    is OverlayEvent.FlashScreen -> triggerScreenFlash()
                    is OverlayEvent.ToastMessage -> Toast.makeText(
                        this@FloatingOverlayService,
                        event.message,
                        Toast.LENGTH_SHORT
                    ).show()
                    is OverlayEvent.OverlayPermissionRevoked -> Unit
                    is OverlayEvent.CloseAllOverlays -> {
                        showCloseConfirmDialog = false
                        closeConfirmView?.visibility = View.GONE
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun stopIfNoOverlaysWanted() {
        val wantBubble = currentConfig.enabled
        val wantFacecam = shouldShowFloatingFacecam(currentRecordingSettings)
        if (!wantBubble && !wantFacecam) {
            stopSelf()
        }
    }

    private fun shouldShowFloatingFacecam(rec: RecordingSettings): Boolean {
        val cameraGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        return rec.facecamEnabled && cameraGranted && Settings.canDrawOverlays(this)
    }

    private fun syncFacecamWindowGeometry(rec: RecordingSettings) {
        val view = facecamView ?: return
        val params = facecamParams ?: return
        if (!shouldShowFloatingFacecam(rec)) {
            view.visibility = View.GONE
            return
        }
        view.visibility = View.VISIBLE
        if (!isDraggingFacecam) {
            val (screenW, screenH) = readDisplaySizePx()
            val bounds = rec.facecamConfig.computeBoundsPx(screenW.toFloat(), screenH.toFloat())
            facecamAnchorX = bounds.leftPx.roundToInt()
            facecamAnchorY = bounds.topPx.roundToInt()
            params.x = facecamAnchorX
            params.y = facecamAnchorY
            safeUpdateViewLayout(view, params)
        }
    }

    private fun startPermissionWatchdog() {
        serviceScope.launch {
            while (isActive) {
                delay(3_000L)
                if (!Settings.canDrawOverlays(this@FloatingOverlayService)) {
                    handleOverlayPermissionRevoked()
                    break
                }
            }
        }
    }

    private fun handleOverlayPermissionRevoked() {
        Log.w(TAG, "SYSTEM_ALERT_WINDOW unavailable/denied; skipping floating overlays")
        overlayEventBus.emit(OverlayEvent.OverlayPermissionRevoked)
        serviceScope.launch {
            runCatching { settingsRepository.setOverlayEnabled(false) }
            stopSelf()
        }
    }

    private fun handleOverlayAction(action: OverlayAction) {
        when (action) {
            OverlayAction.RECORD_STOP -> {
                isExpanded = false
                updateWindowLayoutForExpansion()
                when (currentRecorderState) {
                    is RecorderState.Recording,
                    is RecorderState.Paused,
                    is RecorderState.Countdown -> recorderController.stop()

                    is RecorderState.Idle,
                    is RecorderState.Error -> {
                        startActivity(ProjectionConsentActivity.createRecordIntent(this))
                    }

                    is RecorderState.Saving -> Unit
                }
            }

            OverlayAction.PAUSE_RESUME -> {
                when (currentRecorderState) {
                    is RecorderState.Recording -> recorderController.pause()
                    is RecorderState.Paused -> recorderController.resume()
                    else -> Unit
                }
                resetIdleAutoHideTimer()
            }

            OverlayAction.SCREENSHOT -> {
                isExpanded = false
                updateWindowLayoutForExpansion()
                val recActive = currentRecorderState is RecorderState.Recording ||
                    currentRecorderState is RecorderState.Paused
                if (recActive) {
                    startService(ScreenRecordService.createScreenshotIntent(this))
                } else {
                    startActivity(ProjectionConsentActivity.createScreenshotIntent(this))
                }
                resetIdleAutoHideTimer()
            }

            OverlayAction.SETTINGS -> {
                isExpanded = false
                updateWindowLayoutForExpansion()
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_OPEN_OVERLAY_SETTINGS, true)
                }
                startActivity(intent)
            }

            OverlayAction.HIDE,
            OverlayAction.CLOSE -> {
                isExpanded = false
                updateWindowLayoutForExpansion()
                requestBubbleDismissOrConfirm()
            }
        }
    }

    private fun isRecordingActive(): Boolean {
        return currentRecorderState is RecorderState.Recording ||
            currentRecorderState is RecorderState.Paused ||
            currentRecorderState is RecorderState.Countdown
    }

    /**
     * Closing or dragging the bubble away NEVER stops an active recording unless the user confirms.
     */
    private fun requestBubbleDismissOrConfirm() {
        if (isRecordingActive()) {
            showCloseConfirmDialog = true
            closeConfirmView?.visibility = View.VISIBLE
        } else {
            dismissBubbleOnlyKeepRecording()
        }
    }

    private fun dismissBubbleOnlyKeepRecording() {
        serviceScope.launch {
            settingsRepository.setOverlayEnabled(false)
            if (!shouldShowFloatingFacecam(currentRecordingSettings)) {
                stopSelf()
            } else {
                bubbleView?.visibility = View.GONE
            }
        }
    }

    private fun stopRecordingAndCloseEverything() {
        serviceScope.launch {
            settingsRepository.setOverlayEnabled(false)
            recorderController.closeRecorderService()
            stopSelf()
        }
    }

    private fun updateBubbleVisibilityForRecording(cfg: OverlayConfig, state: RecorderState) {
        if (!cfg.enabled) {
            bubbleView?.visibility = View.GONE
            return
        }
        val activeRec = state is RecorderState.Recording || state is RecorderState.Paused
        val shouldHide = cfg.hideDuringRecording && activeRec
        bubbleView?.visibility = if (shouldHide) View.GONE else View.VISIBLE
    }

    private fun applySavedPositionForOrientation(cfg: OverlayConfig, landscape: Boolean) {
        val (screenW, screenH) = readDisplaySizePx()
        val bubblePx = dpToPx(cfg.bubbleSizeDp)
        val xFrac = if (landscape) cfg.landscapeXFraction else cfg.portraitXFraction
        val yFrac = if (landscape) cfg.landscapeYFraction else cfg.portraitYFraction
        val restored = OverlayPositionMath.fromNormalizedFractions(
            xFraction = xFrac,
            yFraction = yFrac,
            windowWidthPx = bubblePx,
            windowHeightPx = bubblePx,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            edgeMarginPx = dpToPx(EDGE_MARGIN_DP),
            topSafeMarginPx = dpToPx(SAFE_VERTICAL_DP),
            bottomSafeMarginPx = dpToPx(SAFE_VERTICAL_DP)
        )
        anchorX = restored.x
        anchorY = restored.y
        isAnchoredRight = (anchorX + bubblePx / 2f) >= (screenW / 2f)
        updateWindowCoordsFromAnchor()
    }

    private fun reclampAnchorToScreen() {
        val (screenW, screenH) = readDisplaySizePx()
        val bubblePx = dpToPx(currentConfig.bubbleSizeDp)
        val clamped = OverlayPositionMath.clampPosition(
            x = anchorX,
            y = anchorY,
            windowWidthPx = bubblePx,
            windowHeightPx = bubblePx,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            edgeMarginPx = dpToPx(EDGE_MARGIN_DP),
            topSafeMarginPx = dpToPx(SAFE_VERTICAL_DP),
            bottomSafeMarginPx = dpToPx(SAFE_VERTICAL_DP)
        )
        anchorX = clamped.x
        anchorY = clamped.y
        isAnchoredRight = (anchorX + bubblePx / 2f) >= (screenW / 2f)
        updateWindowCoordsFromAnchor()
    }

    private fun snapToNearestEdgeAndPersist() {
        val (screenW, screenH) = readDisplaySizePx()
        val bubblePx = dpToPx(currentConfig.bubbleSizeDp)
        val edgeMarginPx = dpToPx(EDGE_MARGIN_DP)
        val safeVPx = dpToPx(SAFE_VERTICAL_DP)

        val target = OverlayPositionMath.snapToHorizontalEdge(
            x = anchorX,
            y = anchorY,
            windowWidthPx = bubblePx,
            windowHeightPx = bubblePx,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            edgeMarginPx = edgeMarginPx,
            topSafeMarginPx = safeVPx,
            bottomSafeMarginPx = safeVPx
        )

        val startX = anchorX
        val startY = anchorY
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280L
            interpolator = OvershootInterpolator(1.05f)
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                anchorX = (startX + (target.x - startX) * f).roundToInt()
                anchorY = (startY + (target.y - startY) * f).roundToInt()
                updateWindowCoordsFromAnchor()
            }
            doOnEnd {
                anchorX = target.x
                anchorY = target.y
                isAnchoredRight = (anchorX + bubblePx / 2f) >= (screenW / 2f)
                updateWindowCoordsFromAnchor()
                performHapticTick()
                resetIdleAutoHideTimer()

                val (xFrac, yFrac) = OverlayPositionMath.toNormalizedFractions(
                    x = anchorX,
                    y = anchorY,
                    windowWidthPx = bubblePx,
                    windowHeightPx = bubblePx,
                    screenWidthPx = screenW,
                    screenHeightPx = screenH,
                    edgeMarginPx = edgeMarginPx,
                    topSafeMarginPx = safeVPx,
                    bottomSafeMarginPx = safeVPx
                )
                serviceScope.launch {
                    settingsRepository.saveOverlayPosition(isLandscape, xFrac, yFrac)
                }
            }
            start()
        }
    }

    private fun updateWindowLayoutForExpansion() {
        updateWindowCoordsFromAnchor()
    }

    private fun updateWindowCoordsFromAnchor() {
        val params = bubbleParams ?: return
        val (screenW, _) = readDisplaySizePx()
        val bubblePx = dpToPx(currentConfig.bubbleSizeDp)
        isAnchoredRight = (anchorX + bubblePx / 2f) >= (screenW / 2f)

        val extraLeftPx = if (isExpanded && isAnchoredRight) {
            when (currentConfig.expandDirection) {
                OverlayExpandDirection.RADIAL -> dpToPx(148f)
                OverlayExpandDirection.HORIZONTAL -> dpToPx(264f)
                OverlayExpandDirection.VERTICAL -> 0
            }
        } else {
            0
        }

        val extraTopPx = if (isExpanded &&
            currentConfig.expandDirection == OverlayExpandDirection.RADIAL
        ) {
            dpToPx(94f)
        } else {
            0
        }

        params.x = (anchorX - extraLeftPx).coerceAtLeast(0)
        params.y = (anchorY - extraTopPx).coerceAtLeast(0)
        safeUpdateViewLayout(bubbleView, params)
    }

    private fun resetIdleAutoHideTimer() {
        idleAutoHideJob?.cancel()
        val cfg = currentConfig
        if (!cfg.idleAutoHideEnabled || isExpanded) {
            isIdleDocked = false
            return
        }
        idleAutoHideJob = serviceScope.launch {
            delay(cfg.idleAutoHideSeconds.coerceIn(2, 20) * 1_000L)
            if (!isExpanded && currentConfig.idleAutoHideEnabled) {
                isIdleDocked = true
            }
        }
    }

    private fun showCloseZone(show: Boolean) {
        closeZoneView?.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun triggerScreenFlash() {
        if (!Settings.canDrawOverlays(this)) return
        flashView?.let { existing ->
            runCatching { windowManager.removeView(existing) }
            flashView = null
        }

        val flash = View(this).apply {
            setBackgroundColor(Color.WHITE)
            alpha = 0.72f
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        flashView = flash
        runCatching { windowManager.addView(flash, params) }
            .onFailure {
                flashView = null
                return
            }

        flash.animate()
            .alpha(0f)
            .setDuration(240L)
            .withEndAction {
                runCatching { windowManager.removeView(flash) }
                if (flashView === flash) {
                    flashView = null
                }
            }
            .start()
    }

    private fun removeOverlayViews() {
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        closeZoneView?.let { runCatching { windowManager.removeView(it) } }
        closeConfirmView?.let { runCatching { windowManager.removeView(it) } }
        facecamView?.let { runCatching { windowManager.removeView(it) } }
        flashView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        closeZoneView = null
        closeConfirmView = null
        facecamView = null
        flashView = null
    }

    private fun safeUpdateViewLayout(view: View?, params: WindowManager.LayoutParams) {
        if (view != null && view.isAttachedToWindow) {
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun buildBubbleFlags(excludeFromRecording: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (excludeFromRecording) {
            flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        }
        return flags
    }

    private fun readDisplaySizePx(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay?.getRealMetrics(metrics)
            (metrics.widthPixels.takeIf { it > 0 } ?: 1080) to
                (metrics.heightPixels.takeIf { it > 0 } ?: 1920)
        }
    }

    private fun dpToPx(dp: Float): Int =
        (dp * resources.displayMetrics.density).roundToInt()

    private fun pxToDp(px: Float): Float =
        px / resources.displayMetrics.density.coerceAtLeast(1f)

    private fun performHapticTick() {
        bubbleView?.performHapticFeedback(
            HapticFeedbackConstants.CLOCK_TICK,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    private fun performHapticConfirm() {
        bubbleView?.performHapticFeedback(
            HapticFeedbackConstants.LONG_PRESS,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    companion object {
        private const val TAG = "FloatingOverlayService"
        private const val EDGE_MARGIN_DP = 10f
        private const val SAFE_VERTICAL_DP = 32f
        const val EXTRA_OPEN_OVERLAY_SETTINGS = "extra_open_overlay_settings"

        fun syncServiceState(context: Context, shouldRun: Boolean) {
            val canDraw = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
            val intent = Intent(context, FloatingOverlayService::class.java)
            if (shouldRun && canDraw) {
                runCatching { context.startService(intent) }
            } else {
                runCatching { context.stopService(intent) }
            }
        }
    }
}
