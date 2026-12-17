package com.brand.gamerec.core.permissions

import android.Manifest

sealed interface PermissionGrantStatus {
    data object Granted : PermissionGrantStatus
    data object Denied : PermissionGrantStatus
    data object PermanentlyDenied : PermissionGrantStatus
    data object NotRequired : PermissionGrantStatus
}

enum class PermissionStep(
    val isOptional: Boolean,
    val manifestPermission: String?
) {
    RECORD_AUDIO(
        isOptional = false,
        manifestPermission = Manifest.permission.RECORD_AUDIO
    ),
    POST_NOTIFICATIONS(
        isOptional = false,
        manifestPermission = Manifest.permission.POST_NOTIFICATIONS
    ),
    SYSTEM_ALERT_WINDOW(
        isOptional = true,
        manifestPermission = Manifest.permission.SYSTEM_ALERT_WINDOW
    ),
    CAMERA(
        isOptional = true,
        manifestPermission = Manifest.permission.CAMERA
    ),
    BATTERY_OPTIMIZATION(
        isOptional = true,
        manifestPermission = null
    )
}

data class PermissionState(
    val recordAudio: PermissionGrantStatus = PermissionGrantStatus.Denied,
    val postNotifications: PermissionGrantStatus = PermissionGrantStatus.Denied,
    val systemAlertWindow: PermissionGrantStatus = PermissionGrantStatus.Denied,
    val overlayFeatureSupported: Boolean = true,
    val camera: PermissionGrantStatus = PermissionGrantStatus.Denied,
    val batteryOptimization: PermissionGrantStatus = PermissionGrantStatus.Denied,
    val skippedOptionalSteps: Set<PermissionStep> = emptySet()
) {
    /**
     * Core capture works with Audio + Notifications only.
     * Floating overlay permission is strictly optional everywhere.
     */
    val allRequiredGranted: Boolean
        get() = recordAudio == PermissionGrantStatus.Granted &&
            (postNotifications == PermissionGrantStatus.Granted ||
                postNotifications == PermissionGrantStatus.NotRequired)

    /**
     * Automatically true whenever the device lacks overlay settings / Android Go blocks overlays,
     * OR the user has not granted Display Over Other Apps.
     */
    val isNoOverlayMode: Boolean
        get() = !overlayFeatureSupported || systemAlertWindow != PermissionGrantStatus.Granted

    fun statusFor(step: PermissionStep): PermissionGrantStatus = when (step) {
        PermissionStep.RECORD_AUDIO -> recordAudio
        PermissionStep.POST_NOTIFICATIONS -> postNotifications
        PermissionStep.SYSTEM_ALERT_WINDOW -> systemAlertWindow
        PermissionStep.CAMERA -> camera
        PermissionStep.BATTERY_OPTIMIZATION -> batteryOptimization
    }

    fun isStepCompleted(step: PermissionStep): Boolean {
        val status = statusFor(step)
        return status == PermissionGrantStatus.Granted ||
            status == PermissionGrantStatus.NotRequired ||
            (step.isOptional && step in skippedOptionalSteps)
    }

    fun firstPendingStep(): PermissionStep? =
        PermissionStep.entries.firstOrNull { !isStepCompleted(it) }
}
