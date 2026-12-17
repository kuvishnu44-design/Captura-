package com.brand.screenrec.recorder.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.brand.screenrec.core.di.IoDispatcher
import com.brand.screenrec.data.local.RecordingDao
import com.brand.screenrec.data.local.RecordingEntity
import com.brand.screenrec.settings.FilenameTemplateParser
import com.brand.screenrec.settings.VideoCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class SavedRecordingResult(
    val entityId: Long,
    val mediaUri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long
)

@Singleton
class RecordingStorageManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recordingDao: RecordingDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    fun createTempCaptureFile(): File {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        return File(dir, "capture_${System.currentTimeMillis()}.mp4")
    }

    fun formatFileName(
        template: String,
        captureLabel: String = "Screen",
        resolutionLabel: String = "1080p",
        fps: Int = 60,
        extension: String = "mp4",
        now: Date = Date()
    ): String {
        return FilenameTemplateParser.parse(
            template = template,
            captureLabel = captureLabel,
            resolutionLabel = resolutionLabel,
            fps = fps,
            extension = extension,
            now = now
        )
    }

    /**
     * Validates [tempFile] with MediaMetadataRetriever & MediaExtractor, publishes to MediaStore
     * (clearing IS_PENDING), re-validates the published URI, and inserts into Room.
     * IMPORTANT: If validation or saving fails, [tempFile] is intentionally KEPT on disk so the
     * user never loses the raw recording.
     */
    suspend fun saveTempFileToMediaStoreAndRoom(
        tempFile: File,
        template: String,
        captureLabel: String,
        width: Int,
        height: Int,
        fps: Int,
        bitrateBps: Int,
        codec: VideoCodec,
        fallbackDurationMs: Long,
        audioTrackCount: Int = 1,
        saveFolder: String = "Captura",
        resolutionLabel: String = "1080p",
        containerExtension: String = "mp4",
        deleteRawOnSuccess: Boolean = true
    ): Result<SavedRecordingResult> = withContext(ioDispatcher) {
        runCatching {
            val rawValidation = MediaValidator.validateFile(tempFile)
            if (!rawValidation.isValid) {
                throw IllegalStateException(
                    "${rawValidation.failureReason ?: "Invalid recording file."} Raw file kept at: ${tempFile.absolutePath}"
                )
            }

            val cleanExt = containerExtension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "mp4" }
            val displayName = formatFileName(
                template = template,
                captureLabel = captureLabel,
                resolutionLabel = resolutionLabel,
                fps = fps,
                extension = cleanExt
            )
            val titleWithoutExt = displayName.substringBeforeLast('.')

            val resolvedDurationMs = rawValidation.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
            val resolvedWidth = rawValidation.width.takeIf { it > 0 } ?: width
            val resolvedHeight = rawValidation.height.takeIf { it > 0 } ?: height
            val thumbnailPath = extractThumbnail(tempFile, titleWithoutExt)

            val cleanFolder = FilenameTemplateParser.sanitizeSegment(saveFolder, fallback = "Captura")
            val relativePath = if (cleanFolder.equals("Captura", ignoreCase = true)) {
                "${Environment.DIRECTORY_MOVIES}/Captura"
            } else {
                "${Environment.DIRECTORY_MOVIES}/Captura/$cleanFolder"
            }
            val mimeType = when (cleanExt) {
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                else -> "video/mp4"
            }
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.TITLE, titleWithoutExt)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Video.Media.IS_PENDING, 1)
                put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
                put(MediaStore.Video.Media.DURATION, resolvedDurationMs)
                put(MediaStore.Video.Media.WIDTH, resolvedWidth)
                put(MediaStore.Video.Media.HEIGHT, resolvedHeight)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create MediaStore entry in $relativePath. Raw file kept at: ${tempFile.absolutePath}")

            try {
                Log.i(TAG, "Copying temp recording (${tempFile.length()}B) to MediaStore $relativePath/$displayName")
                resolver.openOutputStream(uri)?.use { outStream ->
                    FileInputStream(tempFile).use { inStream ->
                        inStream.copyTo(outStream, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)

                val publishedCheck = MediaValidator.validateContentUri(context, uri)
                if (!publishedCheck.isValid) {
                    throw IllegalStateException(
                        "Published recording failed verification (${publishedCheck.failureReason}). Raw file kept at: ${tempFile.absolutePath}"
                    )
                }
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw IllegalStateException(
                    t.localizedMessage ?: "Failed to finalize MediaStore entry. Raw file kept at: ${tempFile.absolutePath}",
                    t
                )
            }

            val sizeBytes = tempFile.length()
            val entityId = recordingDao.upsert(
                RecordingEntity(
                    title = titleWithoutExt,
                    mediaUri = uri.toString(),
                    filePath = "$relativePath/$displayName",
                    thumbnailPath = thumbnailPath,
                    durationMs = resolvedDurationMs,
                    sizeBytes = sizeBytes,
                    width = resolvedWidth,
                    height = resolvedHeight,
                    fps = fps,
                    bitrateBps = bitrateBps,
                    codec = codec.label,
                    captureLabel = captureLabel,
                    folderName = cleanFolder,
                    audioTrackCount = audioTrackCount
                )
            )

            if (deleteRawOnSuccess) {
                runCatching { tempFile.delete() }
            }
            Log.i(TAG, "Saved & verified '$displayName' (${sizeBytes}B, ${resolvedDurationMs}ms, tracks=${rawValidation.trackCount}) -> $uri")

            SavedRecordingResult(
                entityId = entityId,
                mediaUri = uri,
                displayName = displayName,
                durationMs = resolvedDurationMs,
                sizeBytes = sizeBytes
            )
        }
    }

    private fun extractThumbnail(videoFile: File, baseName: String): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val bitmap = retriever.getFrameAtTime(
                500_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.getFrameAtTime(0L)
            if (bitmap != null) {
                val thumbDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                val thumbFile = File(thumbDir, "${baseName}_${System.currentTimeMillis()}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                bitmap.recycle()
                thumbFile.absolutePath
            } else {
                null
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Thumbnail generation failed", t)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private companion object {
        const val TAG = "RecordingStorage"
    }
}
