package com.brand.screenrec.recorder.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaValidatorTest {

    @Test
    fun `evaluateMetadata succeeds when duration is positive and video track exists`() {
        val result = MediaValidator.evaluateMetadata(
            durationMs = 4_250L,
            width = 1920,
            height = 1080,
            trackMimeTypes = listOf("video/avc", "audio/mp4a-latm")
        )
        assertTrue(result.isValid)
        assertTrue(result.hasVideoTrack)
        assertEquals(2, result.trackCount)
        assertNull(result.failureReason)
    }

    @Test
    fun `evaluateMetadata fails when duration is zero`() {
        val result = MediaValidator.evaluateMetadata(
            durationMs = 0L,
            width = 1920,
            height = 1080,
            trackMimeTypes = listOf("video/avc")
        )
        assertFalse(result.isValid)
        assertNotNull(result.failureReason)
    }

    @Test
    fun `evaluateMetadata fails when no video track is present`() {
        val result = MediaValidator.evaluateMetadata(
            durationMs = 3_000L,
            width = 0,
            height = 0,
            trackMimeTypes = listOf("audio/mp4a-latm")
        )
        assertFalse(result.isValid)
        assertFalse(result.hasVideoTrack)
        assertNotNull(result.failureReason)
    }
}
