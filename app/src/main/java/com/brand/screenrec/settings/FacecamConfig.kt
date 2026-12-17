package com.brand.screenrec.settings

import kotlin.math.roundToInt

enum class FacecamShape(val label: String, val shaderId: Int) {
    CIRCLE("Circle", 0),
    ROUNDED_SQUARE("Rounded", 1),
    RECTANGLE("Rectangle", 2),
    HEXAGON("Hexagon", 3)
}

enum class FacecamCornerSnap(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right"),
    NONE("Free")
}

data class FacecamBounds(
    val leftPx: Float,
    val topPx: Float,
    val widthPx: Float,
    val heightPx: Float
) {
    val rightPx: Float get() = leftPx + widthPx
    val bottomPx: Float get() = topPx + heightPx
}

/**
 * Configurable Facecam layout & appearance saved as normalized percentages so it scales
 * consistently across portrait, landscape, the setup preview, the floating preview, and GL output.
 */
data class FacecamConfig(
    val xPercent: Float = 0.74f,
    val yPercent: Float = 0.04f,
    val sizePercent: Float = 0.22f,
    val shape: FacecamShape = FacecamShape.CIRCLE,
    val borderColorHex: Long = 0xFF00E5FF,
    val borderWidthDp: Float = 2.5f,
    val opacity: Float = 1.0f,
    val mirrored: Boolean = true,
    val cornerSnap: FacecamCornerSnap = FacecamCornerSnap.TOP_RIGHT
) {
    fun clamped(): FacecamConfig {
        val safeSize = sizePercent.coerceIn(MIN_SIZE_PERCENT, MAX_SIZE_PERCENT)
        return copy(
            xPercent = xPercent.coerceIn(0f, 1f),
            yPercent = yPercent.coerceIn(0f, 1f),
            sizePercent = safeSize,
            borderWidthDp = borderWidthDp.coerceIn(0f, 8f),
            opacity = opacity.coerceIn(0.25f, 1f)
        )
    }

    fun computeBoundsPx(containerWidth: Float, containerHeight: Float): FacecamBounds {
        val safeW = containerWidth.coerceAtLeast(1f)
        val safeH = containerHeight.coerceAtLeast(1f)
        val shortEdge = minOf(safeW, safeH)
        val pipW = (shortEdge * sizePercent.coerceIn(MIN_SIZE_PERCENT, MAX_SIZE_PERCENT))
            .coerceIn(48f.coerceAtMost(safeW), safeW * 0.65f)
        val pipH = if (shape == FacecamShape.RECTANGLE) {
            (pipW * 0.75f).coerceAtMost(safeH * 0.65f)
        } else {
            pipW
        }

        val maxLeft = (safeW - pipW).coerceAtLeast(0f)
        val maxTop = (safeH - pipH).coerceAtLeast(0f)

        val resolvedLeft: Float
        val resolvedTop: Float
        when (cornerSnap) {
            FacecamCornerSnap.TOP_LEFT -> {
                val margin = shortEdge * SNAP_MARGIN_PERCENT
                resolvedLeft = margin.coerceIn(0f, maxLeft)
                resolvedTop = margin.coerceIn(0f, maxTop)
            }
            FacecamCornerSnap.TOP_RIGHT -> {
                val margin = shortEdge * SNAP_MARGIN_PERCENT
                resolvedLeft = (safeW - pipW - margin).coerceIn(0f, maxLeft)
                resolvedTop = margin.coerceIn(0f, maxTop)
            }
            FacecamCornerSnap.BOTTOM_LEFT -> {
                val margin = shortEdge * SNAP_MARGIN_PERCENT
                resolvedLeft = margin.coerceIn(0f, maxLeft)
                resolvedTop = (safeH - pipH - margin).coerceIn(0f, maxTop)
            }
            FacecamCornerSnap.BOTTOM_RIGHT -> {
                val margin = shortEdge * SNAP_MARGIN_PERCENT
                resolvedLeft = (safeW - pipW - margin).coerceIn(0f, maxLeft)
                resolvedTop = (safeH - pipH - margin).coerceIn(0f, maxTop)
            }
            FacecamCornerSnap.NONE -> {
                resolvedLeft = (xPercent.coerceIn(0f, 1f) * safeW).coerceIn(0f, maxLeft)
                resolvedTop = (yPercent.coerceIn(0f, 1f) * safeH).coerceIn(0f, maxTop)
            }
        }

        return FacecamBounds(
            leftPx = resolvedLeft,
            topPx = resolvedTop,
            widthPx = pipW,
            heightPx = pipH
        )
    }

    fun withSnappedCorner(
        corner: FacecamCornerSnap,
        previewWidth: Float = 1080f,
        previewHeight: Float = 1920f
    ): FacecamConfig {
        if (corner == FacecamCornerSnap.NONE) return copy(cornerSnap = FacecamCornerSnap.NONE)
        val temp = copy(cornerSnap = corner)
        val bounds = temp.computeBoundsPx(previewWidth, previewHeight)
        return temp.copy(
            xPercent = (bounds.leftPx / previewWidth.coerceAtLeast(1f)).coerceIn(0f, 1f),
            yPercent = (bounds.topPx / previewHeight.coerceAtLeast(1f)).coerceIn(0f, 1f)
        )
    }

    val sizePercentageInt: Int
        get() = (sizePercent * 100f).roundToInt()

    companion object {
        const val MIN_SIZE_PERCENT = 0.12f
        const val MAX_SIZE_PERCENT = 0.45f
        const val SNAP_MARGIN_PERCENT = 0.035f

        val borderPaletteHex: List<Long> = listOf(
            0xFF00E5FF, // Cyan
            0xFF39FF14, // Neon Green
            0xFFFF2A55, // Crimson
            0xFFFFC300, // Gold
            0xFFA855F7, // Violet
            0xFFFFFFFF, // White
            0xFF0F172A  // Obsidian
        )
    }
}
