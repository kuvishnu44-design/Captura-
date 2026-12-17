package com.brand.gamerec.recorder.service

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
import com.brand.gamerec.MainActivity
import com.brand.gamerec.R
import com.brand.gamerec.core.di.ApplicationScope
import com.brand.gamerec.core.notifications.NotificationChannelManager
import com.brand.gamerec.recorder.capabilities.DeviceCapabilityInspector
import com.brand.gamerec.recorder.capabilities.ResolvedVideoConfig
import com.brand.gamerec.recorder.controller.DefaultRecorderController
import com.brand.gamerec.recorder.controller.RecorderState
import androidx.compose.ui.graphics.toArgb
import com.brand.gamerec.recorder.engine.AudioCapturePipeline
import com.brand.gamerec.recorder.engine.FacecamOffscreenSource
import com.brand.gamerec.recorder.engine.MediaMuxerCoordinator
import com.brand.gamerec.recorder.engine.MonotonicTimestampClock
import com.brand.gamerec.recorder.engine.ShakeDetector
import com.brand.gamerec.recorder.engine.VideoEncoderPipeline
import com.brand.gamerec.recorder.storage.RecordingStorageManager
import com.brand.gamerec.recorder.storage.ScreenshotCaptureManager
import com.brand.gamerec.recorder.ui.ProjectionConsentActivity
import com.brand.gamerec.settings.AudioSourceMode
import com.brand.gamerec.settings.RecordingSettings
import com.brand.gamerec.settings.SettingsRepository
import com.brand.gamerec.settings.StorageSettings
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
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

    private var tickerJob: Job? = null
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
                // Consume and remove single-use extra immediately
                intent.removeExtra(EXTRA_PROJECTION_DATA)

                if (resultCode != Activity.RESULT_OK || projectionData == null) {
                    failAndStop("MediaProjection consent was not granted.")
                } else {
                    startCaptureSession(resultCode, projectionData)
                }
            }

            ACTION_PAUSE -> pauseCapture()
            ACTION_RESUME -> resumeCapture()
            ACTION_STOP -> stopCaptureAndSave(reason = null)
            ACTION_SCREENSHOT -> captureScreenshotDuringRecording()
            ACTION_SHOW_STANDBY -> {
                postStandbyControlNotification()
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
            stopCaptureAndSaveSync(stopReasonNotice = "Capture saved before app closed")
        }
    }

    override fun onDestroy() {
        unregisterDisplayListener()
        stopShakeMonitoring()
        if (isSessionActive) {
            Log.w(TAG, "Service destroyed while recording; finalizing partial capture safely")
            stopCaptureAndSaveSync(stopReasonNotice = "Capture saved on service shutdown")
        }
        super.onDestroy()
    }

    private fun startCaptureSession(resultCode: Int, projectionData: Intent) {
        if (isSessionActive) {
            Log.w(TAG, "Capture session already active; ignoring duplicate start")
            return
        }

        // Check minimum free storage before starting
        if (!hasSufficientStorage(MIN_START_STORAGE_BYTES)) {
            failAndStop("Low storage: free up at least 100 MB before recording.")
            return
        }

        val hasAudioPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val preSettings = runBlocking { settingsRepository.recordingSettings.first() }
        val useFacecam = preSettings.facecamEnabled && hasCameraPerm

        dismissStandbyControlNotification()

        // CRITICAL Android 14+ requirement: call startForeground(mediaProjection) BEFORE getMediaProjection()
        var fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (hasAudioPerm) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (useFacecam) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(isPaused = false, elapsedMs = 0L, gameName = preSettings.activeGameName),
            fgsType
        )

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching {
            projectionManager?.getMediaProjection(resultCode, projectionData)
        }.onFailure {
            Log.e(TAG, "getMediaProjection failed", it)
        }.getOrNull()

        if (projection == null) {
            failAndStop("Screen capture token expired. Please tap Record to grant consent again.")
            return
        }

        isStopping.set(false)
        isSessionActive = true
        mediaProjection = projection

        // CRITICAL Android 14+ requirement: register MediaProjection.Callback BEFORE createVirtualDisplay()
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                Log.w(TAG, "MediaProjection.Callback.onStop triggered by system")
                stopCaptureAndSave(reason = "System ended screen capture — partial clip saved")
            }
        }
        projectionCallback = callback
        projection.registerCallback(callback, mainHandler)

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

                val themeAccentArgb = settingsRepository.themeConfig.first().activeAccentColor.toArgb()
                val recordingFacecam = if (useFacecam) {
                    FacecamOffscreenSource(this@ScreenRecordService, themeAccentArgb).also {
                        facecamSource = it
                        it.start()
                    }
                } else {
                    null
                }

                val vPipeline = VideoEncoderPipeline(
                    config = videoConfig,
                    densityDpi = dpi,
                    clock = sharedClock,
                    muxerCoordinator = muxer,
                    facecamCorner = if (recordingFacecam != null) settings.facecamCorner else null,
                    facecamBitmapProvider = recordingFacecam?.let { src -> { src.latestBitmap } },
                    onPipelineError = { err ->
                        stopCaptureAndSave(
                            reason = "Encoder interrupted (${err.localizedMessage ?: "error"}) — partial clip saved"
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

                vPipeline.start(projection)
                aPipeline.start(projection)

                registerDisplayListener()
                startShakeMonitoring()
                controller.updateState(
                    RecorderState.Recording(
                        elapsedMs = 0L,
                        activeGameName = settings.activeGameName,
                        isInternalAudioSilentWarning = false
                    )
                )
                startTickerLoop()
                Log.i(TAG, "Capture session live for '${settings.activeGameName}'")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize capture pipelines", t)
                releaseSessionResources()
                failAndStop(t.localizedMessage ?: "Failed to initialize hardware encoder.")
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
                activeGameName = activeSettings.activeGameName
            )
        )
        updateNotification(isPaused = true, elapsedMs = elapsed)
        Log.i(TAG, "Capture paused at ${elapsed}ms")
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
                activeGameName = activeSettings.activeGameName,
                isInternalAudioSilentWarning = internalAudioSilentWarning
            )
        )
        updateNotification(isPaused = false, elapsedMs = elapsed)
        Log.i(TAG, "Capture resumed at ${elapsed}ms")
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
                                activeGameName = activeSettings.activeGameName
                            )
                        )
                        updateNotification(isPaused = true, elapsedMs = elapsed)
                    } else {
                        controller.updateState(
                            RecorderState.Recording(
                                elapsedMs = elapsed,
                                activeGameName = activeSettings.activeGameName,
                                isInternalAudioSilentWarning = internalAudioSilentWarning
                            )
                        )
                        updateNotification(isPaused = false, elapsedMs = elapsed)
                    }
                }

                // Check phone call state with zero extra permissions
                val audioMode = audioManager?.mode
                val inCall = audioMode == AudioManager.MODE_IN_CALL ||
                    audioMode == AudioManager.MODE_RINGTONE
                if (activeSettings.pauseOnIncomingCall) {
                    if (inCall && !(clock?.isPaused ?: false)) {
                        Log.i(TAG, "Incoming call detected (mode=$audioMode); pausing capture")
                        pausedByIncomingCall = true
                        pauseCapture()
                    } else if (!inCall && pausedByIncomingCall && (clock?.isPaused == true)) {
                        Log.i(TAG, "Call ended; resuming capture automatically")
                        pausedByIncomingCall = false
                        resumeCapture()
                    }
                }

                // Check low storage every 5 seconds when auto-stop is enabled
                if (activeSettings.autoStopLowStorageEnabled && tickCount % 5 == 0) {
                    val thresholdBytes = activeSettings.lowStorageThresholdMb.coerceAtLeast(50) * 1024L * 1024L
                    if (!hasSufficientStorage(thresholdBytes)) {
                        Log.w(TAG, "Low storage threshold reached mid-recording; saving partial clip")
                        stopCaptureAndSave(reason = "Low storage — partial capture saved")
                        break
                    }
                }

                tickCount++
                delay(1_000L)
            }
        }
    }

    private fun stopCaptureAndSave(reason: String?) {
        if (!isStopping.compareAndSet(false, true)) return
        isSessionActive = false
        tickerJob?.cancel()
        tickerJob = null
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
                    reason = reason
                )
            } finally {
                withContext(Dispatchers.Main) {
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
                reason = stopReasonNotice
            )
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private suspend fun finalizeAndPersistCapture(
        captureFile: File?,
        elapsedMs: Long,
        config: ResolvedVideoConfig?,
        settings: RecordingSettings,
        activeCodec: com.brand.gamerec.settings.VideoCodec,
        capturedAudioTracks: Int,
        reason: String?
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
            // (1) Signal end-of-stream to video encoder (signalEndOfInputStream) and audio encoder
            Log.i(TAG, "Stop Step 1: Signaling EOS to video & audio encoders (reason=$reason)")
            runCatching { facecamSource?.stop() }
                .onFailure { Log.w(TAG, "Facecam stop warning", it) }
            facecamSource = null

            runCatching { vPipeline?.signalEndOfStream() }
                .onFailure { Log.w(TAG, "Video EOS signal warning", it) }
            runCatching { aPipeline?.signalEndOfStream() }
                .onFailure { Log.w(TAG, "Audio EOS signal warning", it) }

            // (2) Drain both until BUFFER_FLAG_END_OF_STREAM & (3) Stop and release codecs
            Log.i(TAG, "Stop Steps 2-3: Draining encoders to BUFFER_FLAG_END_OF_STREAM and releasing codecs")
            runCatching { aPipeline?.awaitDrainAndReleaseCodecs() }
                .onFailure { Log.w(TAG, "Audio drain/release warning", it) }
            runCatching { vPipeline?.drainToEosAndReleaseCodec() }
                .onFailure { Log.w(TAG, "Video drain/release warning", it) }

            // (4) muxer.stop() and release() inside try/finally, only if muxer was started
            Log.i(TAG, "Stop Step 4: Stopping & releasing MediaMuxer")
            if (muxer != null) {
                muxerResult = muxer.stopAndReleaseWithResult()
            }

            // Guard against zero-frame or empty recordings before MediaStore/Room insert
            val fileLength = captureFile?.takeIf { it.exists() }?.length() ?: 0L
            if (muxerResult.error != null && !muxerResult.hasFrames) {
                val realReason = muxerResult.error?.localizedMessage ?: "Muxer failed before finalizing frames"
                Log.e(TAG, "Stop aborted: muxer error ($realReason)")
                runCatching { captureFile?.delete() }
                controller.updateState(RecorderState.Error(message = "Could not save recording: $realReason"))
                return
            }

            if (muxerResult.videoSampleCount <= 0L || !muxerResult.wasStarted || captureFile == null || fileLength <= 0L) {
                Log.w(
                    TAG,
                    "Zero-frame guard triggered (wasStarted=${muxerResult.wasStarted}, " +
                        "videoSamples=${muxerResult.videoSampleCount}, fileBytes=$fileLength)"
                )
                runCatching { captureFile?.delete() }
                val message = reason?.let {
                    "$it (no video frames were captured)"
                } ?: "Recording stopped with zero captured frames. Check screen capture permissions and try again."
                controller.updateState(RecorderState.Error(message = message))
                return
            }

            // (5) Clear IS_PENDING and finalize MediaStore entry & (6) Insert Room record
            Log.i(TAG, "Stop Steps 5-6: Finalizing MediaStore entry & inserting Room record (${fileLength}B, ${muxerResult.videoSampleCount} frames)")
            val result = storageManager.saveTempFileToMediaStoreAndRoom(
                tempFile = captureFile,
                template = settings.filenameTemplate,
                gameName = settings.activeGameName,
                width = config?.width ?: 1920,
                height = config?.height ?: 1080,
                fps = config?.fps ?: settings.fps,
                bitrateBps = config?.bitrateBps ?: (settings.bitrateMbps * 1_000_000).toInt(),
                codec = activeCodec,
                fallbackDurationMs = elapsedMs,
                audioTrackCount = capturedAudioTracks,
                saveFolder = activeStorageSettings.saveFolder,
                resolutionLabel = settings.resolution.label,
                containerExtension = settings.container.extension
            )

            result.onSuccess { saved ->
                postSavedNotification(
                    title = "Clip Saved",
                    body = reason ?: "${saved.displayName} saved to Movies/${activeStorageSettings.saveFolder}"
                )
                controller.updateState(RecorderState.Idle)
            }.onFailure { err ->
                val realReason = err.localizedMessage ?: err.javaClass.simpleName
                Log.e(TAG, "Stop Steps 5-6 failed: $realReason", err)
                runCatching { captureFile.delete() }
                controller.updateState(
                    RecorderState.Error(message = "Save failed: $realReason")
                )
            }
        } catch (t: Throwable) {
            val realReason = t.localizedMessage ?: t.javaClass.simpleName
            Log.e(TAG, "Unexpected error during stop/save sequence: $realReason", t)
            runCatching { captureFile?.delete() }
            controller.updateState(
                RecorderState.Error(message = "Save failed: $realReason")
            )
        } finally {
            // (7) Stop VirtualDisplay, MediaProjection, and clear session references
            Log.i(TAG, "Stop Step 7: Releasing VirtualDisplay, MediaProjection, and service session")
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
            .setContentText("Saving…")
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
        val gameName = activeSettings.activeGameName
        serviceScope.launch {
            screenshotCaptureManager.captureFromProjection(
                projection = projection,
                width = w,
                height = h,
                densityDpi = dpi,
                gameName = gameName
            )
        }
    }

    private fun captureOneShotScreenshot(resultCode: Int, projectionData: Intent) {
        // Android 14+ requires active mediaProjection foreground service BEFORE getMediaProjection()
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
                val gameName = settingsRepository.recordingSettings.first().activeGameName
                // Brief settle delay so system consent sheet finishes dismissing
                delay(180L)
                screenshotCaptureManager.captureFromProjection(
                    projection = projection,
                    width = w,
                    height = h,
                    densityDpi = dpi,
                    gameName = gameName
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
                    stopCaptureAndSave(reason = "Stopped by shake gesture")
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

    private fun failAndStop(message: String) {
        isSessionActive = false
        stopShakeMonitoring()
        controller.updateState(RecorderState.Error(message = message))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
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
                gameName = activeSettings.activeGameName
            )
        )
    }

    private fun buildNotification(
        isPaused: Boolean,
        elapsedMs: Long,
        gameName: String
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

        val timerText = formatElapsed(elapsedMs)
        val statusPrefix = if (isPaused) "PAUSED" else "REC"

        return NotificationCompat.Builder(this, NotificationChannelManager.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("$statusPrefix • $gameName")
            .setContentText("Elapsed $timerText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                if (isPaused) "Resume" else "Pause",
                toggleActionIntent
            )
            .addAction(
                0,
                "Stop",
                stopActionIntent
            )
            .build()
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

    private fun postStandbyControlNotification() {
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
        val notif = NotificationCompat.Builder(this, NotificationChannelManager.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Captura Ready")
            .setContentText("Start screen capture anytime from the notification shade")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(0, "Start", startRecordIntent)
            .build()
        manager.notify(STANDBY_NOTIFICATION_ID, notif)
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
        private const val MIN_RUNNING_STORAGE_BYTES = 60L * 1024L * 1024L

        private const val ACTION_START = "com.brand.gamerec.action.START_CAPTURE"
        private const val ACTION_PAUSE = "com.brand.gamerec.action.PAUSE_CAPTURE"
        private const val ACTION_RESUME = "com.brand.gamerec.action.RESUME_CAPTURE"
        private const val ACTION_STOP = "com.brand.gamerec.action.STOP_CAPTURE"
        private const val ACTION_SCREENSHOT = "com.brand.gamerec.action.CAPTURE_SCREENSHOT"
        private const val ACTION_ONE_SHOT_SCREENSHOT = "com.brand.gamerec.action.ONE_SHOT_SCREENSHOT"
        private const val ACTION_SHOW_STANDBY = "com.brand.gamerec.action.SHOW_STANDBY_NOTIFICATION"
        private const val ACTION_HIDE_STANDBY = "com.brand.gamerec.action.HIDE_STANDBY_NOTIFICATION"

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
