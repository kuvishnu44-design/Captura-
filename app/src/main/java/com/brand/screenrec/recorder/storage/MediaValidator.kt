package com.brand.screenrec.recorder.storage

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import java.io.File

data class MediaValidationResult(
    val isValid: Boolean,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val trackCount: Int,
    val hasVideoTrack: Boolean,
    val failureReason: String? = null
)

/**
 * Validates saved MP4/MKV/WebM recordings with both [MediaMetadataRetriever] (duration > 0)
 * and [MediaExtractor] (at least one video track).
 */
object MediaValidator {

    private const val TAG = "MediaValidator"

    fun validateFile(file: File): MediaValidationResult {
        if (!file.exists() || file.length() <= 0L) {
            return MediaValidationResult(
                isValid = false,
                durationMs = 0L,
                width = 0,
                height = 0,
                trackCount = 0,
                hasVideoTrack = false,
                failureReason = "Recording file is empty or missing (${file.absolutePath})."
            )
        }

        val retriever = MediaMetadataRetriever()
        val durationMs: Long
        val width: Int
        val height: Int
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
        } catch (t: Throwable) {
            Log.e(TAG, "MediaMetadataRetriever failed on ${file.name}", t)
            return MediaValidationResult(
                isValid = false,
                durationMs = 0L,
                width = 0,
                height = 0,
                trackCount = 0,
                hasVideoTrack = false,
                failureReason = "MediaMetadataRetriever could not open recording: ${t.localizedMessage ?: t.javaClass.simpleName}"
            )
        } finally {
            runCatching { retriever.release() }
        }

        val extractor = MediaExtractor()
        val mimeTypes = mutableListOf<String>()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                mimeTypes += mime
            }
        } catch (t: Throwable) {
            Log.e(TAG, "MediaExtractor failed on ${file.name}", t)
            return MediaValidationResult(
                isValid = false,
                durationMs = durationMs,
                width = width,
                height = height,
                trackCount = 0,
                hasVideoTrack = false,
                failureReason = "MediaExtractor could not parse recording tracks: ${t.localizedMessage ?: t.javaClass.simpleName}"
            )
        } finally {
            runCatching { extractor.release() }
        }

        return evaluateMetadata(
            durationMs = durationMs,
            width = width,
            height = height,
            trackMimeTypes = mimeTypes
        )
    }

    fun validateContentUri(context: Context, uri: Uri): MediaValidationResult {
        val retriever = MediaMetadataRetriever()
        val durationMs: Long
        val width: Int
        val height: Int
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
        } catch (t: Throwable) {
            return MediaValidationResult(
                isValid = false,
                durationMs = 0L,
                width = 0,
                height = 0,
                trackCount = 0,
                hasVideoTrack = false,
                failureReason = "Saved URI failed MediaMetadataRetriever check: ${t.localizedMessage ?: t.javaClass.simpleName}"
            )
        } finally {
            runCatching { retriever.release() }
        }

        val extractor = MediaExtractor()
        val mimeTypes = mutableListOf<String>()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                mimeTypes += mime
            }
        } catch (t: Throwable) {
            return MediaValidationResult(
                isValid = false,
                durationMs = durationMs,
                width = width,
                height = height,
                trackCount = 0,
                hasVideoTrack = false,
                failureReason = "Saved URI failed MediaExtractor check: ${t.localizedMessage ?: t.javaClass.simpleName}"
            )
        } finally {
            runCatching { extractor.release() }
        }

        return evaluateMetadata(
            durationMs = durationMs,
            width = width,
            height = height,
            trackMimeTypes = mimeTypes
        )
    }

    fun evaluateMetadata(
        durationMs: Long,
        width: Int,
        height: Int,
        trackMimeTypes: List<String>
    ): MediaValidationResult {
        val hasVideoTrack = trackMimeTypes.any { it.startsWith("video/", ignoreCase = true) }
        val trackCount = trackMimeTypes.size
        val reason = when {
            durationMs <= 0L -> "Saved file reported zero duration (${durationMs}ms)."
            !hasVideoTrack -> "Saved file contains no valid video track (tracks=$trackCount)."
            else -> null
        }
        return MediaValidationResult(
            isValid = reason == null,
            durationMs = durationMs,
            width = width,
            height = height,
            trackCount = trackCount,
            hasVideoTrack = hasVideoTrack,
            failureReason = reason
        )
    }
}
