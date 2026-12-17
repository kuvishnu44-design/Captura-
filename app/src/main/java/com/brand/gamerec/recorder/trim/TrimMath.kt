package com.brand.gamerec.recorder.trim

import kotlin.math.abs

data class TrimRange(
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class ZoomWindow(
    val startMs: Long,
    val endMs: Long
) {
    val spanMs: Long get() = (endMs - startMs).coerceAtLeast(1L)
}

enum class TrimExportMode(
    val label: String,
    val subtitle: String
) {
    LOSSLESS("Lossless Fast", "Keyframe-snapped stream copy in seconds"),
    REENCODE("Frame-Accurate", "Media3 Transformer re-encode for exact cut"),
    COMPRESSED_720P("Compact 720p", "Smaller 720p copy ideal for chat & sharing"),
    GIF("Animated GIF", "Looping GIF saved to Pictures/Captura")
}

/**
 * Pure Kotlin trim range, keyframe snapping, and timeline zoom math for unit testing and UI/worker reuse.
 */
object TrimMath {

    fun clampTrimRange(
        startMs: Long,
        endMs: Long,
        durationMs: Long,
        minDurationMs: Long = 500L
    ): TrimRange {
        if (durationMs <= 0L) return TrimRange(0L, 0L)
        val effectiveMin = minDurationMs.coerceAtMost(durationMs)
        val clampedStart = startMs.coerceIn(0L, (durationMs - effectiveMin).coerceAtLeast(0L))
        val clampedEnd = endMs.coerceIn(clampedStart + effectiveMin, durationMs)
        return TrimRange(startMs = clampedStart, endMs = clampedEnd)
    }

    fun findNearestKeyframeMs(
        targetMs: Long,
        keyframePositionsMs: List<Long>,
        preferPreceding: Boolean = true
    ): Long {
        if (keyframePositionsMs.isEmpty()) return targetMs.coerceAtLeast(0L)
        val sorted = keyframePositionsMs.distinct().sorted()
        if (preferPreceding) {
            val preceding = sorted.lastOrNull { it <= targetMs }
            if (preceding != null) return preceding
            return sorted.first()
        }
        return sorted.minByOrNull { abs(it - targetMs) } ?: targetMs.coerceAtLeast(0L)
    }

    fun snapRangeToKeyframes(
        startMs: Long,
        endMs: Long,
        keyframePositionsMs: List<Long>,
        durationMs: Long,
        minDurationMs: Long = 500L
    ): TrimRange {
        val base = clampTrimRange(startMs, endMs, durationMs, minDurationMs)
        if (durationMs <= 0L || keyframePositionsMs.isEmpty()) return base

        val effectiveMin = minDurationMs.coerceAtMost(durationMs)
        val snappedStart = findNearestKeyframeMs(
            targetMs = base.startMs,
            keyframePositionsMs = keyframePositionsMs,
            preferPreceding = true
        ).coerceIn(0L, (durationMs - effectiveMin).coerceAtLeast(0L))

        val adjustedEnd = base.endMs.coerceIn(snappedStart + effectiveMin, durationMs)
        return TrimRange(startMs = snappedStart, endMs = adjustedEnd)
    }

    fun computeZoomWindow(
        focusMs: Long,
        durationMs: Long,
        zoomFactor: Float
    ): ZoomWindow {
        if (durationMs <= 0L) return ZoomWindow(0L, 0L)
        val safeZoom = zoomFactor.coerceIn(1f, 8f)
        if (safeZoom <= 1.01f) return ZoomWindow(0L, durationMs)

        val windowSpan = (durationMs / safeZoom).toLong().coerceAtLeast(1_000L.coerceAtMost(durationMs))
        val halfSpan = windowSpan / 2L
        val clampedFocus = focusMs.coerceIn(0L, durationMs)

        var start = (clampedFocus - halfSpan).coerceAtLeast(0L)
        var end = start + windowSpan
        if (end > durationMs) {
            end = durationMs
            start = (end - windowSpan).coerceAtLeast(0L)
        }
        return ZoomWindow(startMs = start, endMs = end)
    }
}
