package com.brand.screenrec.recorder.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Offscreen CameraX front-camera source for recording-time Facecam composition.
 * Publishes rotated front-camera bitmaps for both [EglFacecamCompositor] and
 * [FacecamLiveFrameBridge] (floating preview), while handling permission denied or
 * camera-busy errors gracefully without ever crashing recording.
 */
class FacecamOffscreenSource(
    private val context: Context,
    private val liveFrameBridge: FacecamLiveFrameBridge? = null,
    private val onCameraUnavailable: ((String) -> Unit)? = null
) {
    private val latestFrame = AtomicReference<Bitmap?>(null)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var analysisExecutor: ExecutorService? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var lifecycleOwner: InternalLifecycleOwner? = null
    private val started = AtomicBoolean(false)

    val latestBitmap: Bitmap?
        get() = latestFrame.get()

    fun start() {
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCameraPerm) {
            Log.w(TAG, "CAMERA permission not granted; recording continues without Facecam")
            onCameraUnavailable?.invoke("Camera permission denied; continuing screen recording without Facecam.")
            return
        }

        if (!started.compareAndSet(false, true)) return
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "CapturaFacecamAnalysis")
        }
        analysisExecutor = executor

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (!started.get()) return@addListener
                runCatching {
                    val provider = providerFuture.get()
                    if (!provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        Log.w(TAG, "No front camera available; skipping offscreen facecam")
                        onCameraUnavailable?.invoke("Front camera unavailable; continuing without Facecam.")
                        return@runCatching
                    }
                    cameraProvider = provider

                    val owner = InternalLifecycleOwner()
                    owner.moveToStarted()
                    lifecycleOwner = owner

                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(480, 360),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()

                    val analysis = ImageAnalysis.Builder()
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setResolutionSelector(resolutionSelector)
                        .build()

                    analysis.setAnalyzer(executor) { imageProxy ->
                        try {
                            val rawBitmap = imageProxy.toBitmap()
                            val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
                            val oriented = rotateIfNeeded(rawBitmap, rotation)
                            if (oriented !== rawBitmap) {
                                rawBitmap.recycle()
                            }
                            latestFrame.getAndSet(oriented)?.recycle()
                            liveFrameBridge?.publishFrameIfDue(oriented)
                        } catch (t: Throwable) {
                            Log.w(TAG, "Facecam frame conversion warning", t)
                        } finally {
                            imageProxy.close()
                        }
                    }

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        owner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        analysis
                    )
                    Log.i(TAG, "Offscreen facecam CameraX ImageAnalysis started")
                }.onFailure { err ->
                    Log.w(TAG, "Camera unavailable/busy for Facecam; continuing screen recording safely", err)
                    started.set(false)
                    onCameraUnavailable?.invoke(
                        "Camera busy or unavailable (${err.localizedMessage ?: "error"}); recording continues without Facecam."
                    )
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun stop() {
        val wasStarted = started.getAndSet(false)
        mainHandler.post {
            runCatching { cameraProvider?.unbindAll() }
            cameraProvider = null
            runCatching { lifecycleOwner?.moveToDestroyed() }
            lifecycleOwner = null
        }
        runCatching { analysisExecutor?.shutdownNow() }
        analysisExecutor = null
        latestFrame.getAndSet(null)?.recycle()
        liveFrameBridge?.clear()
        if (wasStarted) {
            Log.i(TAG, "Offscreen facecam stopped")
        }
    }

    private fun rotateIfNeeded(src: Bitmap, rotationDegrees: Float): Bitmap {
        if (rotationDegrees == 0f) return src
        val matrix = Matrix().apply { postRotate(rotationDegrees) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private class InternalLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry

        fun moveToStarted() {
            registry.currentState = Lifecycle.State.STARTED
        }

        fun moveToDestroyed() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    private companion object {
        const val TAG = "FacecamOffscreenSource"
    }
}
