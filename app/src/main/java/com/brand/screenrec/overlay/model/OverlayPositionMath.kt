package com.brand.screenrec.overlay.model

import kotlin.math.hypot

data class OverlayPoint(
    val x: Int,
    val y: Int
)

/**
 * Pure Kotlin coordinate math for clamping the floating overlay window inside screen bounds,
 * snapping horizontally to the nearest edge, converting to/from orientation-normalized fractions,
 * and hit-testing the bottom drag-to-close zone.
 */
object OverlayPositionMath {

    fun clampPosition(
        x: Int,
        y: Int,
        windowWidthPx: Int,
        windowHeightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        edgeMarginPx: Int = 12,
        topSafeMarginPx: Int = 48,
        bottomSafeMarginPx: Int = 48
    ): OverlayPoint {
        val minX = edgeMarginPx
        val maxX = (screenWidthPx - windowWidthPx - edgeMarginPx).coerceAtLeast(minX)
        val minY = topSafeMarginPx
        val maxY = (screenHeightPx - windowHeightPx - bottomSafeMarginPx).coerceAtLeast(minY)
        return OverlayPoint(
            x = x.coerceIn(minX, maxX),
            y = y.coerceIn(minY, maxY)
        )
    }

    fun snapToHorizontalEdge(
        x: Int,
        y: Int,
        windowWidthPx: Int,
        windowHeightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        edgeMarginPx: Int = 12,
        topSafeMarginPx: Int = 48,
        bottomSafeMarginPx: Int = 48
    ): OverlayPoint {
        val clamped = clampPosition(
            x = x,
            y = y,
            windowWidthPx = windowWidthPx,
            windowHeightPx = windowHeightPx,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            edgeMarginPx = edgeMarginPx,
            topSafeMarginPx = topSafeMarginPx,
            bottomSafeMarginPx = bottomSafeMarginPx
        )
        val centerX = clamped.x + windowWidthPx / 2f
        val snapLeft = centerX < screenWidthPx / 2f
        val targetX = if (snapLeft) {
            edgeMarginPx
        } else {
            (screenWidthPx - windowWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        }
        return OverlayPoint(x = targetX, y = clamped.y)
    }

    fun toNormalizedFractions(
        x: Int,
        y: Int,
        windowWidthPx: Int,
        windowHeightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        edgeMarginPx: Int = 12,
        topSafeMarginPx: Int = 48,
        bottomSafeMarginPx: Int = 48
    ): Pair<Float, Float> {
        val minX = edgeMarginPx
        val maxX = (screenWidthPx - windowWidthPx - edgeMarginPx).coerceAtLeast(minX)
        val minY = topSafeMarginPx
        val maxY = (screenHeightPx - windowHeightPx - bottomSafeMarginPx).coerceAtLeast(minY)

        val xSpan = (maxX - minX).coerceAtLeast(1)
        val ySpan = (maxY - minY).coerceAtLeast(1)

        val xFrac = ((x - minX).toFloat() / xSpan).coerceIn(0f, 1f)
        val yFrac = ((y - minY).toFloat() / ySpan).coerceIn(0f, 1f)
        return xFrac to yFrac
    }

    fun fromNormalizedFractions(
        xFraction: Float,
        yFraction: Float,
        windowWidthPx: Int,
        windowHeightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        edgeMarginPx: Int = 12,
        topSafeMarginPx: Int = 48,
        bottomSafeMarginPx: Int = 48
    ): OverlayPoint {
        val minX = edgeMarginPx
        val maxX = (screenWidthPx - windowWidthPx - edgeMarginPx).coerceAtLeast(minX)
        val minY = topSafeMarginPx
        val maxY = (screenHeightPx - windowHeightPx - bottomSafeMarginPx).coerceAtLeast(minY)

        val rawX = minX + ((maxX - minX) * xFraction.coerceIn(0f, 1f)).toInt()
        val rawY = minY + ((maxY - minY) * yFraction.coerceIn(0f, 1f)).toInt()
        return clampPosition(
            x = rawX,
            y = rawY,
            windowWidthPx = windowWidthPx,
            windowHeightPx = windowHeightPx,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            edgeMarginPx = edgeMarginPx,
            topSafeMarginPx = topSafeMarginPx,
            bottomSafeMarginPx = bottomSafeMarginPx
        )
    }

    fun isInCloseZone(
        x: Int,
        y: Int,
        windowWidthPx: Int,
        windowHeightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        closeZoneCenterBottomOffsetPx: Int,
        closeZoneHitRadiusPx: Float
    ): Boolean {
        val bubbleCenterX = x + windowWidthPx / 2f
        val bubbleCenterY = y + windowHeightPx / 2f
        val zoneCenterX = screenWidthPx / 2f
        val zoneCenterY = (screenHeightPx - closeZoneCenterBottomOffsetPx).toFloat()
        val dist = hypot((bubbleCenterX - zoneCenterX).toDouble(), (bubbleCenterY - zoneCenterY).toDouble())
        return dist <= closeZoneHitRadiusPx
    }
}
