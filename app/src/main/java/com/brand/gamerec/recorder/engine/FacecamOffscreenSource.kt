package com.brand.gamerec.recorder.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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
 * Offscreen CameraX front-camera source for recording-only Facecam composition.
 * Requires zero overlay windows or PreviewView so it works seamlessly in No-Overlay Mode.
 */
class FacecamOffscreenSource(
    private val context: Context,
    private val accentBorderColorArgb: Int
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
                        Log.w(TAG, "No front camera detected; skipping offscreen facecam")
                        return@runCatching
                    }
                    cameraProvider = provider

                    val owner = InternalLifecycleOwner()
                    owner.moveToStarted()
                    lifecycleOwner = owner

                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(320, 320),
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
                            val processed = cropCircularFacecam(
                                src = rawBitmap,
                                rotationDegrees = rotation,
                                borderColorArgb = accentBorderColorArgb
                            )
                            if (rawBitmap !== processed) {
                                rawBitmap.recycle()
                            }
                            latestFrame.getAndSet(processed)?.recycle()
                        } catch (t: Throwable) {
                            Log.w(TAG, "Facecam frame conversion error", t)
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
                    Log.w(TAG, "Failed to bind offscreen facecam camera", err)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun stop() {
        if (!started.compareAndSet(true, false)) return
        mainHandler.post {
            runCatching { cameraProvider?.unbindAll() }
            cameraProvider = null
            runCatching { lifecycleOwner?.moveToDestroyed() }
            lifecycleOwner = null
        }
        runCatching { analysisExecutor?.shutdownNow() }
        analysisExecutor = null
        latestFrame.getAndSet(null)?.recycle()
        Log.i(TAG, "Offscreen facecam stopped")
    }

    private fun cropCircularFacecam(
        src: Bitmap,
        rotationDegrees: Float,
        borderColorArgb: Int
    ): Bitmap {
        val matrix = Matrix().apply {
            if (rotationDegrees != 0f) {
                postRotate(rotationDegrees)
            }
            // Mirror horizontally so front camera feels natural
            postScale(-1f, 1f)
        }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        val outSize = FACECAM_TEX_SIZE_PX
        val output = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val radius = outSize / 2f

        val minDim = minOf(rotated.width, rotated.height)
        val cropX = (rotated.width - minDim) / 2
        val cropY = (rotated.height - minDim) / 2
        val square = Bitmap.createBitmap(rotated, cropX, cropY, minDim, minDim)
        if (rotated !== src) rotated.recycle()

        val scaled = Bitmap.createScaledBitmap(square, outSize, outSize, true)
        if (square !== scaled) square.recycle()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(radius, radius, radius - 4f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        scaled.recycle()

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = borderColorArgb
        }
        canvas.drawCircle(radius, radius, radius - 3f, ringPaint)
        return output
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
        const val FACECAM_TEX_SIZE_PX = 256
    }
}
