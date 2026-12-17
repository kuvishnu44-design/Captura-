package com.brand.screenrec.recorder.service

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.StatFs
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.brand.screenrec.MainActivity
import com.brand.screenrec.R
import com.brand.screenrec.core.di.ApplicationScope
import com.brand.screenrec.core.notifications.NotificationChannelManager
import com.brand.screenrec.overlay.model.OverlayEvent
import com.brand.screenrec.overlay.model.OverlayEventBus
import com.brand.screenrec.recorder.capabilities.DeviceCapabilityInspector
import com.brand.screenrec.recorder.capabilities.ResolvedVideoConfig
import com.brand.screenrec.recorder.controller.DefaultRecorderController
import com.brand.screenrec.recorder.controller.RecorderState
import com.brand.screenrec.recorder.engine.AudioCapturePipeline
import com.brand.screenrec.recorder.engine.CaptureDiagnosticSnapshot
import com.brand.screenrec.recorder.engine.FacecamLiveFrameBridge
import com.brand.screenrec.recorder.engine.FacecamOffscreenSource
import com.brand.screenrec.recorder.engine.MediaMuxerCoordinator
import com.brand.screenrec.recorder.engine.MonotonicTimestampClock
import com.brand.screenrec.recorder.engine.RecordingDiagnostics
import com.brand.screenrec.recorder.engine.ShakeDetector
import com.brand.screenrec.recorder.engine.VideoEncoderPipeline
import com.brand.screenrec.recorder.storage.RecordingStorageManager
import com.brand.screenrec.recorder.storage.ScreenshotCaptureManager
import com.brand.screenrec.recorder.ui.ProjectionConsentActivity
import com.brand.screenrec.settings.AudioSourceMode
import com.brand.screenrec.settings.RecordingSettings
import com.brand.screenrec.settings.SettingsRepository
import com.brand.screenrec.settings.StorageSettings
import com.brand.screenrec.settings.VideoCodec
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class ScreenRecordService : Service() {

    @Inject lateinit var controller: DefaultRecorderController
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var capabilityInspector: DeviceCapabilityInspector
    @Inject lateinit var storageManager: RecordingStorageManager
    @Inject lateinit var screenshotCaptureManager: ScreenshotCaptureManager
    @Inject lateinit var overlayEventBus: OverlayEventBus
    @Inject lateinit var facecamLiveFrameBridge: FacecamLiveFrameBridge
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate)

    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null

    private var clock: MonotonicTimestampClock? = null
    private var muxerCoordinator: MediaMuxerCoordinator? = null
    private var videoPipeline: VideoEncoderPipeline? = null
    private var audioPipeline: AudioCapturePipeline? = null
    private var facecamSource: FacecamOffscreenSource? = null

    private var tempFile: File? = null
    private var activeSettings: RecordingSettings = RecordingSettings()
    private var activeStorageSettings: StorageSettings = StorageSettings()
    private var pausedByIncomingCall = false
    private var resolvedConfig: ResolvedVideoConfig? = null
    private var internalAudioSilentWarning = false
    private var projectionStoppedEarly = false
    private var lastStageException: Throwable? = null

    private var tickerJob: Job? = null
    private var facecamConfigObserverJob: Job? = null
    private var shakeObserverJob: Job? = null
    private var shakeDetector: ShakeDetector? = null
    private val isStopping = AtomicBoolean(false)
    private var isSessionActive = false

    private var displayListener: DisplayManager.DisplayListener? = null
    private var lastDisplayWidth = 0
    private var lastDisplayHeight = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val projectionData = IntentCompat.getParcelableExtra(
                    intent,
                    EXTRA_PROJECTION_DATA,
                    Intent::class.java
                )
                intent.removeExtra(EXTRA_PROJECTION_DATA)

                if (resultCode != Activity.RESULT_OK || projectionData == null) {
                    failAndStop("Screen capture consent was not granted.")
                } else {
                    startCaptureSession(resultCode, projectionData)
                }
            }

            ACTION_PAUSE -> pauseCapture()
            ACTION_RESUME -> resumeCapture()
            ACTION_STOP -> stopCaptureAndSave(reason = null, closeAfterStop = false)
            ACTION_CLOSE -> handleCloseAction()
            ACTION_SWITCH_TO_MIC -> handleSwitchToMicAction()
            ACTION_SCREENSHOT -> captureScreenshotDuringRecording()
            ACTION_SHOW_STANDBY -> {
                val showClose = runBlocking { settingsRepository.recordingSettings.first().notificationCloseEnabled }
                postStandbyControlNotification(showCloseAction = showClose)
                if (!isSessionActive) stopSelf()
            }
            ACTION_HIDE_STANDBY -> {
                dismissStandbyControlNotification()
                if (!isSessionActive) stopSelf()
            }
            ACTION_ONE_SHOT_SCREENSHOT -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val projectionData = IntentCompat.getParcelableExtra(
                    intent,
                    EXTRA_PROJECTION_DATA,
                    Intent::class.java
                )
                intent.removeExtra(EXTRA_PROJECTION_DATA)
                if (resultCode != Activity.RESULT_OK || projectionData == null) {
                    if (!isSessionActive) stopSelf()
                } else if (isSessionActive) {
                    captureScreenshotDuringRecording()
                } else {
                    captureOneShotScreenshot(resultCode, projectionData)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (isSessionActive) {
            Log.w(TAG, "Task removed while recording; finalizing partial capture safely")
            stopCaptureAndSaveSync(stopReasonNotice = "Recording saved before app closed")
        }
    }

    override fun onDestroy() {
        unregisterDisplayListener()
        stopShakeMonitoring()
        facecamConfigObserverJob?.cancel()
        if (isSessionActive) {
            Log.w(TAG, "Service destroyed while recording; finalizing partial capture safely")
            stopCaptureAndSaveSync(stopReasonNotice = "Recording saved on service shutdown")
        }
        super.onDestroy()
    }

    private fun startCaptureSession(resultCode: Int, projectionData: Intent) {
        if (isSessionActive) {
            Log.w(TAG, "Capture session already active; ignoring duplicate start")
            return
        }

        if (!hasSufficientStorage(MIN_START_STORAGE_BYTES)) {
            failAndStop("Low storage: free up at least 100 MB before recording.")
            return
        }

        val hasAudioPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) {
            failAndStop("Microphone permission (RECORD_AUDIO) is required before starting screen recording.")
            return
        }

        val hasCameraPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val preSettings = runCatching {
            runBlocking { settingsRepository.recordingSettings.first() }
        }.onFailure { err ->
            Log.e(TAG, "Failed to read settings before foreground start", err)
        }.getOrElse { RecordingSettings() }
        activeSettings = preSettings

        val useFacecam = preSettings.facecamEnabled && hasCameraPerm

        dismissStandbyControlNotification()

        // Stage 1: startForeground() BEFORE getMediaProjection() with exact FGS types
        var fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (hasAudioPerm) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (useFacecam) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
        }

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(
                    isPaused = false,
                    elapsedMs = 0L,
                    captureLabel = preSettings.captureLabel,
                    showCloseAction = preSettings.notificationCloseEnabled
                ),
                fgsType
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Stage 1 startForeground() failed (fgsType=$fgsType)", t)
            lastStageException = t
            failAndStop(
                message = "Foreground service failed: ${t.localizedMessage ?: t.javaClass.simpleName}",
                stage = "startForeground",
                throwable = t
            )
            return
        }

        // Stage 2: getMediaProjection() AFTER startForeground()
        val projection = try {
            val projectionManager = getSystemService(MediaProjectionManager::class.java)
                ?: throw IllegalStateException("MediaProjectionManager unavailable.")
            projectionManager.getMediaProjection(resultCode, projectionData)
                ?: throw IllegalStateException("Screen capture token expired. Please tap Record to grant consent again.")
        } catch (t: Throwable) {
            Log.e(TAG, "Stage 2 getMediaProjection() failed", t)
            lastStageException = t
            failAndStop(
                message = t.localizedMessage ?: "Unable to obtain MediaProjection.",
                stage = "getMediaProjection",
                throwable = t
            )
            return
        }

        isStopping.set(false)
        isSessionActive = true
        projectionStoppedEarly = false
        lastStageException = null
        mediaProjection = projection

        // Stage 3: Register MediaProjection.Callback BEFORE createVirtualDisplay()
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                Log.w(TAG, "MediaProjection.Callback.onStop triggered by system")
                projectionStoppedEarly = true
                stopCaptureAndSave(
                    reason = "System ended screen capture — partial recording saved",
                    closeAfterStop = false
                )
            }
        }
        try {
            projectionCallback = callback
            projection.registerCallback(callback, mainHandler)
        } catch (t: Throwable) {
            Log.e(TAG, "Stage 3 registerCallback() failed", t)
            lastStageException = t
            releaseSessionResources()
            failAndStop(
                message = "Failed to register projection callback: ${t.localizedMessage ?: t.javaClass.simpleName}",
                stage = "registerCallback",
                throwable = t
            )
            return
        }

        // Stage 4: Configure encoders, optional Facecam, audio pipeline, and createVirtualDisplay()
        serviceScope.launch {
            try {
                val settings = settingsRepository.recordingSettings.first()
                activeSettings = settings
                activeStorageSettings = settingsRepository.storageSettings.first()
                pausedByIncomingCall = false

                val (dispW, dispH, dpi) = readDisplayMetrics()
                lastDisplayWidth = dispW
                lastDisplayHeight = dispH

                val capabilities = controller.capabilities.value
                val videoConfig = capabilityInspector.resolveVideoConfig(
                    settings = settings,
                    capabilities = capabilities,
                    displayWidth = dispW,
                    displayHeight = dispH
                )
                resolvedConfig = videoConfig

                val captureFile = storageManager.createTempCaptureFile()
                tempFile = captureFile

                val expectAudio = settings.audioSourceMode != AudioSourceMode.NONE && hasAudioPerm
                val expectedTracks = when {
                    !expectAudio -> 0
                    settings.audioSourceMode == AudioSourceMode.BOTH && settings.separateAudioTracks -> 2
                    else -> 1
                }
                val sharedClock = MonotonicTimestampClock().also { it.start() }
                val muxer = MediaMuxerCoordinator(
                    outputPath = captureFile.absolutePath,
                    expectAudioTrack = expectAudio,
                    expectedAudioTrackCount = expectedTracks
                )

                val recordingFacecam = if (useFacecam) {
                    runCatching {
                        FacecamOffscreenSource(
                            context = this@ScreenRecordService,
                            liveFrameBridge = facecamLiveFrameBridge,
                            onCameraUnavailable = { warningMsg ->
                                Log.w(TAG, warningMsg)
                            }
                        ).also {
                            facecamSource = it
                            it.start()
                        }
                    }.onFailure { err ->
                        Log.w(TAG, "Facecam initialization failed; recording continues without Facecam", err)
                        facecamSource = null
                    }.getOrNull()
                } else {
                    if (settings.facecamEnabled && !hasCameraPerm) {
                        Log.w(TAG, "Facecam enabled but CAMERA permission denied; continuing without Facecam")
                    }
                    null
                }

                val vPipeline = VideoEncoderPipeline(
                    config = videoConfig,
                    densityDpi = dpi,
                    clock = sharedClock,
                    muxerCoordinator = muxer,
                    facecamConfig = if (recordingFacecam != null) settings.facecamConfig else null,
                    facecamBitmapProvider = recordingFacecam?.let { src -> { src.latestBitmap } },
                    onPipelineError = { err ->
                        lastStageException = err
                        stopCaptureAndSave(
                            reason = "Encoder error (${err.localizedMessage ?: "error"}) — partial recording saved",
                            closeAfterStop = false
                        )
                    }
                )

                val aPipeline = AudioCapturePipeline(
                    mode = settings.audioSourceMode,
                    internalGain = settings.internalAudioGain,
                    micGain = settings.micAudioGain,
                    noiseSuppression = settings.noiseSuppression,
                    hasRecordAudioPermission = hasAudioPerm,
                    clock = sharedClock,
                    muxerCoordinator = muxer,
                    onSilenceWarningChanged = { silent ->
                        internalAudioSilentWarning = silent
                    },
                    separateTracks = settings.separateAudioTracks,
                    sampleRateHz = settings.audioSampleRateHz
                )

                clock = sharedClock
                muxerCoordinator = muxer
                videoPipeline = vPipeline
                audioPipeline = aPipeline
                internalAudioSilentWarning = false

                try {
                    vPipeline.start(projection)
                } catch (t: Throwable) {
                    throw IllegalStateException("VirtualDisplay / video encoder failed: ${t.localizedMessage ?: t.javaClass.simpleName}", t)
                }

                try {
                    aPipeline.start(projection)
                } catch (t: Throwable) {
                    Log.w(TAG, "Audio capture start warning; marking audio unavailable", t)
                    muxer.markAudioUnavailable()
                }

                observeFacecamConfigUpdates()
                registerDisplayListener()
                startShakeMonitoring()
                controller.updateState(
                    RecorderState.Recording(
                        elapsedMs = 0L,
                        captureLabel = settings.captureLabel,
                        isInternalAudioSilentWarning = false
                    )
                )
                startTickerLoop()
                Log.i(TAG, "Capture session live for '${settings.captureLabel}'")
            } catch (t: Throwable) {
                Log.e(TAG, "Stage 4 capture pipeline initialization failed", t)
                lastStageException = t
                val preservedPath = tempFile?.takeIf { it.exists() && it.length() > 0L }?.absolutePath
                val diag = buildSessionDiagnosticLog(
                    stage = "pipelineStart",
                    errorSummary = t.localizedMessage ?: t.javaClass.simpleName,
                    config = resolvedConfig,
                    settings = activeSettings,
                    vPipeline = videoPipeline,
                    aPipeline = audioPipeline,
                    muxer = muxerCoordinator,
                    muxerResult = null,
                    throwable = t
                )
                releaseSessionResources()
                failAndStop(
                    message = t.localizedMessage ?: "Failed to initialize recording pipeline.",
                    preservedRawFilePath = preservedPath,
                    stage = "pipelineStart",
                    throwable = t,
                    prebuiltDiagnosticLog = diag
                )
            }
        }
    }

    private fun observeFacecamConfigUpdates() {
        facecamConfigObserverJob?.cancel()
        facecamConfigObserverJob = serviceScope.launch {
            settingsRepository.recordingSettings.collectLatest { updated ->
                activeSettings = updated
                videoPipeline?.updateFacecamConfig(updated.facecamConfig)
            }
        }
    }

    private fun pauseCapture() {
        val activeClock = clock ?: return
        if (!isSessionActive || activeClock.isPaused) return

        activeClock.pause()
        videoPipeline?.pause()
        val elapsed = activeClock.elapsedActiveMs()
        controller.updateState(
            RecorderState.Paused(
                elapsedMs = elapsed,
                captureLabel = activeSettings.captureLabel
            )
        )
        updateNotification(isPaused = true, elapsedMs = elapsed)
    }

    private fun resumeCapture() {
        val activeClock = clock ?: return
        if (!isSessionActive || !activeClock.isPaused) return

        activeClock.resume()
        videoPipeline?.resume()
        val elapsed = activeClock.elapsedActiveMs()
        controller.updateState(
            RecorderState.Recording(
                elapsedMs = elapsed,
                captureLabel = activeSettings.captureLabel,
                isInternalAudioSilentWarning = internalAudioSilentWarning
            )
        )
        updateNotification(isPaused = false, elapsedMs = elapsed)
    }

    private fun handleSwitchToMicAction() {
        serviceScope.launch {
            settingsRepository.setAudioSourceMode(AudioSourceMode.MIC_ONLY)
        }
        audioPipeline?.switchToMicMode()
        internalAudioSilentWarning = false
        val elapsed = clock?.elapsedActiveMs() ?: 0L
        if (isSessionActive && clock?.isPaused != true) {
            controller.updateState(
                RecorderState.Recording(
                    elapsedMs = elapsed,
                    captureLabel = activeSettings.captureLabel,
                    isInternalAudioSilentWarning = false
                )
            )
        }
        overlayEventBus.emit(OverlayEvent.ToastMessage("Switched audio to Mic mode"))
    }

    private fun handleCloseAction() {
        Log.i(TAG, "ACTION_CLOSE received; shutting down notifications, overlays, and service")
        dismissStandbyControlNotification()
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        overlayEventBus.emit(OverlayEvent.CloseAllOverlays)

        if (isSessionActive) {
            stopCaptureAndSave(reason = null, closeAfterStop = true)
        } else {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startTickerLoop() {
        tickerJob?.cancel()
        val audioManager = getSystemService(AudioManager::class.java)
        var tickCount = 0

        tickerJob = serviceScope.launch {
            while (isActive && isSessionActive) {
                val activeClock = clock
                if (activeClock != null) {
                    val elapsed = activeClock.elapsedActiveMs()
                    if (activeClock.isPaused) {
                        controller.updateState(
                            RecorderState.Paused(
                                elapsedMs = elapsed,
                                captureLabel = activeSettings.captureLabel
                            )
                        )
                        updateNotification(isPaused = true, elapsedMs = elapsed)
                    } else {
                        controller.updateState(
                            RecorderState.Recording(
                                elapsedMs = elapsed,
                                captureLabel = activeSettings.captureLabel,
                                isInternalAudioSilentWarning = internalAudioSilentWarning
                            )
                        )
                        updateNotification(isPaused = false, elapsedMs = elapsed)
                    }
                }

                val audioMode = audioManager?.mode
                val inCall = audioMode == AudioManager.MODE_IN_CALL ||
                    audioMode == AudioManager.MODE_RINGTONE
                if (activeSettings.pauseOnIncomingCall) {
                    if (inCall && !(clock?.isPaused ?: false)) {
                        pausedByIncomingCall = true
                        pauseCapture()
                    } else if (!inCall && pausedByIncomingCall && (clock?.isPaused == true)) {
                        pausedByIncomingCall = false
                        resumeCapture()
                    }
                }

                if (activeSettings.autoStopLowStorageEnabled && tickCount % 5 == 0) {
                    val thresholdBytes = activeSettings.lowStorageThresholdMb.coerceAtLeast(50) * 1024L * 1024L
                    if (!hasSufficientStorage(thresholdBytes)) {
                        stopCaptureAndSave(
                            reason = "Low storage — partial recording saved",
                            closeAfterStop = false
                        )
                        break
                    }
                }

                tickCount++
                delay(1_000L)
            }
        }
    }

    private fun stopCaptureAndSave(reason: String?, closeAfterStop: Boolean) {
        if (!isStopping.compareAndSet(false, true)) return
        isSessionActive = false
        tickerJob?.cancel()
        tickerJob = null
        facecamConfigObserverJob?.cancel()
        facecamConfigObserverJob = null
        unregisterDisplayListener()
        stopShakeMonitoring()

        controller.updateState(RecorderState.Saving("Saving…"))
        updateSavingNotification()

        val captureFile = tempFile
        val elapsedMs = clock?.elapsedActiveMs() ?: 0L
        val config = resolvedConfig
        val settings = activeSettings
        val activeCodec = videoPipeline?.activeCodec ?: config?.codec ?: settings.codec
        val capturedAudioTracks = audioPipeline?.activeAudioTrackCount ?: 0

        appScope.launch(Dispatchers.IO + NonCancellable) {
            try {
                finalizeAndPersistCapture(
                    captureFile = captureFile,
                    elapsedMs = elapsedMs,
                    config = config,
                    settings = settings,
                    activeCodec = activeCodec,
                    capturedAudioTracks = capturedAudioTracks,
                    reason = reason,
                    suppressSavedNotification = closeAfterStop
                )
            } finally {
                withContext(Dispatchers.Main) {
                    if (closeAfterStop) {
                        overlayEventBus.emit(OverlayEvent.CloseAllOverlays)
                    }
                    ServiceCompat.stopForeground(this@ScreenRecordService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private fun stopCaptureAndSaveSync(stopReasonNotice: String) {
        if (!isStopping.compareAndSet(false, true)) return
        isSessionActive = false
        tickerJob?.cancel()
        tickerJob = null
        facecamConfigObserverJob?.cancel()
        facecamConfigObserverJob = null
        unregisterDisplayListener()
        stopShakeMonitoring()

        controller.updateState(RecorderState.Saving("Saving…"))
        val captureFile = tempFile
        val elapsedMs = clock?.elapsedActiveMs() ?: 0L
        val config = resolvedConfig
        val settings = activeSettings
        val activeCodec = videoPipeline?.activeCodec ?: config?.codec ?: settings.codec
        val capturedAudioTracks = audioPipeline?.activeAudioTrackCount ?: 0

        runBlocking(NonCancellable + Dispatchers.IO) {
            finalizeAndPersistCapture(
                captureFile = captureFile,
                elapsedMs = elapsedMs,
                config = config,
                settings = settings,
                activeCodec = activeCodec,
                capturedAudioTracks = capturedAudioTracks,
                reason = stopReasonNotice,
                suppressSavedNotification = false
            )
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private suspend fun finalizeAndPersistCapture(
        captureFile: File?,
        elapsedMs: Long,
        config: ResolvedVideoConfig?,
        settings: RecordingSettings,
        activeCodec: VideoCodec,
        capturedAudioTracks: Int,
        reason: String?,
        suppressSavedNotification: Boolean
    ) {
        val vPipeline = videoPipeline
        val aPipeline = audioPipeline
        val muxer = muxerCoordinator

        var muxerResult = MediaMuxerCoordinator.MuxerStopResult(
            wasStarted = false,
            videoSampleCount = 0L,
            error = null
        )

        try {
            // (1) Signal EOS to encoders
            runCatching { facecamSource?.stop() }
            facecamSource = null

            runCatching { vPipeline?.signalEndOfStream() }
                .onFailure { Log.w(TAG, "Video EOS signal warning", it) }
            runCatching { aPipeline?.signalEndOfStream() }
                .onFailure { Log.w(TAG, "Audio EOS signal warning", it) }

            // (2-3) Drain both until BUFFER_FLAG_END_OF_STREAM & stop/release codecs
            runCatching { aPipeline?.awaitDrainAndReleaseCodecs() }
                .onFailure { Log.w(TAG, "Audio drain/release warning", it) }
            runCatching { vPipeline?.drainToEosAndReleaseCodec() }
                .onFailure { Log.w(TAG, "Video drain/release warning", it) }

            // (4) muxer.stop() and release() inside try/finally
            if (muxer != null) {
                muxerResult = muxer.stopAndReleaseWithResult()
            }

            val fileLength = captureFile?.takeIf { it.exists() }?.length() ?: 0L
            if (muxerResult.error != null && !muxerResult.hasFrames) {
                val realReason = muxerResult.error?.localizedMessage ?: "Muxer failed before finalizing frames"
                Log.e(TAG, "Stop aborted: muxer error ($realReason)")
                val diag = buildSessionDiagnosticLog(
                    stage = "muxerStop",
                    errorSummary = realReason,
                    config = config,
                    settings = settings,
                    vPipeline = vPipeline,
                    aPipeline = aPipeline,
                    muxer = muxer,
                    muxerResult = muxerResult,
                    throwable = muxerResult.error ?: vPipeline?.lastPipelineError ?: lastStageException
                )
                controller.updateState(
                    RecorderState.Error(
                        message = "Could not save recording: $realReason",
                        preservedRawFilePath = captureFile?.takeIf { it.exists() && it.length() > 0L }?.absolutePath,
                        diagnosticLog = diag
                    )
                )
                return
            }

            if (muxerResult.videoSampleCount <= 0L || !muxerResult.wasStarted || captureFile == null || fileLength <= 0L) {
                val exactZeroReason = RecordingDiagnostics.determineZeroFrameReason(
                    virtualDisplayCreated = vPipeline?.virtualDisplayCreated ?: false,
                    projectionStoppedEarly = projectionStoppedEarly,
                    videoFormatChanged = vPipeline?.videoFormatChanged ?: false,
                    rawEncoderSamplesSeen = vPipeline?.rawEncoderSamplesSeen ?: 0L,
                    videoCodecName = vPipeline?.videoCodecName ?: activeCodec.label,
                    muxerError = muxerResult.error,
                    pipelineError = vPipeline?.lastPipelineError ?: lastStageException
                )
                val diag = buildSessionDiagnosticLog(
                    stage = "zeroFramesWritten",
                    errorSummary = exactZeroReason,
                    config = config,
                    settings = settings,
                    vPipeline = vPipeline,
                    aPipeline = aPipeline,
                    muxer = muxer,
                    muxerResult = muxerResult,
                    throwable = vPipeline?.lastPipelineError ?: muxerResult.error ?: lastStageException ?: aPipeline?.lastAudioError
                )
                controller.updateState(
                    RecorderState.Error(
                        message = exactZeroReason,
                        preservedRawFilePath = captureFile?.takeIf { it.exists() && it.length() > 0L }?.absolutePath,
                        diagnosticLog = diag
                    )
                )
                return
            }

            // (5-6) Validate via MediaMetadataRetriever & MediaExtractor + finalize MediaStore + insert Room
            val result = storageManager.saveTempFileToMediaStoreAndRoom(
                tempFile = captureFile,
                template = settings.filenameTemplate,
                captureLabel = settings.captureLabel,
                width = config?.width ?: 1920,
                height = config?.height ?: 1080,
                fps = config?.fps ?: settings.fps,
                bitrateBps = config?.bitrateBps ?: (settings.bitrateMbps * 1_000_000).toInt(),
                codec = activeCodec,
                fallbackDurationMs = elapsedMs,
                audioTrackCount = capturedAudioTracks,
                saveFolder = activeStorageSettings.saveFolder,
                resolutionLabel = settings.resolution.label,
                containerExtension = settings.container.extension,
                deleteRawOnSuccess = true
            )

            result.onSuccess { saved ->
                if (!suppressSavedNotification) {
                    postSavedNotification(
                        title = "Recording Saved",
                        body = reason ?: "${saved.displayName} saved to Movies/${activeStorageSettings.saveFolder}"
                    )
                }
                controller.updateState(RecorderState.Idle)
            }.onFailure { err ->
                val realReason = err.localizedMessage ?: err.javaClass.simpleName
                Log.e(TAG, "Save/validation failed (raw file preserved at ${captureFile.absolutePath}): $realReason", err)
                val diag = buildSessionDiagnosticLog(
                    stage = "mediaValidationAndSave",
                    errorSummary = realReason,
                    config = config,
                    settings = settings,
                    vPipeline = vPipeline,
                    aPipeline = aPipeline,
                    muxer = muxer,
                    muxerResult = muxerResult,
                    throwable = err
                )
                // Keep raw temp file intact per requirement
                controller.updateState(
                    RecorderState.Error(
                        message = "Recording validation failed (raw file preserved): $realReason",
                        preservedRawFilePath = captureFile.takeIf { it.exists() }?.absolutePath,
                        diagnosticLog = diag
                    )
                )
            }
        } catch (t: Throwable) {
            val realReason = t.localizedMessage ?: t.javaClass.simpleName
            Log.e(TAG, "Unexpected error during stop/save sequence: $realReason", t)
            val diag = buildSessionDiagnosticLog(
                stage = "finalizeAndPersistCapture",
                errorSummary = realReason,
                config = config,
                settings = settings,
                vPipeline = vPipeline,
                aPipeline = aPipeline,
                muxer = muxer,
                muxerResult = muxerResult,
                throwable = t
            )
            // Keep raw temp file intact per requirement
            controller.updateState(
                RecorderState.Error(
                    message = "Save failed (raw file preserved): $realReason",
                    preservedRawFilePath = captureFile?.takeIf { it.exists() }?.absolutePath,
                    diagnosticLog = diag
                )
            )
        } finally {
            runCatching { vPipeline?.releaseVirtualDisplay() }
            videoPipeline = null
            audioPipeline = null
            muxerCoordinator = null

            val projection = mediaProjection
            val callback = projectionCallback
            if (projection != null && callback != null) {
                runCatching { projection.unregisterCallback(callback) }
            }
            runCatching { projection?.stop() }
            mediaProjection = null
            projectionCallback = null
            clock = null
            tempFile = null
        }
    }

    private fun releaseSessionResources(): Boolean {
        runCatching { facecamSource?.stop() }
        facecamSource = null

        runCatching { audioPipeline?.stopAndRelease() }
        audioPipeline = null

        runCatching { videoPipeline?.signalEndOfStream() }
        runCatching { videoPipeline?.drainToEosAndReleaseCodec() }
        val finalized = runCatching { muxerCoordinator?.stopAndRelease() ?: false }.getOrDefault(false)
        muxerCoordinator = null
        runCatching { videoPipeline?.releaseVirtualDisplay() }
        videoPipeline = null

        val projection = mediaProjection
        val callback = projectionCallback
        if (projection != null && callback != null) {
            runCatching { projection.unregisterCallback(callback) }
        }
        runCatching { projection?.stop() }
        mediaProjection = null
        projectionCallback = null
        clock = null
        tempFile = null
        return finalized
    }

    private fun updateSavingNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(this, NotificationChannelManager.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Captura")
            .setContentText("Finalizing and verifying recording…")
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        manager.notify(NOTIFICATION_ID, notif)
    }

    private fun captureScreenshotDuringRecording() {
        val projection = mediaProjection ?: return
        if (!isSessionActive) return
        val (w, h, dpi) = readDisplayMetrics()
        val label = activeSettings.captureLabel
        serviceScope.launch {
            screenshotCaptureManager.captureFromProjection(
                projection = projection,
                width = w,
                height = h,
                densityDpi = dpi,
                captureLabel = label
            )
        }
    }

    private fun captureOneShotScreenshot(resultCode: Int, projectionData: Intent) {
        val notif = NotificationCompat.Builder(this, NotificationChannelManager.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Captura Screenshot")
            .setContentText("Capturing display frame...")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notif,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching {
            projectionManager?.getMediaProjection(resultCode, projectionData)
        }.onFailure {
            Log.e(TAG, "One-shot getMediaProjection failed", it)
        }.getOrNull()

        if (projection == null) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                Log.i(TAG, "One-shot MediaProjection stopped")
            }
        }
        projection.registerCallback(callback, mainHandler)

        val (w, h, dpi) = readDisplayMetrics()
        serviceScope.launch {
            try {
                val label = settingsRepository.recordingSettings.first().captureLabel
                delay(180L)
                screenshotCaptureManager.captureFromProjection(
                    projection = projection,
                    width = w,
                    height = h,
                    densityDpi = dpi,
                    captureLabel = label
                )
            } finally {
                runCatching { projection.unregisterCallback(callback) }
                runCatching { projection.stop() }
                ServiceCompat.stopForeground(this@ScreenRecordService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startShakeMonitoring() {
        stopShakeMonitoring()
        val detector = ShakeDetector(this) {
            mainHandler.post {
                if (isSessionActive) {
                    stopCaptureAndSave(reason = "Stopped by shake gesture", closeAfterStop = false)
                }
            }
        }
        shakeDetector = detector
        shakeObserverJob = serviceScope.launch {
            settingsRepository.overlayConfig.collect { cfg ->
                if (!isSessionActive) return@collect
                if (cfg.shakeToStopEnabled) {
                    detector.start(cfg.shakeSensitivityG)
                    detector.updateSensitivity(cfg.shakeSensitivityG)
                } else {
                    detector.stop()
                }
            }
        }
    }

    private fun stopShakeMonitoring() {
        shakeObserverJob?.cancel()
        shakeObserverJob = null
        shakeDetector?.stop()
        shakeDetector = null
    }

    private fun failAndStop(
        message: String,
        preservedRawFilePath: String? = null,
        stage: String = "preStart",
        throwable: Throwable? = null,
        prebuiltDiagnosticLog: String? = null
    ) {
        isSessionActive = false
        stopShakeMonitoring()
        val diag = prebuiltDiagnosticLog ?: buildSessionDiagnosticLog(
            stage = stage,
            errorSummary = message,
            config = resolvedConfig,
            settings = activeSettings,
            vPipeline = videoPipeline,
            aPipeline = audioPipeline,
            muxer = muxerCoordinator,
            muxerResult = null,
            throwable = throwable ?: lastStageException
        )
        controller.updateState(
            RecorderState.Error(
                message = message,
                preservedRawFilePath = preservedRawFilePath,
                diagnosticLog = diag
            )
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildSessionDiagnosticLog(
        stage: String,
        errorSummary: String,
        config: ResolvedVideoConfig?,
        settings: RecordingSettings,
        vPipeline: VideoEncoderPipeline?,
        aPipeline: AudioCapturePipeline?,
        muxer: MediaMuxerCoordinator?,
        muxerResult: MediaMuxerCoordinator.MuxerStopResult?,
        throwable: Throwable?
    ): String {
        val vMbps = (config?.bitrateBps ?: (settings.bitrateMbps * 1_000_000f).toInt()) / 1_000_000f
        val vMode = config?.bitrateMode ?: settings.bitrateMode
        val vWidth = config?.width ?: settings.customWidth
        val vHeight = config?.height ?: settings.customHeight
        val vFps = config?.fps ?: settings.fps
        val audioSummary = "${settings.audioSourceMode.label} (${settings.audioSampleRateHz} Hz)"
        val formatSummary = "${settings.container.label} ${vWidth}x${vHeight} @ ${vFps}fps, " +
            String.format(Locale.US, "%.1f", vMbps) + " Mbps ${vMode.label}, Audio: $audioSummary"

        val audioCodecDesc = buildString {
            val primary = aPipeline?.primaryCodecName ?: settings.audioSourceMode.label
            append(primary)
            aPipeline?.secondaryCodecName?.let { sec -> append(" + $sec") }
        }

        val vSamples = muxerResult?.videoSampleCount ?: muxer?.totalVideoSamples ?: 0L
        val aSamples = muxerResult?.audioSampleCount ?: muxer?.totalAudioSamples ?: 0L

        return RecordingDiagnostics.formatDiagnosticLog(
            CaptureDiagnosticSnapshot(
                stage = stage,
                errorSummary = errorSummary,
                videoCodecLabel = (vPipeline?.activeCodec ?: config?.codec ?: settings.codec).label,
                videoCodecName = vPipeline?.videoCodecName ?: settings.codec.mimeType,
                audioCodecName = audioCodecDesc,
                selectedFormatSummary = formatSummary,
                videoFramesWritten = vSamples,
                audioSamplesWritten = aSamples,
                rawEncoderSamplesSeen = vPipeline?.rawEncoderSamplesSeen ?: 0L,
                virtualDisplayCreated = vPipeline?.virtualDisplayCreated ?: false,
                videoFormatChanged = vPipeline?.videoFormatChanged ?: false,
                projectionStoppedEarly = projectionStoppedEarly,
                audioTimedOut = muxer?.wasAudioTimedOut ?: false,
                exceptionText = RecordingDiagnostics.formatThrowable(throwable)
            )
        )
    }

    private fun registerDisplayListener() {
        val displayManager = getSystemService(DisplayManager::class.java) ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId != Display.DEFAULT_DISPLAY || !isSessionActive) return
                val (w, h, dpi) = readDisplayMetrics()
                if (w != lastDisplayWidth || h != lastDisplayHeight) {
                    lastDisplayWidth = w
                    lastDisplayHeight = h
                    videoPipeline?.resizeDisplay(w, h, dpi)
                }
            }
        }
        displayListener = listener
        displayManager.registerDisplayListener(listener, mainHandler)
    }

    private fun unregisterDisplayListener() {
        val listener = displayListener ?: return
        getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(listener)
        displayListener = null
    }

    private fun readDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        val dpi = resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.maximumWindowMetrics.bounds
            Triple(bounds.width(), bounds.height(), dpi)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.getRealMetrics(metrics)
            Triple(
                metrics.widthPixels.takeIf { it > 0 } ?: 1080,
                metrics.heightPixels.takeIf { it > 0 } ?: 1920,
                dpi
            )
        }
    }

    private fun hasSufficientStorage(requiredBytes: Long): Boolean {
        return runCatching {
            val stats = StatFs(cacheDir.absolutePath)
            stats.availableBytes >= requiredBytes
        }.getOrDefault(true)
    }

    private fun updateNotification(isPaused: Boolean, elapsedMs: Long) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            NOTIFICATION_ID,
            buildNotification(
                isPaused = isPaused,
                elapsedMs = elapsedMs,
                captureLabel = activeSettings.captureLabel,
                showCloseAction = activeSettings.notificationCloseEnabled
            )
        )
    }

    private fun buildNotification(
        isPaused: Boolean,
        elapsedMs: Long,
        captureLabel: String,
        showCloseAction: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleActionIntent = PendingIntent.getService(
            this,
            1,
            if (isPaused) createResumeIntent(this) else createPauseIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopActionIntent = PendingIntent.getService(
            this,
            2,
            createStopIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val closeActionIntent = PendingIntent.getService(
            this,
            3,
            createCloseIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timerText = formatElapsed(elapsedMs)
        val statusText = if (isPaused) "Paused" else "Recording"
        val bodySummary = "$statusText • $captureLabel ($timerText)"

        val builder = NotificationCompat.Builder(this, NotificationChannelManager.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("$statusText • $captureLabel")
            .setContentText("Timer: $timerText")
            .setSubText(timerText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("$statusText • $captureLabel")
                    .bigText(
                        if (internalAudioSilentWarning) {
                            "$bodySummary — Internal audio is silent (5s+). Tap to switch to Mic mode."
                        } else {
                            "$bodySummary — Use controls below to Pause, Stop & Save, or Close."
                        }
                    )
                    .setSummaryText(timerText)
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                if (isPaused) R.drawable.ic_notif_play else R.drawable.ic_notif_pause,
                if (isPaused) "Resume" else "Pause",
                toggleActionIntent
            )
            .addAction(
                R.drawable.ic_notif_stop,
                "Stop",
                stopActionIntent
            )

        if (showCloseAction) {
            builder.addAction(
                R.drawable.ic_notif_close,
                "Close",
                closeActionIntent
            )
        }
        return builder.build()
    }

    private fun postSavedNotification(title: String, body: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, NotificationChannelManager.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()
        manager.notify(ALERT_NOTIFICATION_ID, notif)
    }

    private fun formatElapsed(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private fun postStandbyControlNotification(showCloseAction: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openAppIntent = PendingIntent.getActivity(
            this,
            20,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val startRecordIntent = PendingIntent.getActivity(
            this,
            21,
            ProjectionConsentActivity.createRecordIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val closeIntent = PendingIntent.getService(
            this,
            22,
            createCloseIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, NotificationChannelManager.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Captura Screen Recorder")
            .setContentText("Ready to record your screen")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("Captura Screen Recorder")
                    .bigText("Tap Start to begin screen recording or Close to dismiss controls.")
            )
            // Idle/standby notification must be swipe-dismissible
            .setOngoing(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(R.drawable.ic_notif_start, "Start", startRecordIntent)

        if (showCloseAction) {
            builder.addAction(R.drawable.ic_notif_close, "Close", closeIntent)
        }
        manager.notify(STANDBY_NOTIFICATION_ID, builder.build())
    }

    private fun dismissStandbyControlNotification() {
        getSystemService(NotificationManager::class.java)?.cancel(STANDBY_NOTIFICATION_ID)
    }

    companion object {
        private const val TAG = "ScreenRecordService"
        private const val NOTIFICATION_ID = 4001
        private const val ALERT_NOTIFICATION_ID = 4002
        private const val STANDBY_NOTIFICATION_ID = 4003

        private const val MIN_START_STORAGE_BYTES = 100L * 1024L * 1024L

        private const val ACTION_START = "com.brand.screenrec.action.START_CAPTURE"
        private const val ACTION_PAUSE = "com.brand.screenrec.action.PAUSE_CAPTURE"
        private const val ACTION_RESUME = "com.brand.screenrec.action.RESUME_CAPTURE"
        private const val ACTION_STOP = "com.brand.screenrec.action.STOP_CAPTURE"
        private const val ACTION_CLOSE = "com.brand.screenrec.action.CLOSE_CAPTURE"
        private const val ACTION_SWITCH_TO_MIC = "com.brand.screenrec.action.SWITCH_TO_MIC"
        private const val ACTION_SCREENSHOT = "com.brand.screenrec.action.CAPTURE_SCREENSHOT"
        private const val ACTION_ONE_SHOT_SCREENSHOT = "com.brand.screenrec.action.ONE_SHOT_SCREENSHOT"
        private const val ACTION_SHOW_STANDBY = "com.brand.screenrec.action.SHOW_STANDBY_NOTIFICATION"
        private const val ACTION_HIDE_STANDBY = "com.brand.screenrec.action.HIDE_STANDBY_NOTIFICATION"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        fun createStartIntent(
            context: Context,
            resultCode: Int,
            projectionData: Intent
        ): Intent = Intent(context, ScreenRecordService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_PROJECTION_DATA, projectionData)
        }

        fun createPauseIntent(context: Context): Intent =
            Intent(context, ScreenRecordService::class.java).apply { action = ACTION_PAUSE }

        fun createResumeIntent(context: Context): Intent =
            Intent(context, ScreenRecordService::class.java).apply { action = ACTION_RESUME }

        fun createStopIntent(context: Context): Intent =
            Intent(context, ScreenRecordService::class.java).apply { action = ACTION_STOP }

        fun createCloseIntent(context: Context): Intent =
            Intent(context, ScreenRecordService::class.java).apply { action = ACTION_CLOSE }

        fun createSwitchToMicIntent(context: Context): Intent =
            Intent(context, ScreenRecordService::class.java).apply { action = ACTION_SWITCH_TO_MIC }

        fun createScreenshotIntent(context: Context): Intent =
            Intent(context, ScreenRecordService::class.java).apply { action = ACTION_SCREENSHOT }

        fun createOneShotScreenshotIntent(
            context: Context,
            resultCode: Int,
            projectionData: Intent
        ): Intent = Intent(context, ScreenRecordService::class.java).apply {
            action = ACTION_ONE_SHOT_SCREENSHOT
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_PROJECTION_DATA, projectionData)
        }

        fun syncStandbyNotification(context: Context, enabled: Boolean) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                action = if (enabled) ACTION_SHOW_STANDBY else ACTION_HIDE_STANDBY
            }
            runCatching { context.startService(intent) }
        }
    }
}
