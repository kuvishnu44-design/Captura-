package com.brand.screenrec.recorder.engine

import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingDiagnosticsTest {

    @Test
    fun `determineZeroFrameReason reports exact cause for each failure mode`() {
        val noDisplay = RecordingDiagnostics.determineZeroFrameReason(
            virtualDisplayCreated = false,
            projectionStoppedEarly = false,
            videoFormatChanged = false,
            rawEncoderSamplesSeen = 0L,
            videoCodecName = "c2.qti.avc.encoder",
            muxerError = null,
            pipelineError = null
        )
        assertTrue(noDisplay.contains("Display not created", ignoreCase = true))

        val stoppedEarly = RecordingDiagnostics.determineZeroFrameReason(
            virtualDisplayCreated = true,
            projectionStoppedEarly = true,
            videoFormatChanged = false,
            rawEncoderSamplesSeen = 0L,
            videoCodecName = "c2.qti.avc.encoder",
            muxerError = null,
            pipelineError = null
        )
        assertTrue(stoppedEarly.contains("stopped early", ignoreCase = true))

        val noFormat = RecordingDiagnostics.determineZeroFrameReason(
            virtualDisplayCreated = true,
            projectionStoppedEarly = false,
            videoFormatChanged = false,
            rawEncoderSamplesSeen = 0L,
            videoCodecName = "c2.qti.avc.encoder",
            muxerError = null,
            pipelineError = null
        )
        assertTrue(noFormat.contains("No output format", ignoreCase = true))

        val noFrames = RecordingDiagnostics.determineZeroFrameReason(
            virtualDisplayCreated = true,
            projectionStoppedEarly = false,
            videoFormatChanged = true,
            rawEncoderSamplesSeen = 0L,
            videoCodecName = "c2.qti.avc.encoder",
            muxerError = null,
            pipelineError = null
        )
        assertTrue(noFrames.contains("No frames received", ignoreCase = true))

        val exactException = RecordingDiagnostics.determineZeroFrameReason(
            virtualDisplayCreated = true,
            projectionStoppedEarly = false,
            videoFormatChanged = true,
            rawEncoderSamplesSeen = 0L,
            videoCodecName = "c2.qti.avc.encoder",
            muxerError = IllegalStateException("muxer writeSampleData failed"),
            pipelineError = null
        )
        assertTrue(exactException.contains("muxer writeSampleData failed"))
    }

    @Test
    fun `formatDiagnosticLog includes codecs, format, sample counts, and exception details`() {
        val log = RecordingDiagnostics.formatDiagnosticLog(
            CaptureDiagnosticSnapshot(
                stage = "stop_validation",
                errorSummary = "No frames received from the encoder.",
                videoCodecLabel = "H.264",
                videoCodecName = "c2.android.avc.encoder",
                audioCodecName = "c2.android.aac.encoder",
                selectedFormatSummary = "1920x1080 @ 60fps, 16.0 Mbps (VBR), MP4",
                videoFramesWritten = 0L,
                audioSamplesWritten = 14L,
                rawEncoderSamplesSeen = 0L,
                virtualDisplayCreated = true,
                videoFormatChanged = true,
                projectionStoppedEarly = false,
                audioTimedOut = false,
                exceptionText = "java.lang.IllegalStateException: Surface abandoned"
            )
        )

        assertTrue(log.contains("c2.android.avc.encoder"))
        assertTrue(log.contains("c2.android.aac.encoder"))
        assertTrue(log.contains("1920x1080 @ 60fps, 16.0 Mbps (VBR), MP4"))
        assertTrue(log.contains("Video Frames Written: 0"))
        assertTrue(log.contains("Audio Samples Written: 14"))
        assertTrue(log.contains("Surface abandoned"))
    }
}
