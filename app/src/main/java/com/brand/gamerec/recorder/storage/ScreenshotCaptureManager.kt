package com.brand.gamerec.recorder.storage

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.MediaType
import com.brand.gamerec.data.local.RecordingDao
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.overlay.model.OverlayEvent
import com.brand.gamerec.overlay.model.OverlayEventBus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Singleton
class ScreenshotCaptureManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val overlayEventBus: OverlayEventBus,
    private val recordingDao: RecordingDao
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @SuppressLint("WrongConstant")
    suspend fun captureFromProjection(
        projection: MediaProjection,
        width: Int,
        height: Int,
        densityDpi: Int,
        gameName: String
    ): Result<Uri> = withContext(ioDispatcher) {
        runCatching {
            val targetW = width.coerceAtLeast(1)
            val targetH = height.coerceAtLeast(1)
            val handlerThread = HandlerThread("CapturaScreenshot").apply { start() }
            val handler = Handler(handlerThread.looper)
            var imageReader: ImageReader? = null
            var virtualDisplay: VirtualDisplay? = null

            val bitmap = try {
                imageReader = ImageReader.newInstance(
                    targetW,
                    targetH,
                    PixelFormat.RGBA_8888,
                    2
                )

                val capturedBitmap = withTimeout(FRAME_TIMEOUT_MS) {
                    suspendCancellableCoroutine<Bitmap> { continuation ->
                        val handled = AtomicBoolean(false)
                        imageReader.setOnImageAvailableListener({ reader ->
                            if (handled.get()) return@setOnImageAvailableListener
                            val image = runCatching { reader.acquireLatestImage() }.getOrNull()
                                ?: return@setOnImageAvailableListener
                            try {
                                if (!handled.compareAndSet(false, true)) return@setOnImageAvailableListener
                                val plane = image.planes[0]
                                val buffer = plane.buffer
                                val pixelStride = plane.pixelStride
                                val rowStride = plane.rowStride
                                val rowPadding = (rowStride - pixelStride * targetW).coerceAtLeast(0)
                                val paddedWidth = targetW + rowPadding / pixelStride

                                val rawBitmap = Bitmap.createBitmap(
                                    paddedWidth,
                                    targetH,
                                    Bitmap.Config.ARGB_8888
                                )
                                rawBitmap.copyPixelsFromBuffer(buffer)

                                val cropped = if (paddedWidth != targetW) {
                                    Bitmap.createBitmap(rawBitmap, 0, 0, targetW, targetH).also {
                                        rawBitmap.recycle()
                                    }
                                } else {
                                    rawBitmap
                                }

                                if (continuation.isActive) {
                                    continuation.resume(cropped)
                                } else {
                                    cropped.recycle()
                                }
                            } catch (t: Throwable) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(t)
                                }
                            } finally {
                                image.close()
                            }
                        }, handler)

                        virtualDisplay = projection.createVirtualDisplay(
                            "CapturaScreenshotDisplay",
                            targetW,
                            targetH,
                            densityDpi.coerceAtLeast(160),
                            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                            imageReader.surface,
                            null,
                            handler
                        )

                        continuation.invokeOnCancellation {
                            imageReader.setOnImageAvailableListener(null, null)
                        }
                    }
                }
                capturedBitmap
            } finally {
                runCatching { imageReader?.setOnImageAvailableListener(null, null) }
                runCatching { virtualDisplay?.release() }
                runCatching { imageReader?.close() }
                runCatching { handlerThread.quitSafely() }
            }

            try {
                val savedUri = saveBitmapToPictures(bitmap, gameName)
                overlayEventBus.emit(OverlayEvent.FlashScreen)
                showToast("Screenshot saved to Pictures/Captura")
                savedUri
            } finally {
                bitmap.recycle()
            }
        }.onFailure { err ->
            Log.e(TAG, "Screenshot capture failed", err)
            showToast("Screenshot failed: ${err.localizedMessage ?: "unknown error"}")
        }
    }

    private suspend fun saveBitmapToPictures(bitmap: Bitmap, gameName: String): Uri {
        val safeGame = gameName
            .trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "Gameplay" }
        val now = Date()
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HHmmss", Locale.US).format(now)
        val displayName = "${safeGame}_Shot_${dateStr}_${timeStr}.png"
        val relativePath = "${Environment.DIRECTORY_PICTURES}/Captura"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.TITLE, displayName.removeSuffix(".png"))
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.IS_PENDING, 1)
            put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
            put(MediaStore.Images.Media.WIDTH, bitmap.width)
            put(MediaStore.Images.Media.HEIGHT, bitmap.height)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Unable to create MediaStore screenshot entry.")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("Failed to compress screenshot bitmap.")
                }
            } ?: throw IllegalStateException("Unable to open screenshot output stream.")

            val publish = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publish, null, null)
            val byteSize = runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
            }.getOrDefault(0L)
            recordingDao.upsert(
                RecordingEntity(
                    title = displayName.removeSuffix(".png"),
                    mediaUri = uri.toString(),
                    filePath = "$relativePath/$displayName",
                    thumbnailPath = uri.toString(),
                    durationMs = 0L,
                    sizeBytes = byteSize.coerceAtLeast(0L),
                    width = bitmap.width,
                    height = bitmap.height,
                    fps = 0,
                    bitrateBps = 0,
                    codec = "PNG",
                    gameName = gameName,
                    mediaType = MediaType.SCREENSHOT,
                    folderName = "Captura",
                    audioTrackCount = 0
                )
            )
            Log.i(TAG, "Saved screenshot '$displayName' -> $uri")
            return uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    private fun showToast(text: String) {
        mainHandler.post {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val TAG = "ScreenshotCapture"
        const val FRAME_TIMEOUT_MS = 2_500L
    }
}
