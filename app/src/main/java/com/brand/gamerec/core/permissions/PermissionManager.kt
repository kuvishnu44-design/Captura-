package com.brand.gamerec.core.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

interface PermissionManager {
    val permissionState: StateFlow<PermissionState>

    fun refreshPermissions()

    fun onRuntimePermissionResult(
        permission: String,
        isGranted: Boolean,
        shouldShowRationale: Boolean
    )

    fun markStepSkipped(step: PermissionStep)

    fun resetSkippedSteps()

    fun createAppSettingsIntent(): Intent

    fun createOverlaySettingsIntent(): Intent

    fun createBatteryOptimizationIntent(): Intent
}

interface PermissionSystemChecker {
    val sdkInt: Int
    fun isPermissionGranted(permission: String): Boolean
    fun isOverlayFeatureSupported(): Boolean = true
    fun canDrawOverlays(): Boolean
    fun isIgnoringBatteryOptimizations(): Boolean
    fun wasPermissionRequested(permission: String): Boolean
    fun markPermissionRequested(permission: String)
    fun createAppSettingsIntent(): Intent
    fun createOverlaySettingsIntent(): Intent
    fun createBatteryOptimizationIntent(): Intent
}

@Singleton
class AndroidPermissionSystemChecker @Inject constructor(
    @ApplicationContext private val context: Context
) : PermissionSystemChecker {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override val sdkInt: Int
        get() = Build.VERSION.SDK_INT

    override fun isPermissionGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    override fun isOverlayFeatureSupported(): Boolean {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        if (activityManager?.isLowRamDevice == true) {
            // Android Go / low-RAM builds disallow SYSTEM_ALERT_WINDOW altogether
            return false
        }
        val overlayIntent = createOverlaySettingsIntent()
        val hasSettingsScreen = overlayIntent.resolveActivity(context.packageManager) != null
        return hasSettingsScreen
    }

    override fun canDrawOverlays(): Boolean {
        if (!isOverlayFeatureSupported()) return false
        return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    override fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    override fun wasPermissionRequested(permission: String): Boolean =
        prefs.getBoolean(KEY_PREFIX + permission, false)

    override fun markPermissionRequested(permission: String) {
        prefs.edit().putBoolean(KEY_PREFIX + permission, true).apply()
    }

    override fun createAppSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    override fun createOverlaySettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    override fun createBatteryOptimizationIntent(): Intent {
        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return if (listIntent.resolveActivity(context.packageManager) != null) {
            listIntent
        } else {
            createAppSettingsIntent()
        }
    }

    private companion object {
        const val PREFS_NAME = "captura_permission_prefs"
        const val KEY_PREFIX = "requested_"
    }
}

@Singleton
class DefaultPermissionManager @Inject constructor(
    private val checker: PermissionSystemChecker
) : PermissionManager {

    private val permanentlyDeniedPermissions = mutableSetOf<String>()
    private val skippedSteps = mutableSetOf<PermissionStep>()

    private val _permissionState = MutableStateFlow(evaluateState())
    override val permissionState: StateFlow<PermissionState> = _permissionState.asStateFlow()

    override fun refreshPermissions() {
        _permissionState.update { evaluateState() }
    }

    override fun onRuntimePermissionResult(
        permission: String,
        isGranted: Boolean,
        shouldShowRationale: Boolean
    ) {
        checker.markPermissionRequested(permission)

        if (isGranted) {
            permanentlyDeniedPermissions.remove(permission)
        } else if (!shouldShowRationale) {
            permanentlyDeniedPermissions.add(permission)
        } else {
            permanentlyDeniedPermissions.remove(permission)
        }

        _permissionState.update { evaluateState() }
    }

    override fun markStepSkipped(step: PermissionStep) {
        if (step.isOptional) {
            skippedSteps.add(step)
            _permissionState.update { evaluateState() }
        }
    }

    override fun resetSkippedSteps() {
        skippedSteps.clear()
        _permissionState.update { evaluateState() }
    }

    override fun createAppSettingsIntent(): Intent = checker.createAppSettingsIntent()

    override fun createOverlaySettingsIntent(): Intent = checker.createOverlaySettingsIntent()

    override fun createBatteryOptimizationIntent(): Intent = checker.createBatteryOptimizationIntent()

    private fun evaluateState(): PermissionState {
        val audioStatus = evaluateRuntimePermission(Manifest.permission.RECORD_AUDIO)
        val notifStatus = if (checker.sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            evaluateRuntimePermission(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionGrantStatus.NotRequired
        }
        val overlaySupported = checker.isOverlayFeatureSupported()
        val overlayStatus = when {
            !overlaySupported -> PermissionGrantStatus.NotRequired
            checker.canDrawOverlays() -> PermissionGrantStatus.Granted
            else -> PermissionGrantStatus.Denied
        }
        val cameraStatus = evaluateRuntimePermission(Manifest.permission.CAMERA)
        val batteryStatus = if (checker.isIgnoringBatteryOptimizations()) {
            PermissionGrantStatus.Granted
        } else {
            PermissionGrantStatus.Denied
        }

        return PermissionState(
            recordAudio = audioStatus,
            postNotifications = notifStatus,
            systemAlertWindow = overlayStatus,
            overlayFeatureSupported = overlaySupported,
            camera = cameraStatus,
            batteryOptimization = batteryStatus,
            skippedOptionalSteps = skippedSteps.toSet()
        )
    }

    private fun evaluateRuntimePermission(permission: String): PermissionGrantStatus {
        return if (checker.isPermissionGranted(permission)) {
            permanentlyDeniedPermissions.remove(permission)
            PermissionGrantStatus.Granted
        } else if (permission in permanentlyDeniedPermissions) {
            PermissionGrantStatus.PermanentlyDenied
        } else {
            PermissionGrantStatus.Denied
        }
    }
}
