package com.brand.gamerec.recorder.trim

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

object LosslessMediaTrimmer {

    private const val TAG = "LosslessMediaTrimmer"
    private const val BUFFER_SIZE = 1024 * 1024

    fun extractKeyframesMs(context: Context, uri: Uri): List<Long> {
        val extractor = MediaExtractor()
        val keyframes = mutableListOf<Long>()
        try {
            extractor.setDataSource(context, uri, null)
            var videoTrack = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    videoTrack = i
                    break
                }
            }
            if (videoTrack == -1) return emptyList()

            extractor.selectTrack(videoTrack)
            extractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var lastPtsUs = -1L
            while (true) {
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) break
                val isSync = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                if (isSync && sampleTimeUs != lastPtsUs) {
                    keyframes += (sampleTimeUs / 1000L)
                    lastPtsUs = sampleTimeUs
                }
                if (!extractor.advance()) break
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Keyframe scan failed", t)
        } finally {
            runCatching { extractor.release() }
        }
        return keyframes
    }

    fun trim(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): TrimRange {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(context, sourceUri, null)
            val trackCount = extractor.trackCount
            if (trackCount <= 0) throw IllegalStateException("No media tracks found in clip.")

            val keyframes = extractKeyframesMs(context, sourceUri)
            val durationMs = readDurationMs(context, sourceUri, endMs)
            val snappedRange = TrimMath.snapRangeToKeyframes(
                startMs = startMs,
                endMs = endMs,
                keyframePositionsMs = keyframes,
                durationMs = durationMs
            )

            val startUs = snappedRange.startMs * 1000L
            val endUs = snappedRange.endMs * 1000L

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            readRotationDegrees(context, sourceUri)?.let { deg ->
                runCatching { muxer.setOrientationHint(deg) }
            }

            val trackIndexMap = HashMap<Int, Int>()
            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstIndex = muxer.addTrack(format)
                    trackIndexMap[i] = dstIndex
                }
            }

            if (trackIndexMap.isEmpty()) {
                throw IllegalStateException("No supported video or audio tracks to trim.")
            }

            muxer.start()
            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            val bufferInfo = MediaCodec.BufferInfo()
            val totalSpanUs = (endUs - startUs).coerceAtLeast(1L)

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var basePtsUs = -1L

            while (true) {
                if (isCancelled()) {
                    throw InterruptedException("Trim cancelled")
                }

                val srcTrack = extractor.sampleTrackIndex
                if (srcTrack < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) break
                if (sampleTimeUs > endUs) {
                    // Advance past remaining tracks until all tracks pass endUs or end of file
                    if (!extractor.advance()) break
                    continue
                }

                val dstTrack = trackIndexMap[srcTrack]
                if (dstTrack == null) {
                    if (!extractor.advance()) break
                    continue
                }

                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break

                if (sampleTimeUs >= startUs) {
                    if (basePtsUs < 0L) {
                        basePtsUs = sampleTimeUs
                    }
                    bufferInfo.offset = 0
                    bufferInfo.size = size
                    bufferInfo.presentationTimeUs = (sampleTimeUs - basePtsUs).coerceAtLeast(0L)
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)

                    val pct = ((sampleTimeUs - startUs).toFloat() / totalSpanUs.toFloat()).coerceIn(0f, 1f)
                    onProgress(pct)
                }

                if (!extractor.advance()) break
            }

            onProgress(1f)
            muxer.stop()
            return snappedRange
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun readDurationMs(context: Context, uri: Uri, fallbackMs: Long): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: fallbackMs
        } catch (_: Throwable) {
            fallbackMs
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readRotationDegrees(context: Context, uri: Uri): Int? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
