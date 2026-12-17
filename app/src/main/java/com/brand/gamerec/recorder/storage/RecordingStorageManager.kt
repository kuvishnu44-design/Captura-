package com.brand.gamerec.recorder.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.RecordingDao
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.settings.VideoCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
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
        gameName: String,
        resolutionLabel: String = "1080p",
        fps: Int = 60,
        extension: String = "mp4",
        now: Date = Date()
    ): String {
        return com.brand.gamerec.settings.FilenameTemplateParser.parse(
            template = template,
            gameName = gameName,
            resolutionLabel = resolutionLabel,
            fps = fps,
            extension = extension,
            now = now
        )
    }

    suspend fun saveTempFileToMediaStoreAndRoom(
        tempFile: File,
        template: String,
        gameName: String,
        width: Int,
        height: Int,
        fps: Int,
        bitrateBps: Int,
        codec: VideoCodec,
        fallbackDurationMs: Long,
        audioTrackCount: Int = 1,
        saveFolder: String = "Captura",
        resolutionLabel: String = "1080p",
        containerExtension: String = "mp4"
    ): Result<SavedRecordingResult> = withContext(ioDispatcher) {
        runCatching {
            if (!tempFile.exists() || tempFile.length() == 0L) {
                throw IllegalStateException("Captured temporary file is empty or missing.")
            }

            val cleanExt = containerExtension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "mp4" }
            val displayName = formatFileName(
                template = template,
                gameName = gameName,
                resolutionLabel = resolutionLabel,
                fps = fps,
                extension = cleanExt
            )
            val titleWithoutExt = displayName.substringBeforeLast('.')

            val metadata = extractVideoMetadata(tempFile, fallbackDurationMs)
            val thumbnailPath = extractThumbnail(tempFile, titleWithoutExt)

            val cleanFolder = com.brand.gamerec.settings.FilenameTemplateParser
                .sanitizeSegment(saveFolder, fallback = "Captura")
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
                put(MediaStore.Video.Media.DURATION, metadata.durationMs)
                put(MediaStore.Video.Media.WIDTH, metadata.width.takeIf { it > 0 } ?: width)
                put(MediaStore.Video.Media.HEIGHT, metadata.height.takeIf { it > 0 } ?: height)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create MediaStore entry in $relativePath.")

            try {
                Log.i(TAG, "Step 5: Copying temp recording (${tempFile.length()}B) to MediaStore $relativePath/$displayName")
                resolver.openOutputStream(uri)?.use { outStream ->
                    FileInputStream(tempFile).use { inStream ->
                        inStream.copyTo(outStream, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                val updatedRows = resolver.update(uri, publishValues, null, null)
                Log.i(TAG, "Step 5: Cleared IS_PENDING and finalized MediaStore entry (rows=$updatedRows, uri=$uri)")
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw IllegalStateException("Failed to write or publish MediaStore entry: ${t.localizedMessage ?: t.javaClass.simpleName}", t)
            }

            val sizeBytes = tempFile.length()
            val finalWidth = metadata.width.takeIf { it > 0 } ?: width
            val finalHeight = metadata.height.takeIf { it > 0 } ?: height

            Log.i(TAG, "Step 6: Inserting Room recording entity ($displayName, ${metadata.durationMs}ms)")
            val entityId = recordingDao.upsert(
                RecordingEntity(
                    title = titleWithoutExt,
                    mediaUri = uri.toString(),
                    filePath = "$relativePath/$displayName",
                    thumbnailPath = thumbnailPath,
                    durationMs = metadata.durationMs,
                    sizeBytes = sizeBytes,
                    width = finalWidth,
                    height = finalHeight,
                    fps = fps,
                    bitrateBps = bitrateBps,
                    codec = codec.label,
                    gameName = gameName,
                    folderName = cleanFolder,
                    audioTrackCount = audioTrackCount
                )
            )
            Log.i(TAG, "Step 6: Room record inserted (id=$entityId)")

            runCatching { tempFile.delete() }
            Log.i(TAG, "Saved recording '$displayName' (${sizeBytes}B, ${metadata.durationMs}ms) -> $uri")

            SavedRecordingResult(
                entityId = entityId,
                mediaUri = uri,
                displayName = displayName,
                durationMs = metadata.durationMs,
                sizeBytes = sizeBytes
            )
        }
    }

    private data class VideoMeta(
        val durationMs: Long,
        val width: Int,
        val height: Int
    )

    private fun extractVideoMetadata(file: File, fallbackDurationMs: Long): VideoMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L } ?: fallbackDurationMs
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            VideoMeta(durationMs = duration, width = width, height = height)
        } catch (t: Throwable) {
            Log.w(TAG, "Metadata extraction failed; using fallback values", t)
            VideoMeta(durationMs = fallbackDurationMs, width = 0, height = 0)
        } finally {
            runCatching { retriever.release() }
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
