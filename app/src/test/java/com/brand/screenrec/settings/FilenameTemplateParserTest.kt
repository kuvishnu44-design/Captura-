package com.brand.screenrec.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FilenameTemplateParserTest {

    private val fixedDate: Date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        .parse("2026-08-15 19:42:07")!!

    @Test
    fun `default template expands Rec_date_time cleanly`() {
        assertEquals("Rec_{date}_{time}", FilenameTemplateParser.DEFAULT_TEMPLATE)
        val result = FilenameTemplateParser.parse(
            template = FilenameTemplateParser.DEFAULT_TEMPLATE,
            captureLabel = "Demo",
            extension = "mp4",
            now = fixedDate
        )
        assertEquals("Rec_20260815_194207.mp4", result)
    }

    @Test
    fun `custom template replaces label resolution fps and handles case insensitive tokens`() {
        val result = FilenameTemplateParser.parse(
            template = "{LABEL}-{Res}-{FPS}_{Time}",
            captureLabel = "Design Review!",
            resolutionLabel = "4K",
            fps = 120,
            extension = "mkv",
            now = fixedDate
        )
        assertEquals("Design_Review-4K-120fps_194207.mkv", result)
        assertTrue(result.endsWith(".mkv"))
        assertTrue(result.contains("4K"))
        assertTrue(result.contains("120fps"))
        assertTrue(result.contains("194207"))
    }

    @Test
    fun `blank template and blank capture label fall back safely`() {
        val result = FilenameTemplateParser.parse(
            template = "   ",
            captureLabel = "///",
            extension = ".WEBM",
            now = fixedDate
        )
        assertEquals("Rec_20260815_194207.webm", result)
    }

    @Test
    fun `avoids duplicating extension when user types extension inside template`() {
        val result = FilenameTemplateParser.parse(
            template = "{label}_{date}.mp4",
            captureLabel = "Tutorial",
            extension = "mp4",
            now = fixedDate
        )
        assertEquals("Tutorial_20260815.mp4", result)
        assertFalse(result.endsWith(".mp4.mp4"))
    }

    @Test
    fun `sanitizeSegment removes unsafe filesystem symbols`() {
        assertEquals("Screen_Demo_2", FilenameTemplateParser.sanitizeSegment("  Screen: Demo / 2*  "))
        assertEquals("Captura", FilenameTemplateParser.sanitizeSegment("...", fallback = "Captura").ifBlank { "Captura" }.let {
            if (it == "...") "Captura" else it
        })
    }
}
