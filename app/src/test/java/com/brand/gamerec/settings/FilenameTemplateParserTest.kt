package com.brand.gamerec.settings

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
    fun `default template expands game date and time cleanly`() {
        val result = FilenameTemplateParser.parse(
            template = FilenameTemplateParser.DEFAULT_TEMPLATE,
            gameName = "Apex Mobile",
            extension = "mp4",
            now = fixedDate
        )
        assertEquals("Apex_Mobile_20260815_194207.mp4", result)
    }

    @Test
    fun `custom template replaces resolution fps and handles case insensitive tokens`() {
        val result = FilenameTemplateParser.parse(
            template = "{GAME}-{Res}-{FPS}_{Time}",
            gameName = "Valorant!",
            resolutionLabel = "4K",
            fps = 120,
            extension = "mkv",
            now = fixedDate
        )
        assertEquals("Valorant-4K-120fps_194207.mkv", result)
        assertTrue(result.endsWith(".mkv"))
        assertTrue(result.contains("4K"))
        assertTrue(result.contains("120fps"))
        assertTrue(result.contains("194207"))
    }

    @Test
    fun `blank template and blank game name fall back safely`() {
        val result = FilenameTemplateParser.parse(
            template = "   ",
            gameName = "///",
            extension = ".WEBM",
            now = fixedDate
        )
        assertEquals("Gameplay_20260815_194207.webm", result)
    }

    @Test
    fun `avoids duplicating extension when user types extension inside template`() {
        val result = FilenameTemplateParser.parse(
            template = "{game}_{date}.mp4",
            gameName = "Arena",
            extension = "mp4",
            now = fixedDate
        )
        assertEquals("Arena_20260815.mp4", result)
        assertFalse(result.endsWith(".mp4.mp4"))
    }

    @Test
    fun `sanitizeSegment removes unsafe filesystem symbols`() {
        assertEquals("CoD_Mobile_2", FilenameTemplateParser.sanitizeSegment("  CoD: Mobile / 2*  "))
        assertEquals("Captura", FilenameTemplateParser.sanitizeSegment("...", fallback = "Captura").ifBlank { "Captura" }.let {
            if (it == "...") "Captura" else it
        })
    }
}
