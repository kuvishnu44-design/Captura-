package com.brand.screenrec.recorder.service

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.brand.screenrec.R
import com.brand.screenrec.recorder.controller.RecorderController
import com.brand.screenrec.recorder.controller.RecorderState
import com.brand.screenrec.recorder.ui.ProjectionConsentActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android Quick Settings Tile for starting or stopping screen recording directly from the shade.
 */
@AndroidEntryPoint
class CapturaTileService : TileService() {

    @Inject lateinit var recorderController: RecorderController

    private var listenerScope: CoroutineScope? = null
    private var stateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        stateJob?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        listenerScope = scope
        stateJob = scope.launch {
            recorderController.state.collectLatest { state ->
                updateTile(state)
            }
        }
    }

    override fun onStopListening() {
        stateJob?.cancel()
        stateJob = null
        listenerScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        when (recorderController.state.value) {
            is RecorderState.Recording,
            is RecorderState.Paused,
            is RecorderState.Countdown -> {
                recorderController.stop()
            }

            is RecorderState.Idle,
            is RecorderState.Error -> {
                val consentIntent = ProjectionConsentActivity.createRecordIntent(this)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pendingIntent = PendingIntent.getActivity(
                        this,
                        TILE_REQUEST_CODE,
                        consentIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pendingIntent)
                } else {
                    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
                    startActivityAndCollapse(consentIntent)
                }
            }

            is RecorderState.Saving -> Unit
        }
    }

    private fun updateTile(state: RecorderState) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_record_label)
        when (state) {
            is RecorderState.Recording -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Recording"
                }
            }

            is RecorderState.Paused -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Paused"
                }
            }

            is RecorderState.Countdown -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Starting (${state.secondsRemaining}s)"
                }
            }

            is RecorderState.Saving -> {
                tile.state = Tile.STATE_UNAVAILABLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Saving..."
                }
            }

            is RecorderState.Idle,
            is RecorderState.Error -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to Record"
                }
            }
        }
        tile.updateTile()
    }

    private companion object {
        const val TILE_REQUEST_CODE = 5101
    }
}
