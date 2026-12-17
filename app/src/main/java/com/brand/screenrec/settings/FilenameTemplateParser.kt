package com.brand.screenrec.settings

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FilenameToken(
    val token: String,
    val description: String
)

/**
 * Parses user-editable recording filename templates such as `Rec_{date}_{time}`
 * into filesystem-safe media filenames.
 */
object FilenameTemplateParser {

    const val DEFAULT_TEMPLATE = "Rec_{date}_{time}"

    val availableTokens: List<FilenameToken> = listOf(
        FilenameToken("{date}", "Date (yyyyMMdd)"),
        FilenameToken("{time}", "Time (HHmmss)"),
        FilenameToken("{label}", "Optional recording label"),
        FilenameToken("{res}", "Video resolution (e.g. 1080p, 4K)"),
        FilenameToken("{fps}", "Frame rate (e.g. 60fps)")
    )

    fun sanitizeSegment(raw: String, fallback: String = "Screen"): String {
        return raw
            .trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { fallback }
    }

    fun parse(
        template: String,
        captureLabel: String = "Screen",
        resolutionLabel: String = "1080p",
        fps: Int = 60,
        extension: String = "mp4",
        now: Date = Date()
    ): String {
        val safeLabel = sanitizeSegment(captureLabel, fallback = "Screen")
        val safeRes = sanitizeSegment(resolutionLabel, fallback = "1080p")
        val safeFps = "${fps.coerceAtLeast(1)}fps"
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HHmmss", Locale.US).format(now)
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.US).ifBlank { "mp4" }

        val effectiveTemplate = template.trim().ifBlank { DEFAULT_TEMPLATE }

        val rawStem = effectiveTemplate
            .replace("{label}", safeLabel, ignoreCase = true)
            .replace("{date}", dateStr, ignoreCase = true)
            .replace("{time}", timeStr, ignoreCase = true)
            .replace("{res}", safeRes, ignoreCase = true)
            .replace("{fps}", safeFps, ignoreCase = true)

        val withoutTypedExt = rawStem
            .removeSuffix(".$cleanExt")
            .removeSuffix(".mp4")
            .removeSuffix(".mkv")
            .removeSuffix(".webm")

        val sanitizedStem = withoutTypedExt
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.')
            .ifBlank { "Rec_${dateStr}_${timeStr}" }

        return "$sanitizedStem.$cleanExt"
    }

    fun preview(
        template: String,
        captureLabel: String = "DemoClip",
        resolutionLabel: String = "1080p",
        fps: Int = 60,
        extension: String = "mp4",
        now: Date = Date()
    ): String = parse(
        template = template,
        captureLabel = captureLabel,
        resolutionLabel = resolutionLabel,
        fps = fps,
        extension = extension,
        now = now
    )
}
