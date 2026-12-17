package com.brand.screenrec.core.permissions

import android.Manifest
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reusable unit-test stub for [PermissionManager] that can be used across ViewModel tests
 * without Android framework dependencies.
 */
class FakePermissionManager(
    initialState: PermissionState = PermissionState()
) : PermissionManager {

    private val _permissionState = MutableStateFlow(initialState)
    override val permissionState: StateFlow<PermissionState> = _permissionState.asStateFlow()

    var refreshCount: Int = 0
        private set

    fun setState(newState: PermissionState) {
        _permissionState.value = newState
    }

    override fun refreshPermissions() {
        refreshCount++
    }

    override fun onRuntimePermissionResult(
        permission: String,
        isGranted: Boolean,
        shouldShowRationale: Boolean
    ) {
        val nextStatus = when {
            isGranted -> PermissionGrantStatus.Granted
            !shouldShowRationale -> PermissionGrantStatus.PermanentlyDenied
            else -> PermissionGrantStatus.Denied
        }
        _permissionState.update { current ->
            when (permission) {
                Manifest.permission.RECORD_AUDIO -> current.copy(recordAudio = nextStatus)
                Manifest.permission.POST_NOTIFICATIONS -> current.copy(postNotifications = nextStatus)
                Manifest.permission.CAMERA -> current.copy(camera = nextStatus)
                else -> current
            }
        }
    }

    override fun markStepSkipped(step: PermissionStep) {
        if (step.isOptional) {
            _permissionState.update {
                it.copy(skippedOptionalSteps = it.skippedOptionalSteps + step)
            }
        }
    }

    override fun resetSkippedSteps() {
        _permissionState.update { it.copy(skippedOptionalSteps = emptySet()) }
    }

    override fun createAppSettingsIntent(): Intent = Intent("test.APP_SETTINGS")

    override fun createOverlaySettingsIntent(): Intent = Intent("test.OVERLAY_SETTINGS")

    override fun createBatteryOptimizationIntent(): Intent = Intent("test.BATTERY_SETTINGS")
}

private class FakeSystemChecker(
    override var sdkInt: Int = Build.VERSION_CODES.TIRAMISU
) : PermissionSystemChecker {
    val grantedPermissions = mutableSetOf<String>()
    val requestedPermissions = mutableSetOf<String>()
    var overlaySupported: Boolean = true
    var overlayGranted: Boolean = false
    var batteryIgnored: Boolean = false

    override fun isPermissionGranted(permission: String): Boolean = permission in grantedPermissions

    override fun isOverlayFeatureSupported(): Boolean = overlaySupported

    override fun canDrawOverlays(): Boolean = overlaySupported && overlayGranted

    override fun isIgnoringBatteryOptimizations(): Boolean = batteryIgnored

    override fun wasPermissionRequested(permission: String): Boolean = permission in requestedPermissions

    override fun markPermissionRequested(permission: String) {
        requestedPermissions.add(permission)
    }

    override fun createAppSettingsIntent(): Intent = Intent("test.APP_SETTINGS")

    override fun createOverlaySettingsIntent(): Intent = Intent("test.OVERLAY_SETTINGS")

    override fun createBatteryOptimizationIntent(): Intent = Intent("test.BATTERY_SETTINGS")
}

class PermissionManagerTest {

    @Test
    fun `post notifications is NotRequired below API 33`() {
        val checker = FakeSystemChecker(sdkInt = Build.VERSION_CODES.S)
        val manager = DefaultPermissionManager(checker)

        assertEquals(PermissionGrantStatus.NotRequired, manager.permissionState.value.postNotifications)
    }

    @Test
    fun `post notifications is Denied initially on API 33+`() {
        val checker = FakeSystemChecker(sdkInt = Build.VERSION_CODES.TIRAMISU)
        val manager = DefaultPermissionManager(checker)

        assertEquals(PermissionGrantStatus.Denied, manager.permissionState.value.postNotifications)
    }

    @Test
    fun `denying runtime permission without rationale marks PermanentlyDenied`() {
        val checker = FakeSystemChecker(sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        val manager = DefaultPermissionManager(checker)

        manager.onRuntimePermissionResult(
            permission = Manifest.permission.RECORD_AUDIO,
            isGranted = false,
            shouldShowRationale = false
        )

        assertEquals(
            PermissionGrantStatus.PermanentlyDenied,
            manager.permissionState.value.recordAudio
        )
    }

    @Test
    fun `allRequiredGranted succeeds with audio only and tracks No-Overlay Mode independently`() {
        val checker = FakeSystemChecker(sdkInt = Build.VERSION_CODES.S)
        val manager = DefaultPermissionManager(checker)
        assertFalse(manager.permissionState.value.allRequiredGranted)
        assertTrue(manager.permissionState.value.isNoOverlayMode)

        checker.grantedPermissions.add(Manifest.permission.RECORD_AUDIO)
        manager.refreshPermissions()

        assertTrue(manager.permissionState.value.allRequiredGranted)
        assertTrue(manager.permissionState.value.isNoOverlayMode)

        checker.overlayGranted = true
        manager.refreshPermissions()

        assertFalse(manager.permissionState.value.isNoOverlayMode)
        assertEquals(PermissionGrantStatus.Granted, manager.permissionState.value.recordAudio)
        assertEquals(PermissionGrantStatus.Granted, manager.permissionState.value.systemAlertWindow)
    }

    @Test
    fun `unsupported overlay forces NotRequired and No-Overlay Mode`() {
        val checker = FakeSystemChecker(sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE).apply {
            overlaySupported = false
            overlayGranted = true
        }
        val manager = DefaultPermissionManager(checker)

        val state = manager.permissionState.value
        assertFalse(state.overlayFeatureSupported)
        assertEquals(PermissionGrantStatus.NotRequired, state.systemAlertWindow)
        assertTrue(state.isNoOverlayMode)
    }

    @Test
    fun `optional steps can be skipped while required steps cannot`() {
        val checker = FakeSystemChecker(sdkInt = Build.VERSION_CODES.TIRAMISU)
        val manager = DefaultPermissionManager(checker)

        manager.markStepSkipped(PermissionStep.RECORD_AUDIO)
        manager.markStepSkipped(PermissionStep.CAMERA)
        manager.markStepSkipped(PermissionStep.SYSTEM_ALERT_WINDOW)

        val state = manager.permissionState.value
        assertFalse(state.isStepCompleted(PermissionStep.RECORD_AUDIO))
        assertTrue(state.isStepCompleted(PermissionStep.CAMERA))
        assertTrue(state.isStepCompleted(PermissionStep.SYSTEM_ALERT_WINDOW))
    }

    @Test
    fun `fake permission manager tracks refresh count and runtime result`() {
        val fake = FakePermissionManager()
        fake.refreshPermissions()
        fake.onRuntimePermissionResult(
            permission = Manifest.permission.CAMERA,
            isGranted = true,
            shouldShowRationale = false
        )

        assertEquals(1, fake.refreshCount)
        assertEquals(PermissionGrantStatus.Granted, fake.permissionState.value.camera)
    }
}
