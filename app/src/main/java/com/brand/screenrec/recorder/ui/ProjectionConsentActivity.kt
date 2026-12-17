package com.brand.screenrec.recorder.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.brand.screenrec.recorder.controller.DefaultRecorderController
import com.brand.screenrec.recorder.controller.RecorderState
import com.brand.screenrec.recorder.service.ScreenRecordService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Translucent single-purpose Activity launched from FloatingOverlayService, Notification actions,
 * or Quick Settings Tile to ensure RECORD_AUDIO is granted before requesting a fresh, single-use
 * MediaProjection consent token.
 */
@AndroidEntryPoint
class ProjectionConsentActivity : ComponentActivity() {

    @Inject lateinit var recorderController: DefaultRecorderController

    private var captureMode: String = MODE_RECORD

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchProjectionConsent()
        } else {
            recorderController.updateState(
                RecorderState.Error(
                    message = "Microphone permission (RECORD_AUDIO) is required before starting screen recording with audio."
                )
            )
            finishAndSuppressTransition()
        }
    }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            when (captureMode) {
                MODE_SCREENSHOT -> {
                    ContextCompat.startForegroundService(
                        this,
                        ScreenRecordService.createOneShotScreenshotIntent(
                            context = this,
                            resultCode = result.resultCode,
                            projectionData = data
                        )
                    )
                }

                else -> {
                    recorderController.startCountdownAndRecord(
                        resultCode = result.resultCode,
                        projectionData = data
                    )
                }
            }
        }
        finishAndSuppressTransition()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        captureMode = intent?.getStringExtra(EXTRA_CAPTURE_MODE) ?: MODE_RECORD

        val currentState = recorderController.state.value
        if (captureMode == MODE_SCREENSHOT &&
            (currentState is RecorderState.Recording || currentState is RecorderState.Paused)
        ) {
            startService(ScreenRecordService.createScreenshotIntent(this))
            finishAndSuppressTransition()
            return
        }

        if (captureMode == MODE_RECORD &&
            currentState !is RecorderState.Idle &&
            currentState !is RecorderState.Error
        ) {
            finishAndSuppressTransition()
            return
        }

        if (captureMode == MODE_RECORD) {
            val hasRecordAudio = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasRecordAudio) {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
        }

        launchProjectionConsent()
    }

    private fun launchProjectionConsent() {
        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        if (projectionManager == null) {
            recorderController.updateState(
                RecorderState.Error(message = "MediaProjection service unavailable on this device.")
            )
            finishAndSuppressTransition()
            return
        }
        runCatching {
            projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
        }.onFailure { err ->
            recorderController.updateState(
                RecorderState.Error(
                    message = err.localizedMessage ?: "Unable to request screen capture permission."
                )
            )
            finishAndSuppressTransition()
        }
    }

    private fun finishAndSuppressTransition() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val EXTRA_CAPTURE_MODE = "extra_capture_mode"
        const val MODE_RECORD = "mode_record"
        const val MODE_SCREENSHOT = "mode_screenshot"

        fun createRecordIntent(context: Context): Intent =
            Intent(context, ProjectionConsentActivity::class.java).apply {
                putExtra(EXTRA_CAPTURE_MODE, MODE_RECORD)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

        fun createScreenshotIntent(context: Context): Intent =
            Intent(context, ProjectionConsentActivity::class.java).apply {
                putExtra(EXTRA_CAPTURE_MODE, MODE_SCREENSHOT)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }
}
