package com.brand.gamerec.recorder.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.brand.gamerec.recorder.controller.RecorderController
import com.brand.gamerec.recorder.controller.RecorderState
import com.brand.gamerec.recorder.service.ScreenRecordService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Translucent single-purpose Activity launched from FloatingOverlayService or CapturaTileService
 * to obtain a fresh, single-use MediaProjection consent token when starting capture or screenshot.
 */
@AndroidEntryPoint
class ProjectionConsentActivity : ComponentActivity() {

    @Inject lateinit var recorderController: RecorderController

    private var captureMode: String = MODE_RECORD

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

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        if (projectionManager == null) {
            finishAndSuppressTransition()
            return
        }
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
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
