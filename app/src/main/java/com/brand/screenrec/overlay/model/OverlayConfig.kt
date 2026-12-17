package com.brand.screenrec.overlay.model

enum class OverlayIconStyle(val label: String) {
    NEON_RING("Neon Ring"),
    TACTICAL_HEX("Precision Hex"),
    MINIMAL_DOT("Minimal Dot")
}

enum class OverlayTimerStyle(val label: String) {
    PILL("Pill"),
    TEXT_ONLY("Text Only"),
    HIDDEN("Hidden")
}

enum class OverlayExpandDirection(val label: String) {
    RADIAL("Radial"),
    HORIZONTAL("Horizontal"),
    VERTICAL("Vertical")
}

enum class OverlayHandedness(val label: String) {
    RIGHT("Right-Handed"),
    LEFT("Left-Handed")
}

enum class OverlayAction(val label: String) {
    RECORD_STOP("Record / Stop"),
    PAUSE_RESUME("Pause / Resume"),
    SCREENSHOT("Screenshot"),
    SETTINGS("Settings"),
    HIDE("Hide Bubble"),
    CLOSE("Close")
}

data class OverlayConfig(
    val enabled: Boolean = false,
    val bubbleSizeDp: Float = 58f,
    val opacity: Float = 0.92f,
    val customAccentHex: Long? = null,
    val iconStyle: OverlayIconStyle = OverlayIconStyle.NEON_RING,
    val buttonOrder: List<OverlayAction> = OverlayAction.entries,
    val enabledButtons: Set<OverlayAction> = OverlayAction.entries.toSet(),
    val timerStyle: OverlayTimerStyle = OverlayTimerStyle.PILL,
    val expandDirection: OverlayExpandDirection = OverlayExpandDirection.RADIAL,
    val handedness: OverlayHandedness = OverlayHandedness.RIGHT,
    val idleAutoHideEnabled: Boolean = true,
    val idleAutoHideSeconds: Int = 5,
    val hideDuringRecording: Boolean = false,
    val excludeFromRecording: Boolean = true,
    val shakeToStopEnabled: Boolean = false,
    val shakeSensitivityG: Float = 1.8f,
    val portraitXFraction: Float = 1.0f,
    val portraitYFraction: Float = 0.35f,
    val landscapeXFraction: Float = 1.0f,
    val landscapeYFraction: Float = 0.30f
) {
    val activeOrderedButtons: List<OverlayAction>
        get() = buttonOrder.filter { it in enabledButtons }
}
