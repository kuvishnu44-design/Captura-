package com.brand.screenrec.recorder.trim

import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.brand.screenrec.R
import com.brand.screenrec.core.notifications.NotificationChannelManager
import com.brand.screenrec.data.local.MediaType
import com.brand.screenrec.data.local.RecordingDao
import com.brand.screenrec.data.local.RecordingEntity
import com.brand.screenrec.recorder.storage.MediaValidator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@HiltWorker
class MediaExportWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val recordingDao: RecordingDao
) : CoroutineWorker(appContext, params) {

    private val mainHandler = Handler(Looper.getMainLooper())

    override suspend fun doWork(): Result {
        val recordingId = inputData.getLong(KEY_RECORDING_ID, -1L)
        val startMs = inputData.getLong(KEY_START_MS, 0L)
        val endMs = inputData.getLong(KEY_END_MS, 0L)
        val modeName = inputData.getString(KEY_EXPORT_MODE) ?: TrimExportMode.LOSSLESS.name
        val mode = TrimExportMode.entries.firstOrNull { it.name == modeName } ?: TrimExportMode.LOSSLESS
        val replaceOriginal = inputData.getBoolean(KEY_REPLACE_ORIGINAL, false) && mode != TrimExportMode.GIF

        val source = recordingDao.getById(recordingId)
            ?: return Result.failure(workDataOf(KEY_ERROR to "Original clip no longer exists."))

        val sourceUri = Uri.parse(source.mediaUri)
        val effectiveEndMs = if (endMs > startMs) endMs else source.durationMs.coerceAtLeast(1_000L)

        setForeground(createForegroundInfo(0, "Preparing ${mode.label}..."))
        setProgress(workDataOf(KEY_PROGRESS to 0))

        val tempDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
        val ext = if (mode == TrimExportMode.GIF) "gif" else "mp4"
        val tempOutput = File(tempDir, "export_${System.currentTimeMillis()}.$ext")

        return try {
            when (mode) {
                TrimExportMode.LOSSLESS -> {
                    withContext(Dispatchers.IO) {
                        LosslessMediaTrimmer.trim(
                            context = appContext,
                            sourceUri = sourceUri,
                            outputFile = tempOutput,
                            startMs = startMs,
                            endMs = effectiveEndMs,
                            onProgress = { pct -> reportProgress((pct * 90f).toInt(), "Trimming clip...") },
                            isCancelled = { isStopped }
                        )
                    }
                }

                TrimExportMode.REENCODE,
                TrimExportMode.COMPRESSED_720P -> {
                    runMedia3TransformerExport(
                        sourceUri = sourceUri,
                        outputFile = tempOutput,
                        startMs = startMs,
                        endMs = effectiveEndMs,
                        compress720p = mode == TrimExportMode.COMPRESSED_720P
                    )
                }

                TrimExportMode.GIF -> {
                    withContext(Dispatchers.IO) {
                        AnimatedGifExporter.exportGif(
                            context = appContext,
                            sourceUri = sourceUri,
                            outputFile = tempOutput,
                            startMs = startMs,
                            endMs = effectiveEndMs,
                            onProgress = { pct -> reportProgress((pct * 92f).toInt(), "Encoding GIF frames...") },
                            isCancelled = { isStopped }
                        )
                    }
                }
            }

            if (isStopped) {
                runCatching { tempOutput.delete() }
                return Result.failure(workDataOf(KEY_ERROR to "Export cancelled."))
            }

            if (mode != TrimExportMode.GIF) {
                val validation = MediaValidator.validateFile(tempOutput)
                if (!validation.isValid) {
                    return Result.failure(
                        workDataOf(
                            KEY_ERROR to "${validation.failureReason ?: "Exported file is invalid."} Raw file kept at ${tempOutput.absolutePath}"
                        )
                    )
                }
            }

            reportProgress(95, "Saving to library...")
            val outputId = publishExportResult(
                source = source,
                tempOutput = tempOutput,
                mode = mode,
                replaceOriginal = replaceOriginal,
                fallbackDurationMs = (effectiveEndMs - startMs).coerceAtLeast(0L)
            )
            reportProgress(100, "Export complete")

            Result.success(
                workDataOf(
                    KEY_OUTPUT_RECORDING_ID to outputId,
                    KEY_EXPORT_MODE to mode.name
                )
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Media export failed (raw file retained if present: ${tempOutput.absolutePath})", t)
            Result.failure(workDataOf(KEY_ERROR to (t.localizedMessage ?: "Export failed.")))
        }
    }

    private suspend fun runMedia3TransformerExport(
        sourceUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        compress720p: Boolean
    ) {
        val clippedItem = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs.coerceAtLeast(0L))
                    .setEndPositionMs(endMs.coerceAtLeast(startMs + 250L))
                    .build()
            )
            .build()

        val videoEffects: List<Effect> = if (compress720p) {
            listOf(Presentation.createForHeight(720))
        } else {
            emptyList()
        }

        val editedItem = EditedMediaItem.Builder(clippedItem)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        suspendCancellableCoroutine { continuation ->
            val finished = AtomicBoolean(false)
            val progressHolder = ProgressHolder()
            var transformerRef: Transformer? = null

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (finished.compareAndSet(false, true) && continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    if (finished.compareAndSet(false, true) && continuation.isActive) {
                        continuation.resumeWithException(exportException)
                    }
                }
            }

            mainHandler.post {
                val builder = Transformer.Builder(appContext)
                    .addListener(listener)

                if (compress720p) {
                    val encoderFactory = DefaultEncoderFactory.Builder(appContext)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder()
                                .setBitrate(3_500_000)
                                .build()
                        )
                        .build()
                    builder.setEncoderFactory(encoderFactory)
                }

                val transformer = builder.build()
                transformerRef = transformer
                transformer.start(editedItem, outputFile.absolutePath)

                val poller = object : Runnable {
                    override fun run() {
                        if (finished.get()) return
                        if (isStopped) {
                            transformer.cancel()
                            if (finished.compareAndSet(false, true) && continuation.isActive) {
                                continuation.resumeWithException(InterruptedException("Cancelled"))
                            }
                            return
                        }
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            reportProgress(
                                progressHolder.progress.coerceIn(0, 94),
                                if (compress720p) "Compressing 720p..." else "Re-encoding trim..."
                            )
                        }
                        mainHandler.postDelayed(this, 350L)
                    }
                }
                mainHandler.postDelayed(poller, 350L)
            }

            continuation.invokeOnCancellation {
                mainHandler.post { runCatching { transformerRef?.cancel() } }
            }
        }
    }

    private suspend fun publishExportResult(
        source: RecordingEntity,
        tempOutput: File,
        mode: TrimExportMode,
        replaceOriginal: Boolean,
        fallbackDurationMs: Long
    ): Long = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        if (replaceOriginal && Uri.parse(source.mediaUri).scheme == "content") {
            val existingUri = Uri.parse(source.mediaUri)
            val replaced = runCatching {
                resolver.openOutputStream(existingUri, "wt")?.use { out ->
                    FileInputStream(tempOutput).use { inp -> inp.copyTo(out, 64 * 1024) }
                } != null
            }.getOrDefault(false)

            if (replaced) {
                val meta = extractMeta(tempOutput, fallbackDurationMs, source.width, source.height)
                val size = tempOutput.length()
                recordingDao.updateClipMetrics(
                    id = source.id,
                    sizeBytes = size,
                    durationMs = meta.first,
                    width = meta.second,
                    height = meta.third,
                    isTrimmed = true
                )
                runCatching { tempOutput.delete() }
                return@withContext source.id
            }
        }

        val suffix = when (mode) {
            TrimExportMode.GIF -> "gif"
            TrimExportMode.COMPRESSED_720P -> "720p"
            TrimExportMode.LOSSLESS,
            TrimExportMode.REENCODE -> "trim"
        }
        val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
        val baseTitle = "${source.title}_${suffix}_$stamp"

        if (mode == TrimExportMode.GIF) {
            val displayName = "$baseTitle.gif"
            val relPath = "${Environment.DIRECTORY_PICTURES}/Captura"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.TITLE, baseTitle)
                put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
                put(MediaStore.Images.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to insert GIF into MediaStore.")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempOutput).use { inp -> inp.copyTo(out, 64 * 1024) }
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)

            val sizeBytes = tempOutput.length()
            runCatching { tempOutput.delete() }

            return@withContext recordingDao.upsert(
                RecordingEntity(
                    title = baseTitle,
                    mediaUri = uri.toString(),
                    filePath = "$relPath/$displayName",
                    thumbnailPath = uri.toString(),
                    durationMs = fallbackDurationMs,
                    sizeBytes = sizeBytes,
                    width = 420,
                    height = 236,
                    fps = 10,
                    bitrateBps = 0,
                    codec = "GIF",
                    captureLabel = source.captureLabel,
                    mediaType = MediaType.SCREENSHOT,
                    folderName = "Captura",
                    audioTrackCount = 0,
                    isTrimmed = true
                )
            )
        } else {
            val displayName = "$baseTitle.mp4"
            val relPath = "${Environment.DIRECTORY_MOVIES}/Captura"
            val meta = extractMeta(tempOutput, fallbackDurationMs, source.width, source.height)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.TITLE, baseTitle)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Video.Media.IS_PENDING, 1)
                put(MediaStore.Video.Media.DURATION, meta.first)
                put(MediaStore.Video.Media.WIDTH, meta.second)
                put(MediaStore.Video.Media.HEIGHT, meta.third)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to insert trimmed video into MediaStore.")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempOutput).use { inp -> inp.copyTo(out, 64 * 1024) }
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)

            val sizeBytes = tempOutput.length()
            runCatching { tempOutput.delete() }

            return@withContext recordingDao.upsert(
                RecordingEntity(
                    title = baseTitle,
                    mediaUri = uri.toString(),
                    filePath = "$relPath/$displayName",
                    thumbnailPath = null,
                    durationMs = meta.first,
                    sizeBytes = sizeBytes,
                    width = meta.second,
                    height = meta.third,
                    fps = source.fps,
                    bitrateBps = if (mode == TrimExportMode.COMPRESSED_720P) 3_500_000 else source.bitrateBps,
                    codec = if (mode == TrimExportMode.COMPRESSED_720P) "H.264" else source.codec,
                    captureLabel = source.captureLabel,
                    mediaType = MediaType.VIDEO,
                    folderName = source.folderName,
                    audioTrackCount = if (mode == TrimExportMode.LOSSLESS) source.audioTrackCount else 1,
                    isTrimmed = true
                )
            )
        }
    }

    private fun extractMeta(
        file: File,
        fallbackDurationMs: Long,
        fallbackWidth: Int,
        fallbackHeight: Int
    ): Triple<Long, Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: fallbackDurationMs
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: fallbackWidth
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: fallbackHeight
            Triple(d, w, h)
        } catch (_: Throwable) {
            Triple(fallbackDurationMs, fallbackWidth, fallbackHeight)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun reportProgress(pct: Int, statusText: String) {
        setProgressAsync(workDataOf(KEY_PROGRESS to pct, KEY_STATUS to statusText))
        setForegroundAsync(createForegroundInfo(pct, statusText))
    }

    private fun createForegroundInfo(progressPct: Int, statusText: String): ForegroundInfo {
        val cancelIntent = WorkManager.getInstance(appContext).createCancelPendingIntent(id)
        val notification = NotificationCompat.Builder(appContext, NotificationChannelManager.CHANNEL_EXPORT)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Captura Export")
            .setContentText(statusText)
            .setProgress(100, progressPct.coerceIn(0, 100), progressPct == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_notif_close, "Cancel", cancelIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                EXPORT_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(EXPORT_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "MediaExportWorker"
        private const val EXPORT_NOTIFICATION_ID = 4201

        const val KEY_RECORDING_ID = "key_recording_id"
        const val KEY_START_MS = "key_start_ms"
        const val KEY_END_MS = "key_end_ms"
        const val KEY_EXPORT_MODE = "key_export_mode"
        const val KEY_REPLACE_ORIGINAL = "key_replace_original"

        const val KEY_PROGRESS = "key_progress"
        const val KEY_STATUS = "key_status"
        const val KEY_OUTPUT_RECORDING_ID = "key_output_recording_id"
        const val KEY_ERROR = "key_error"
    }
}
