package com.brand.screenrec.recorder.engine

import android.os.Build
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CaptureDiagnosticSnapshot(
    val stage: String,
    val errorSummary: String,
    val videoCodecLabel: String,
    val videoCodecName: String,
    val audioCodecName: String,
    val selectedFormatSummary: String,
    val videoFramesWritten: Long,
    val audioSamplesWritten: Long,
    val rawEncoderSamplesSeen: Long,
    val virtualDisplayCreated: Boolean,
    val videoFormatChanged: Boolean,
    val projectionStoppedEarly: Boolean,
    val audioTimedOut: Boolean,
    val exceptionText: String? = null
)

object RecordingDiagnostics {

    fun determineZeroFrameReason(
        virtualDisplayCreated: Boolean,
        projectionStoppedEarly: Boolean,
        videoFormatChanged: Boolean,
        rawEncoderSamplesSeen: Long,
        videoCodecName: String,
        muxerError: Throwable?,
        pipelineError: Throwable?
    ): String {
        val primaryError = pipelineError ?: muxerError
        return when {
            primaryError != null ->
                "Recording failed before saving frames: ${primaryError.localizedMessage ?: primaryError.javaClass.simpleName}"
            !virtualDisplayCreated ->
                "Display not created — VirtualDisplay could not attach to the screen capture surface."
            projectionStoppedEarly ->
                "MediaProjection was stopped early by the system or user before any video frames were captured."
            !videoFormatChanged ->
                "No output format received from encoder ($videoCodecName) before recording stopped."
            rawEncoderSamplesSeen <= 0L ->
                "No frames received from the encoder ($videoCodecName)."
            else ->
                "Encoder produced $rawEncoderSamplesSeen frame(s), but muxer did not finalize output."
        }
    }

    fun formatThrowable(throwable: Throwable?): String {
        if (throwable == null) return "None"
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return sw.toString().trim().take(2_500)
    }

    fun formatDiagnosticLog(snapshot: CaptureDiagnosticSnapshot): String {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        return buildString {
            appendLine("=== Captura Recording Diagnostic Log ===")
            appendLine("Timestamp: $timestamp")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android API ${Build.VERSION.SDK_INT})")
            appendLine("Stage: ${snapshot.stage}")
            appendLine("Error Summary: ${snapshot.errorSummary}")
            appendLine("Video Codec: ${snapshot.videoCodecName} (${snapshot.videoCodecLabel})")
            appendLine("Audio Codec: ${snapshot.audioCodecName}")
            appendLine("Selected Format: ${snapshot.selectedFormatSummary}")
            appendLine("Video Frames Written: ${snapshot.videoFramesWritten}")
            appendLine("Audio Samples Written: ${snapshot.audioSamplesWritten}")
            appendLine("Raw Encoder Video Buffers Seen: ${snapshot.rawEncoderSamplesSeen}")
            appendLine("VirtualDisplay Created: ${snapshot.virtualDisplayCreated}")
            appendLine("Video Output Format Emitted: ${snapshot.videoFormatChanged}")
            appendLine("Projection Stopped Early: ${snapshot.projectionStoppedEarly}")
            appendLine("Audio Format 2s Timeout Triggered: ${snapshot.audioTimedOut}")
            appendLine("Exact Exception:")
            appendLine(snapshot.exceptionText?.takeIf { it.isNotBlank() } ?: "None")
        }.trim()
    }
}
