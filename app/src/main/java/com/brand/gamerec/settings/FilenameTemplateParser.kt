package com.brand.gamerec.settings

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FilenameToken(
    val token: String,
    val description: String
)

/**
 * Parses user-editable recording filename templates such as `{game}_{date}_{time}`
 * into filesystem-safe media filenames.
 */
object FilenameTemplateParser {

    const val DEFAULT_TEMPLATE = "{game}_{date}_{time}"

    val availableTokens: List<FilenameToken> = listOf(
        FilenameToken("{game}", "Active game or app name"),
        FilenameToken("{date}", "Date (yyyyMMdd)"),
        FilenameToken("{time}", "Time (HHmmss)"),
        FilenameToken("{res}", "Video resolution (e.g. 1080p, 4K)"),
        FilenameToken("{fps}", "Frame rate (e.g. 60fps)")
    )

    fun sanitizeSegment(raw: String, fallback: String = "Gameplay"): String {
        return raw
            .trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { fallback }
    }

    fun parse(
        template: String,
        gameName: String,
        resolutionLabel: String = "1080p",
        fps: Int = 60,
        extension: String = "mp4",
        now: Date = Date()
    ): String {
        val safeGame = sanitizeSegment(gameName, fallback = "Gameplay")
        val safeRes = sanitizeSegment(resolutionLabel, fallback = "1080p")
        val safeFps = "${fps.coerceAtLeast(1)}fps"
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HHmmss", Locale.US).format(now)
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "mp4" }

        val effectiveTemplate = template.trim().ifBlank { DEFAULT_TEMPLATE }

        val rawStem = effectiveTemplate
            .replace("{game}", safeGame, ignoreCase = true)
            .replace("{date}", dateStr, ignoreCase = true)
            .replace("{time}", timeStr, ignoreCase = true)
            .replace("{res}", safeRes, ignoreCase = true)
            .replace("{fps}", safeFps, ignoreCase = true)

        // Strip trailing extension if user typed one so we append cleanly once
        val withoutTypedExt = rawStem
            .removeSuffix(".$cleanExt")
            .removeSuffix(".mp4")
            .removeSuffix(".mkv")
            .removeSuffix(".webm")

        val sanitizedStem = withoutTypedExt
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.')
            .ifBlank { "${safeGame}_${dateStr}_${timeStr}" }

        return "$sanitizedStem.$cleanExt"
    }

    fun preview(
        template: String,
        gameName: String = "CyberArena",
        resolutionLabel: String = "1080p",
        fps: Int = 60,
        extension: String = "mp4",
        now: Date = Date()
    ): String = parse(
        template = template,
        gameName = gameName,
        resolutionLabel = resolutionLabel,
        fps = fps,
        extension = extension,
        now = now
    )
}
