package com.brand.gamerec.ui.screens.trim

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.MediaType
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.data.repository.MediaLibraryRepository
import com.brand.gamerec.recorder.trim.LosslessMediaTrimmer
import com.brand.gamerec.recorder.trim.MediaExportWorker
import com.brand.gamerec.recorder.trim.TrimExportMode
import com.brand.gamerec.recorder.trim.TrimMath
import com.brand.gamerec.recorder.trim.TrimRange
import com.brand.gamerec.recorder.trim.ZoomWindow
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

sealed interface TrimUiState {
    data object Loading : TrimUiState

    data class Ready(
        val recording: RecordingEntity,
        val startMs: Long,
        val endMs: Long,
        val durationMs: Long,
        val currentPositionMs: Long = 0L,
        val isPlaying: Boolean = false,
        val zoomFactor: Float = 1f,
        val zoomWindow: ZoomWindow = ZoomWindow(0L, durationMs.coerceAtLeast(1L)),
        val keyframesMs: List<Long> = emptyList(),
        val thumbnails: List<Bitmap> = emptyList(),
        val isLoadingThumbnails: Boolean = false,
        val exportMode: TrimExportMode = TrimExportMode.LOSSLESS,
        val replaceOriginal: Boolean = false,
        val snappedPreviewRange: TrimRange = TrimRange(startMs, endMs),
        val exportWorkId: UUID? = null,
        val exportProgressPct: Int = 0,
        val exportStatusText: String = "",
        val exportCompletedClipId: Long? = null,
        val exportError: String? = null
    ) : TrimUiState

    data class Error(val message: String) : TrimUiState
}

@HiltViewModel
class TrimViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val repository: MediaLibraryRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val recordingId: Long = savedStateHandle.get<Long>("recordingId") ?: -1L
    private val workManager: WorkManager = WorkManager.getInstance(appContext)

    private val _uiState = MutableStateFlow<TrimUiState>(TrimUiState.Loading)
    val uiState: StateFlow<TrimUiState> = _uiState.asStateFlow()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()

    private var positionTickerJob: Job? = null
    private var thumbnailsJob: Job? = null
    private var exportObserverJob: Job? = null
    private var clipUri: Uri? = null

    init {
        loadClip()
    }

    private fun loadClip() {
        viewModelScope.launch {
            val recording = repository.getRecording(recordingId)
            if (recording == null) {
                _uiState.value = TrimUiState.Error("Recording could not be found.")
                return@launch
            }
            if (recording.mediaType != MediaType.VIDEO) {
                _uiState.value = TrimUiState.Error("Only video recordings can be trimmed.")
                return@launch
            }

            val uri = Uri.parse(recording.mediaUri)
            clipUri = uri
            val duration = recording.durationMs.coerceAtLeast(500L)
            val initialRange = TrimMath.clampTrimRange(0L, duration, duration)
            val initialWindow = ZoomWindow(0L, duration)

            _uiState.value = TrimUiState.Ready(
                recording = recording,
                startMs = initialRange.startMs,
                endMs = initialRange.endMs,
                durationMs = duration,
                currentPositionMs = initialRange.startMs,
                zoomFactor = 1f,
                zoomWindow = initialWindow,
                isLoadingThumbnails = true,
                snappedPreviewRange = initialRange
            )

            attachPlayerListeners()
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = false

            startPositionTicker()
            loadKeyframes(uri)
            loadThumbnailsForWindow(uri, initialWindow)
        }
    }

    private fun attachPlayerListeners() {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateReady { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val ready = _uiState.value as? TrimUiState.Ready ?: return
                if (playbackState == Player.STATE_READY) {
                    val actualDuration = exoPlayer.duration.takeIf { it > 0L } ?: ready.durationMs
                    if (actualDuration != ready.durationMs && actualDuration >= 500L) {
                        val clamped = TrimMath.clampTrimRange(ready.startMs, ready.endMs.coerceAtMost(actualDuration), actualDuration)
                        val newEnd = if (ready.endMs >= ready.durationMs - 100L) actualDuration else clamped.endMs
                        val updatedRange = TrimMath.clampTrimRange(clamped.startMs, newEnd, actualDuration)
                        val newWindow = TrimMath.computeZoomWindow(
                            focusMs = (updatedRange.startMs + updatedRange.endMs) / 2L,
                            durationMs = actualDuration,
                            zoomFactor = ready.zoomFactor
                        )
                        val snapped = TrimMath.snapRangeToKeyframes(
                            updatedRange.startMs,
                            updatedRange.endMs,
                            ready.keyframesMs,
                            actualDuration
                        )
                        _uiState.value = ready.copy(
                            durationMs = actualDuration,
                            startMs = updatedRange.startMs,
                            endMs = updatedRange.endMs,
                            zoomWindow = newWindow,
                            snappedPreviewRange = snapped
                        )
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    exoPlayer.pause()
                    exoPlayer.seekTo(ready.startMs)
                    updateReady { it.copy(isPlaying = false, currentPositionMs = ready.startMs) }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _uiState.value = TrimUiState.Error(
                    error.localizedMessage ?: "Unable to preview this video clip."
                )
            }
        })
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = viewModelScope.launch {
            while (isActive) {
                val ready = _uiState.value as? TrimUiState.Ready
                if (ready != null) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    if (exoPlayer.isPlaying && pos >= ready.endMs) {
                        exoPlayer.pause()
                        exoPlayer.seekTo(ready.startMs)
                        updateReady {
                            it.copy(
                                isPlaying = false,
                                currentPositionMs = ready.startMs
                            )
                        }
                    } else if (pos != ready.currentPositionMs) {
                        updateReady { it.copy(currentPositionMs = pos) }
                    }
                }
                delay(60L)
            }
        }
    }

    private fun loadKeyframes(uri: Uri) {
        viewModelScope.launch {
            val keyframes = withContext(ioDispatcher) {
                LosslessMediaTrimmer.extractKeyframesMs(appContext, uri)
            }
            updateReady { ready ->
                val snapped = TrimMath.snapRangeToKeyframes(
                    startMs = ready.startMs,
                    endMs = ready.endMs,
                    keyframePositionsMs = keyframes,
                    durationMs = ready.durationMs
                )
                ready.copy(
                    keyframesMs = keyframes,
                    snappedPreviewRange = snapped
                )
            }
        }
    }

    private fun loadThumbnailsForWindow(uri: Uri, window: ZoomWindow) {
        thumbnailsJob?.cancel()
        thumbnailsJob = viewModelScope.launch {
            updateReady { it.copy(isLoadingThumbnails = true) }
            val bitmaps = withContext(ioDispatcher) {
                extractFilmstripBitmaps(uri, window, frameCount = THUMBNAIL_COUNT)
            }
            updateReady {
                it.copy(
                    thumbnails = bitmaps,
                    isLoadingThumbnails = false
                )
            }
        }
    }

    private fun extractFilmstripBitmaps(
        uri: Uri,
        window: ZoomWindow,
        frameCount: Int
    ): List<Bitmap> {
        val retriever = MediaMetadataRetriever()
        val result = ArrayList<Bitmap>(frameCount)
        try {
            retriever.setDataSource(appContext, uri)
            val span = window.spanMs.coerceAtLeast(1L)
            for (i in 0 until frameCount) {
                val fraction = if (frameCount <= 1) 0f else i.toFloat() / (frameCount - 1).toFloat()
                val timeUs = (window.startMs + (span * fraction).toLong()) * 1000L
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        160,
                        96
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (frame != null) {
                    result += frame
                }
            }
        } catch (_: Throwable) {
            // Return whatever frames succeeded
        } finally {
            runCatching { retriever.release() }
        }
        return result
    }

    fun updateStartMs(rawStartMs: Long) {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        val clamped = TrimMath.clampTrimRange(
            startMs = rawStartMs,
            endMs = ready.endMs,
            durationMs = ready.durationMs
        )
        val snapped = TrimMath.snapRangeToKeyframes(
            startMs = clamped.startMs,
            endMs = clamped.endMs,
            keyframePositionsMs = ready.keyframesMs,
            durationMs = ready.durationMs
        )
        if (exoPlayer.isPlaying) exoPlayer.pause()
        exoPlayer.seekTo(clamped.startMs)
        _uiState.value = ready.copy(
            startMs = clamped.startMs,
            endMs = clamped.endMs,
            currentPositionMs = clamped.startMs,
            snappedPreviewRange = snapped
        )
    }

    fun updateEndMs(rawEndMs: Long) {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        val clamped = TrimMath.clampTrimRange(
            startMs = ready.startMs,
            endMs = rawEndMs,
            durationMs = ready.durationMs
        )
        val snapped = TrimMath.snapRangeToKeyframes(
            startMs = clamped.startMs,
            endMs = clamped.endMs,
            keyframePositionsMs = ready.keyframesMs,
            durationMs = ready.durationMs
        )
        if (exoPlayer.isPlaying) exoPlayer.pause()
        exoPlayer.seekTo(clamped.endMs)
        _uiState.value = ready.copy(
            startMs = clamped.startMs,
            endMs = clamped.endMs,
            currentPositionMs = clamped.endMs,
            snappedPreviewRange = snapped
        )
    }

    fun nudgeStartMs(deltaMs: Long) {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        updateStartMs(ready.startMs + deltaMs)
    }

    fun nudgeEndMs(deltaMs: Long) {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        updateEndMs(ready.endMs + deltaMs)
    }

    fun seekTo(positionMs: Long) {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        val target = positionMs.coerceIn(0L, ready.durationMs)
        exoPlayer.seekTo(target)
        updateReady { it.copy(currentPositionMs = target) }
    }

    fun togglePlayPause() {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            val pos = exoPlayer.currentPosition
            if (pos < ready.startMs || pos >= ready.endMs) {
                exoPlayer.seekTo(ready.startMs)
            }
            exoPlayer.play()
        }
    }

    fun previewSelectedRange() {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        exoPlayer.seekTo(ready.startMs)
        exoPlayer.play()
        updateReady { it.copy(currentPositionMs = ready.startMs) }
    }

    fun setZoomFactor(factor: Float) {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        val safeZoom = factor.coerceIn(1f, 8f)
        val focusMs = if (ready.currentPositionMs in ready.startMs..ready.endMs) {
            ready.currentPositionMs
        } else {
            (ready.startMs + ready.endMs) / 2L
        }
        val newWindow = TrimMath.computeZoomWindow(
            focusMs = focusMs,
            durationMs = ready.durationMs,
            zoomFactor = safeZoom
        )
        _uiState.value = ready.copy(
            zoomFactor = safeZoom,
            zoomWindow = newWindow
        )
        clipUri?.let { uri ->
            loadThumbnailsForWindow(uri, newWindow)
        }
    }

    fun setExportMode(mode: TrimExportMode) {
        updateReady { ready ->
            ready.copy(
                exportMode = mode,
                replaceOriginal = if (mode == TrimExportMode.GIF) false else ready.replaceOriginal
            )
        }
    }

    fun setReplaceOriginal(replace: Boolean) {
        updateReady { ready ->
            ready.copy(
                replaceOriginal = if (ready.exportMode == TrimExportMode.GIF) false else replace
            )
        }
    }

    fun startExport() {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        if (ready.exportWorkId != null) return

        exoPlayer.pause()

        val request = OneTimeWorkRequestBuilder<MediaExportWorker>()
            .setInputData(
                workDataOf(
                    MediaExportWorker.KEY_RECORDING_ID to ready.recording.id,
                    MediaExportWorker.KEY_START_MS to ready.startMs,
                    MediaExportWorker.KEY_END_MS to ready.endMs,
                    MediaExportWorker.KEY_EXPORT_MODE to ready.exportMode.name,
                    MediaExportWorker.KEY_REPLACE_ORIGINAL to ready.replaceOriginal
                )
            )
            .build()

        workManager.enqueue(request)
        updateReady {
            it.copy(
                exportWorkId = request.id,
                exportProgressPct = 0,
                exportStatusText = "Starting ${ready.exportMode.label}...",
                exportCompletedClipId = null,
                exportError = null
            )
        }

        observeExportWork(request.id)
    }

    private fun observeExportWork(workId: UUID) {
        exportObserverJob?.cancel()
        exportObserverJob = viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(workId).collect { info ->
                if (info == null) return@collect
                when (info.state) {
                    WorkInfo.State.ENQUEUED,
                    WorkInfo.State.BLOCKED -> {
                        updateReady {
                            it.copy(
                                exportProgressPct = 0,
                                exportStatusText = "Queued for export..."
                            )
                        }
                    }

                    WorkInfo.State.RUNNING -> {
                        val pct = info.progress.getInt(MediaExportWorker.KEY_PROGRESS, 0)
                        val status = info.progress.getString(MediaExportWorker.KEY_STATUS) ?: "Exporting..."
                        updateReady {
                            it.copy(
                                exportProgressPct = pct,
                                exportStatusText = status
                            )
                        }
                    }

                    WorkInfo.State.SUCCEEDED -> {
                        val outId = info.outputData.getLong(MediaExportWorker.KEY_OUTPUT_RECORDING_ID, -1L)
                            .takeIf { id -> id > 0L }
                        updateReady {
                            it.copy(
                                exportWorkId = null,
                                exportProgressPct = 100,
                                exportStatusText = "Export complete",
                                exportCompletedClipId = outId,
                                exportError = null
                            )
                        }
                    }

                    WorkInfo.State.FAILED -> {
                        val err = info.outputData.getString(MediaExportWorker.KEY_ERROR) ?: "Export failed."
                        updateReady {
                            it.copy(
                                exportWorkId = null,
                                exportError = err
                            )
                        }
                    }

                    WorkInfo.State.CANCELLED -> {
                        updateReady {
                            it.copy(
                                exportWorkId = null,
                                exportError = "Export cancelled."
                            )
                        }
                    }
                }
            }
        }
    }

    fun cancelExport() {
        val ready = _uiState.value as? TrimUiState.Ready ?: return
        val id = ready.exportWorkId ?: return
        workManager.cancelWorkById(id)
        updateReady {
            it.copy(
                exportWorkId = null,
                exportStatusText = "",
                exportProgressPct = 0
            )
        }
    }

    fun clearExportBanner() {
        updateReady {
            it.copy(
                exportCompletedClipId = null,
                exportError = null
            )
        }
    }

    private inline fun updateReady(transform: (TrimUiState.Ready) -> TrimUiState.Ready) {
        val current = _uiState.value
        if (current is TrimUiState.Ready) {
            _uiState.value = transform(current)
        }
    }

    override fun onCleared() {
        super.onCleared()
        positionTickerJob?.cancel()
        thumbnailsJob?.cancel()
        exportObserverJob?.cancel()
        exoPlayer.release()
    }

    companion object {
        private const val THUMBNAIL_COUNT = 12
    }
}
