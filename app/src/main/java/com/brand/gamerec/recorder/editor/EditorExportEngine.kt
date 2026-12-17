package com.brand.gamerec.recorder.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.TextPaint
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.MediaType
import com.brand.gamerec.data.local.RecordingDao
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.recorder.storage.RecordingStorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

data class EditorExportOutput(
    val entityId: Long,
    val mediaUri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int
)

data class ExtractedAudioOutput(
    val mediaUri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

data class CapturedFrameOutput(
    val entityId: Long,
    val mediaUri: Uri,
    val displayName: String
)

@OptIn(UnstableApi::class)
@Singleton
class EditorExportEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recordingDao: RecordingDao,
    private val storageManager: RecordingStorageManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    /**
     * Exports a full edited [EditorProject] with Media3 [Transformer], [Composition],
     * and [Effects] according to [ExportConfig], finalizing MediaStore (`IS_PENDING = 0`)
     * and inserting a new Room [RecordingEntity].
     */
    suspend fun exportProject(
        project: EditorProject,
        baseEntity: RecordingEntity,
        exportConfig: ExportConfig,
        onProgress: (Int) -> Unit
    ): Result<EditorExportOutput> = runCatching {
        val outDir = File(context.cacheDir, "editor_exports").apply { mkdirs() }
        val tempOutFile = File(outDir, "export_${System.currentTimeMillis()}.mp4")
        val bitmapsToRecycle = mutableListOf<Bitmap>()

        try {
            val (targetW, targetH) = exportConfig.resolveOutputDimensions(baseEntity.width, baseEntity.height)
            val composition = buildComposition(
                project = project,
                targetWidth = targetW,
                targetHeight = targetH,
                targetFps = exportConfig.fps,
                bitmapsToRecycle = bitmapsToRecycle
            )

            runTransformerOnMain(
                composition = composition,
                outputPath = tempOutFile.absolutePath,
                videoMimeType = exportConfig.codec.mimeType,
                videoBitrateBps = (exportConfig.bitrateMbps * 1_000_000f).roundToInt(),
                audioBitrateBps = exportConfig.audioBitrateKbps * 1_000,
                audioOnly = false,
                onProgress = onProgress
            )

            withContext(ioDispatcher) {
                if (!tempOutFile.exists() || tempOutFile.length() == 0L) {
                    throw IllegalStateException("Exported file is empty.")
                }

                val saved = storageManager.saveTempFileToMediaStoreAndRoom(
                    tempFile = tempOutFile,
                    template = "{game}_{res}_{fps}fps_edit_{date}_{time}",
                    gameName = baseEntity.gameName,
                    width = targetW,
                    height = targetH,
                    fps = exportConfig.fps,
                    bitrateBps = (exportConfig.bitrateMbps * 1_000_000f).roundToInt(),
                    codec = exportConfig.codec,
                    fallbackDurationMs = project.effectiveDurationMs,
                    audioTrackCount = if (project.muted && project.musicUri == null) 0 else 1,
                    saveFolder = baseEntity.folderName,
                    resolutionLabel = if (exportConfig.resolution == ExportResolution.CUSTOM) {
                        "${targetW}x$targetH"
                    } else {
                        exportConfig.resolution.label
                    },
                    containerExtension = "mp4"
                ).getOrThrow()

                recordingDao.updateClipMetrics(
                    id = saved.entityId,
                    sizeBytes = saved.sizeBytes,
                    durationMs = saved.durationMs,
                    width = targetW,
                    height = targetH,
                    isTrimmed = true
                )

                EditorExportOutput(
                    entityId = saved.entityId,
                    mediaUri = saved.mediaUri,
                    displayName = saved.displayName,
                    durationMs = saved.durationMs,
                    sizeBytes = saved.sizeBytes,
                    width = targetW,
                    height = targetH
                )
            }
        } finally {
            bitmapsToRecycle.forEach { bmp -> if (!bmp.isRecycled) bmp.recycle() }
            runCatching { tempOutFile.delete() }
        }
    }

    /**
     * Extracts audio track(s) from the edited timeline as an M4A (AAC) file saved in Music/Captura.
     */
    suspend fun extractAudio(
        project: EditorProject,
        baseTitle: String,
        onProgress: (Int) -> Unit = {}
    ): Result<ExtractedAudioOutput> = runCatching {
        val outDir = File(context.cacheDir, "audio_extracts").apply { mkdirs() }
        val tempAudioFile = File(outDir, "audio_${System.currentTimeMillis()}.m4a")
        try {
            val sequenceItems = project.segments.map { seg ->
                val clippedItem = MediaItem.Builder()
                    .setUri(Uri.parse(seg.uri))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(seg.trimStartMs.coerceAtLeast(0L))
                            .setEndPositionMs(seg.trimEndMs.coerceAtLeast(seg.trimStartMs + 250L))
                            .build()
                    )
                    .build()

                val audioProcessors = buildAudioProcessors(project)
                EditedMediaItem.Builder(clippedItem)
                    .setRemoveVideo(true)
                    .setRemoveAudio(false)
                    .setEffects(Effects(audioProcessors, emptyList()))
                    .build()
            }

            val seq = EditedMediaItemSequence.Builder(sequenceItems).build()
            val composition = Composition.Builder(listOf(seq)).build()

            runTransformerOnMain(
                composition = composition,
                outputPath = tempAudioFile.absolutePath,
                videoMimeType = null,
                videoBitrateBps = 0,
                audioBitrateBps = 192_000,
                audioOnly = true,
                onProgress = onProgress
            )

            withContext(ioDispatcher) {
                if (!tempAudioFile.exists() || tempAudioFile.length() == 0L) {
                    throw IllegalStateException("Audio extraction produced an empty file (clip may have no audio track).")
                }

                val safeTitle = baseTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "captura" }
                val displayName = "${safeTitle}_audio_${System.currentTimeMillis() % 10000}.m4a"
                val relativePath = "${Environment.DIRECTORY_MUSIC}/Captura"

                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.TITLE, displayName.substringBeforeLast('.'))
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Unable to create Music/Captura entry.")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(tempAudioFile).use { input ->
                            input.copyTo(out, 64 * 1024)
                        }
                    } ?: throw IllegalStateException("Unable to open audio output stream.")

                    resolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                        null,
                        null
                    )
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }

                ExtractedAudioOutput(
                    mediaUri = uri,
                    displayName = displayName,
                    sizeBytes = tempAudioFile.length()
                )
            }
        } finally {
            runCatching { tempAudioFile.delete() }
        }
    }

    /**
     * Captures the video frame at [segmentUri] + [positionMs], applies active crop/rotation/filter,
     * saves PNG to Pictures/Captura, and inserts a Room SCREENSHOT entry.
     */
    suspend fun captureScreenshotFrame(
        segmentUri: Uri,
        positionMs: Long,
        project: EditorProject,
        gameName: String
    ): Result<CapturedFrameOutput> = withContext(ioDispatcher) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            val rawBitmap = try {
                retriever.setDataSource(context, segmentUri)
                retriever.getFrameAtTime(
                    (positionMs * 1_000L).coerceAtLeast(0L),
                    MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: retriever.getFrameAtTime(0L)
                ?: throw IllegalStateException("Unable to decode frame at ${positionMs}ms.")
            } finally {
                runCatching { retriever.release() }
            }

            val processed = applySoftwareTransformAndFilter(rawBitmap, project)
            if (processed !== rawBitmap && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }

            val cleanName = "frame_${System.currentTimeMillis()}.png"
            val relativePath = "${Environment.DIRECTORY_PICTURES}/Captura"
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, cleanName)
                put(MediaStore.Images.Media.TITLE, cleanName.substringBeforeLast('.'))
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
                put(MediaStore.Images.Media.WIDTH, processed.width)
                put(MediaStore.Images.Media.HEIGHT, processed.height)
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create Pictures/Captura entry.")

            var byteCount = 0L
            try {
                val thumbDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                val thumbFile = File(thumbDir, "shot_${System.currentTimeMillis()}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    processed.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }

                resolver.openOutputStream(uri)?.use { out ->
                    processed.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: throw IllegalStateException("Unable to write PNG frame.")

                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null
                )
                byteCount = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }?.coerceAtLeast(0L) ?: 0L

                val entityId = recordingDao.upsert(
                    RecordingEntity(
                        title = cleanName.substringBeforeLast('.'),
                        mediaUri = uri.toString(),
                        filePath = "$relativePath/$cleanName",
                        thumbnailPath = thumbFile.absolutePath,
                        durationMs = 0L,
                        sizeBytes = byteCount,
                        width = processed.width,
                        height = processed.height,
                        fps = 0,
                        bitrateBps = 0,
                        codec = "PNG",
                        gameName = gameName,
                        mediaType = MediaType.SCREENSHOT,
                        folderName = "Captura",
                        audioTrackCount = 0
                    )
                )

                CapturedFrameOutput(
                    entityId = entityId,
                    mediaUri = uri,
                    displayName = cleanName
                )
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            } finally {
                if (!processed.isRecycled) processed.recycle()
            }
        }
    }

    private fun buildComposition(
        project: EditorProject,
        targetWidth: Int,
        targetHeight: Int,
        targetFps: Int,
        bitmapsToRecycle: MutableList<Bitmap>
    ): Composition {
        val totalDurationUs = project.effectiveDurationMs * 1_000L

        val videoEffects = buildList<Effect> {
            // 1. Crop (convert 0..1 top-left UI coords to Media3 NDC [-1..1] where y=+1 is top, y=-1 is bottom)
            if (!project.crop.isIdentity) {
                val leftNdc = (project.crop.leftFraction.coerceIn(0f, 0.85f) * 2f) - 1f
                val rightNdc = (project.crop.rightFraction.coerceIn(0.15f, 1f) * 2f) - 1f
                val topNdc = 1f - (project.crop.topFraction.coerceIn(0f, 0.85f) * 2f)
                val bottomNdc = 1f - (project.crop.bottomFraction.coerceIn(0.15f, 1f) * 2f)
                if (rightNdc > leftNdc + 0.05f && topNdc > bottomNdc + 0.05f) {
                    add(Crop(leftNdc, rightNdc, bottomNdc, topNdc))
                }
            }

            // 2. Rotate & Flip
            if (project.rotationDegrees != 0 || project.flipHorizontal || project.flipVertical) {
                add(
                    ScaleAndRotateTransformation.Builder()
                        .setRotationDegrees(project.rotationDegrees.toFloat())
                        .setScale(
                            if (project.flipHorizontal) -1f else 1f,
                            if (project.flipVertical) -1f else 1f
                        )
                        .build()
                )
            }

            // 3. Color Filters (Brightness, Contrast, Saturation)
            if (project.filter.brightness != 0f) {
                add(Brightness(project.filter.brightness.coerceIn(-0.9f, 0.9f)))
            }
            if (project.filter.contrast != 0f) {
                add(Contrast(project.filter.contrast.coerceIn(-0.9f, 0.9f)))
            }
            if (project.filter.saturation != 0f) {
                add(
                    HslAdjustment.Builder()
                        .adjustSaturation((project.filter.saturation * 100f).coerceIn(-100f, 100f))
                        .build()
                )
            }

            // 4. Text & Sticker Overlays
            val textureOverlays = buildList<TextureOverlay> {
                project.textOverlays.forEach { textItem ->
                    val bmp = renderTextOverlayBitmap(textItem)
                    bitmapsToRecycle.add(bmp)
                    val anchorX = (textItem.xFraction * 2f) - 1f
                    val anchorY = 1f - (textItem.yFraction * 2f)
                    val settings = OverlaySettings.Builder()
                        .setBackgroundFrameAnchor(anchorX.coerceIn(-0.9f, 0.9f), anchorY.coerceIn(-0.9f, 0.9f))
                        .setOverlayFrameAnchor(0f, 0f)
                        .setScale(textItem.scale.coerceIn(0.4f, 2.5f), textItem.scale.coerceIn(0.4f, 2.5f))
                        .build()
                    add(BitmapOverlay.createStaticBitmapOverlay(bmp, settings))
                }
                project.stickers.forEach { sticker ->
                    val bmp = renderEmojiBitmap(sticker.emoji)
                    bitmapsToRecycle.add(bmp)
                    val anchorX = (sticker.xFraction * 2f) - 1f
                    val anchorY = 1f - (sticker.yFraction * 2f)
                    val settings = OverlaySettings.Builder()
                        .setBackgroundFrameAnchor(anchorX.coerceIn(-0.9f, 0.9f), anchorY.coerceIn(-0.9f, 0.9f))
                        .setOverlayFrameAnchor(0f, 0f)
                        .setScale(sticker.scale.coerceIn(0.4f, 2.8f), sticker.scale.coerceIn(0.4f, 2.8f))
                        .build()
                    add(BitmapOverlay.createStaticBitmapOverlay(bmp, settings))
                }
            }
            if (textureOverlays.isNotEmpty()) {
                add(OverlayEffect(textureOverlays))
            }

            // 5. Fade In / Fade Out video curve
            if (project.fadeInMs > 0 || project.fadeOutMs > 0) {
                add(
                    FadeRgbMatrixEffect(
                        fadeInUs = project.fadeInMs * 1_000L,
                        fadeOutUs = project.fadeOutMs * 1_000L,
                        totalDurationUs = totalDurationUs
                    )
                )
            }

            // 6. Presentation resolution scaling
            add(
                Presentation.createForWidthAndHeight(
                    targetWidth,
                    targetHeight,
                    Presentation.LAYOUT_SCALE_TO_FIT
                )
            )
        }

        val audioProcessors = buildAudioProcessors(project)
        val speedFactor = project.speed.coerceIn(0.25f, 4.0f)

        val primaryEditedItems = project.segments.map { seg ->
            val clippedItem = MediaItem.Builder()
                .setUri(Uri.parse(seg.uri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(seg.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(seg.trimEndMs.coerceAtLeast(seg.trimStartMs + 250L))
                        .build()
                )
                .build()

            val itemAudio = mutableListOf<AudioProcessor>()
            val itemVideo = mutableListOf<Effect>()
            if (kotlin.math.abs(speedFactor - 1f) > 0.01f) {
                val speedPair = Effects.createExperimentalSpeedChangingEffect(object : SpeedProvider {
                    override fun getSpeed(presentationTimeUs: Long): Float = speedFactor
                    override fun getNextSpeedChangeTimeUs(presentationTimeUs: Long): Long = Long.MAX_VALUE
                })
                itemAudio.add(speedPair.first)
                itemVideo.add(speedPair.second)
            }
            itemAudio.addAll(audioProcessors)
            itemVideo.addAll(videoEffects)

            EditedMediaItem.Builder(clippedItem)
                .setFrameRate(targetFps)
                .setRemoveAudio(project.muted && project.musicUri == null)
                .setEffects(Effects(itemAudio, itemVideo))
                .build()
        }

        val primarySeq = EditedMediaItemSequence.Builder(primaryEditedItems).build()
        val sequences = mutableListOf(primarySeq)

        val musicUri = project.musicUri?.takeIf { it.isNotBlank() }
        if (musicUri != null) {
            val musicDurationMs = project.effectiveDurationMs
            val musicClip = MediaItem.Builder()
                .setUri(Uri.parse(musicUri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(musicDurationMs)
                        .build()
                )
                .build()
            val musicProcessor = GainFadeAudioProcessor(
                gain = project.musicVolume.coerceIn(0f, 2f),
                fadeInUs = project.fadeInMs * 1_000L,
                fadeOutUs = project.fadeOutMs * 1_000L,
                totalDurationUs = musicDurationMs * 1_000L
            )
            val musicItem = EditedMediaItem.Builder(musicClip)
                .setRemoveVideo(true)
                .setEffects(Effects(listOf(musicProcessor), emptyList()))
                .build()
            sequences.add(EditedMediaItemSequence.Builder(listOf(musicItem)).build())
        }

        return Composition.Builder(sequences).build()
    }

    private fun buildAudioProcessors(project: EditorProject): List<AudioProcessor> {
        val avgGain = if (project.muted) {
            0f
        } else {
            ((project.internalVolume + project.micVolume) * 0.5f).coerceIn(0f, 2f)
        }
        val needsGainOrFade = kotlin.math.abs(avgGain - 1f) > 0.01f ||
            project.fadeInMs > 0 ||
            project.fadeOutMs > 0
        if (!needsGainOrFade) return emptyList()

        return listOf(
            GainFadeAudioProcessor(
                gain = avgGain,
                fadeInUs = project.fadeInMs * 1_000L,
                fadeOutUs = project.fadeOutMs * 1_000L,
                totalDurationUs = project.effectiveDurationMs * 1_000L
            )
        )
    }

    private suspend fun runTransformerOnMain(
        composition: Composition,
        outputPath: String,
        videoMimeType: String?,
        videoBitrateBps: Int,
        audioBitrateBps: Int,
        audioOnly: Boolean,
        onProgress: (Int) -> Unit
    ) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Unit> { cont ->
                val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(true)
                    .setRequestedAudioEncoderSettings(
                        AudioEncoderSettings.Builder()
                            .setBitrate(audioBitrateBps.coerceIn(64_000, 320_000))
                            .build()
                    )
                if (!audioOnly && videoBitrateBps > 0) {
                    encoderFactoryBuilder.setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(videoBitrateBps)
                            .build()
                    )
                }

                val builder = Transformer.Builder(context)
                    .setLooper(Looper.getMainLooper())
                    .setAudioMimeType(MediaFormat.MIMETYPE_AUDIO_AAC)
                    .setEncoderFactory(encoderFactoryBuilder.build())
                if (audioOnly) {
                    builder.setRemoveVideo(true)
                } else if (!videoMimeType.isNullOrBlank()) {
                    builder.setVideoMimeType(videoMimeType)
                }

                val mainHandler = Handler(Looper.getMainLooper())
                val progressHolder = ProgressHolder()
                var pollRunnable: Runnable? = null

                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        pollRunnable?.let { mainHandler.removeCallbacks(it) }
                        onProgress(100)
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        pollRunnable?.let { mainHandler.removeCallbacks(it) }
                        Log.e(TAG, "Media3 Transformer export failed", exportException)
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                }

                val transformer = builder.addListener(listener).build()

                val runnable = object : Runnable {
                    override fun run() {
                        if (!cont.isActive) return
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(progressHolder.progress.coerceIn(0, 99))
                        }
                        mainHandler.postDelayed(this, 200L)
                    }
                }
                pollRunnable = runnable

                cont.invokeOnCancellation {
                    mainHandler.post {
                        mainHandler.removeCallbacks(runnable)
                        runCatching { transformer.cancel() }
                    }
                }

                transformer.start(composition, outputPath)
                mainHandler.postDelayed(runnable, 200L)
            }
        }
    }

    private fun applySoftwareTransformAndFilter(src: Bitmap, project: EditorProject): Bitmap {
        var current = src

        // Crop
        if (!project.crop.isIdentity) {
            val left = (project.crop.leftFraction * current.width).roundToInt().coerceIn(0, current.width - 2)
            val top = (project.crop.topFraction * current.height).roundToInt().coerceIn(0, current.height - 2)
            val right = (project.crop.rightFraction * current.width).roundToInt().coerceIn(left + 2, current.width)
            val bottom = (project.crop.bottomFraction * current.height).roundToInt().coerceIn(top + 2, current.height)
            current = Bitmap.createBitmap(current, left, top, right - left, bottom - top)
        }

        // Rotate / Flip
        if (project.rotationDegrees != 0 || project.flipHorizontal || project.flipVertical) {
            val matrix = android.graphics.Matrix().apply {
                postScale(
                    if (project.flipHorizontal) -1f else 1f,
                    if (project.flipVertical) -1f else 1f
                )
                postRotate(project.rotationDegrees.toFloat())
            }
            val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
            if (current !== src) current.recycle()
            current = rotated
        }

        // Filter
        if (!project.filter.isNeutral) {
            val filtered = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(filtered)
            val cm = buildColorMatrix(project.filter)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
            }
            canvas.drawBitmap(current, 0f, 0f, paint)
            if (current !== src) current.recycle()
            current = filtered
        }

        return current
    }

    private fun renderTextOverlayBitmap(item: EditorTextOverlay): Bitmap {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.colorHex.toInt()
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 3f, AndroidColor.argb(200, 0, 0, 0))
        }
        val textWidth = textPaint.measureText(item.text.ifBlank { "Captura" }).coerceAtLeast(40f)
        val fm = textPaint.fontMetrics
        val textHeight = (fm.descent - fm.ascent).coerceAtLeast(48f)
        val padH = 28f
        val padV = 16f
        val bmpW = (textWidth + padH * 2).roundToInt().coerceAtLeast(64)
        val bmpH = (textHeight + padV * 2).roundToInt().coerceAtLeast(48)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (item.hasPillBackground) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(175, 10, 14, 27)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = AndroidColor.argb(210, 0, 240, 255)
            }
            val rect = RectF(2f, 2f, bmpW - 2f, bmpH - 2f)
            canvas.drawRoundRect(rect, 22f, 22f, bgPaint)
            canvas.drawRoundRect(rect, 22f, 22f, borderPaint)
        }

        canvas.drawText(item.text, padH, padV - fm.ascent, textPaint)
        return bitmap
    }

    private fun renderEmojiBitmap(emoji: String): Bitmap {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 110f
            color = AndroidColor.WHITE
        }
        val w = paint.measureText(emoji).coerceAtLeast(96f)
        val fm = paint.fontMetrics
        val h = (fm.descent - fm.ascent).coerceAtLeast(96f)
        val bmpW = (w + 24f).roundToInt()
        val bmpH = (h + 24f).roundToInt()
        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawText(emoji, 12f, 12f - fm.ascent, paint)
        return bitmap
    }

    /**
     * Time-varying RgbMatrix multiplying RGB channels by a smooth fade-in / fade-out envelope.
     */
    private class FadeRgbMatrixEffect(
        private val fadeInUs: Long,
        private val fadeOutUs: Long,
        private val totalDurationUs: Long
    ) : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val inFactor = if (fadeInUs > 0L) {
                (presentationTimeUs.toFloat() / fadeInUs.toFloat()).coerceIn(0f, 1f)
            } else 1f
            val remainingUs = (totalDurationUs - presentationTimeUs).coerceAtLeast(0L)
            val outFactor = if (fadeOutUs > 0L) {
                (remainingUs.toFloat() / fadeOutUs.toFloat()).coerceIn(0f, 1f)
            } else 1f
            val m = minOf(inFactor, outFactor)
            return floatArrayOf(
                m, 0f, 0f, 0f,
                0f, m, 0f, 0f,
                0f, 0f, m, 0f,
                0f, 0f, 0f, 1f
            )
        }
    }

    /**
     * PCM-16 AudioProcessor applying gain/mute and smooth fade-in / fade-out envelopes.
     */
    private class GainFadeAudioProcessor(
        private val gain: Float,
        private val fadeInUs: Long,
        private val fadeOutUs: Long,
        private val totalDurationUs: Long
    ) : BaseAudioProcessor() {

        private var processedFrames = 0L

        override fun onConfigure(
            inputAudioFormat: androidx.media3.common.audio.AudioProcessor.AudioFormat
        ): androidx.media3.common.audio.AudioProcessor.AudioFormat {
            if (inputAudioFormat.encoding != androidx.media3.common.C.ENCODING_PCM_16BIT) {
                throw androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
            }
            return inputAudioFormat
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val remaining = inputBuffer.remaining()
            if (remaining == 0) return

            val out = replaceOutputBuffer(remaining)
            val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
            val channels = inputAudioFormat.channelCount.coerceAtLeast(1)

            while (inputBuffer.remaining() >= 2 * channels) {
                val frameTimeUs = (processedFrames * 1_000_000L) / sampleRate
                val fadeIn = if (fadeInUs > 0L) (frameTimeUs.toFloat() / fadeInUs).coerceIn(0f, 1f) else 1f
                val fadeOut = if (fadeOutUs > 0L) {
                    ((totalDurationUs - frameTimeUs).coerceAtLeast(0L).toFloat() / fadeOutUs).coerceIn(0f, 1f)
                } else 1f
                val factor = (gain * minOf(fadeIn, fadeOut)).coerceIn(0f, 2f)

                for (ch in 0 until channels) {
                    val sample = inputBuffer.short
                    val scaled = (sample * factor).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    out.putShort(scaled)
                }
                processedFrames++
            }
            out.flip()
        }

        override fun onFlush() {
            processedFrames = 0L
        }

        override fun onReset() {
            processedFrames = 0L
        }
    }

    companion object {
        private const val TAG = "EditorExportEngine"

        fun buildColorMatrix(filter: ColorFilterConfig): ColorMatrix {
            val contrastScale = (1f + filter.contrast).coerceIn(0.2f, 2.0f)
            val translate = (filter.brightness * 255f) + (128f * (1f - contrastScale))
            val bcMatrix = ColorMatrix(
                floatArrayOf(
                    contrastScale, 0f, 0f, 0f, translate,
                    0f, contrastScale, 0f, 0f, translate,
                    0f, 0f, contrastScale, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            val satMatrix = ColorMatrix().apply {
                setSaturation((1f + filter.saturation).coerceIn(0f, 2.2f))
            }
            bcMatrix.postConcat(satMatrix)
            return bcMatrix
        }
    }
}
