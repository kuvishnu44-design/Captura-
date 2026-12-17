package com.brand.gamerec.ui.screens.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.EditorDraftDao
import com.brand.gamerec.data.local.RecordingDao
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.data.repository.MediaLibraryRepository
import com.brand.gamerec.recorder.editor.EditorExportEngine
import com.brand.gamerec.recorder.editor.EditorExportOutput
import com.brand.gamerec.recorder.editor.EditorProject
import com.brand.gamerec.recorder.editor.EditorSegment
import com.brand.gamerec.recorder.editor.ExportConfig
import com.brand.gamerec.recorder.editor.ExportPreset
import com.brand.gamerec.recorder.editor.ExportResolution
import com.brand.gamerec.settings.VideoCodec
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface ExportPhase {
    data object Configuring : ExportPhase
    data class Exporting(val progressPct: Int) : ExportPhase
    data class Completed(val output: EditorExportOutput) : ExportPhase
    data class Failed(val errorMessage: String) : ExportPhase
}

sealed interface ExportUiState {
    data object Loading : ExportUiState
    data class Ready(
        val recording: RecordingEntity,
        val project: EditorProject,
        val config: ExportConfig,
        val phase: ExportPhase = ExportPhase.Configuring
    ) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

sealed interface ExportUiEvent {
    data class LaunchShareChooser(val intent: Intent) : ExportUiEvent
    data class OpenPlayer(val entityId: Long) : ExportUiEvent
    data class ShowMessage(val message: String) : ExportUiEvent
    data object DeletedAndBack : ExportUiEvent
}

@HiltViewModel
class ExportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val repository: MediaLibraryRepository,
    private val recordingDao: RecordingDao,
    private val editorDraftDao: EditorDraftDao,
    private val exportEngine: EditorExportEngine,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val recordingId: Long = savedStateHandle.get<Long>("recordingId") ?: -1L

    private val _uiState = MutableStateFlow<ExportUiState>(ExportUiState.Loading)
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    private val _events = Channel<ExportUiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var exportJob: Job? = null

    init {
        loadProjectForExport()
    }

    private fun loadProjectForExport() {
        viewModelScope.launch {
            val recording = repository.getRecording(recordingId)
            if (recording == null) {
                _uiState.value = ExportUiState.Error("Source video could not be found.")
                return@launch
            }
            val savedDraft = withContext(ioDispatcher) { editorDraftDao.getDraft(recordingId) }
            val restored = savedDraft?.let { EditorProject.fromJson(it.projectJson).getOrNull() }
                ?.takeIf { it.segments.isNotEmpty() }

            val dur = recording.durationMs.coerceAtLeast(500L)
            val project = restored ?: EditorProject(
                recordingId = recording.id,
                segments = listOf(
                    EditorSegment(
                        uri = recording.mediaUri,
                        label = recording.title,
                        sourceDurationMs = dur,
                        trimStartMs = 0L,
                        trimEndMs = dur
                    )
                )
            )

            val initialConfig = ExportConfig.fromPreset(
                preset = ExportPreset.HIGH_QUALITY,
                sourceWidth = recording.width,
                sourceHeight = recording.height,
                sourceFps = recording.fps,
                sourceBitrateBps = recording.bitrateBps,
                sourceCodecLabel = recording.codec
            )

            _uiState.value = ExportUiState.Ready(
                recording = recording,
                project = project,
                config = initialConfig
            )
        }
    }

    fun applyPreset(preset: ExportPreset) {
        updateReady { ready ->
            val rec = ready.recording
            ready.copy(
                config = ExportConfig.fromPreset(
                    preset = preset,
                    sourceWidth = rec.width,
                    sourceHeight = rec.height,
                    sourceFps = rec.fps,
                    sourceBitrateBps = rec.bitrateBps,
                    sourceCodecLabel = rec.codec
                )
            )
        }
    }

    fun setResolution(res: ExportResolution) {
        updateReady { ready ->
            ready.copy(config = ready.config.copy(resolution = res))
        }
    }

    fun setCustomDimensions(width: Int, height: Int) {
        updateReady { ready ->
            ready.copy(
                config = ready.config.copy(
                    resolution = ExportResolution.CUSTOM,
                    customWidth = ExportConfig.roundToEven(width),
                    customHeight = ExportConfig.roundToEven(height)
                )
            )
        }
    }

    fun setFps(fps: Int, custom: Boolean) {
        val clamped = fps.coerceIn(24, 120)
        updateReady { ready ->
            ready.copy(config = ready.config.copy(fps = clamped, isCustomFps = custom))
        }
    }

    fun setBitrateMbps(mbps: Float) {
        val clamped = mbps.coerceIn(1f, 80f)
        updateReady { ready ->
            ready.copy(config = ready.config.copy(bitrateMbps = clamped))
        }
    }

    fun setCodec(codec: VideoCodec) {
        updateReady { ready ->
            ready.copy(config = ready.config.copy(codec = codec))
        }
    }

    fun setAudioBitrateKbps(kbps: Int) {
        updateReady { ready ->
            ready.copy(config = ready.config.copy(audioBitrateKbps = kbps.coerceIn(64, 320)))
        }
    }

    fun startExport() {
        val ready = _uiState.value as? ExportUiState.Ready ?: return
        if (ready.phase is ExportPhase.Exporting) return

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            updateReady { it.copy(phase = ExportPhase.Exporting(progressPct = 0)) }
            try {
                val result = exportEngine.exportProject(
                    project = ready.project,
                    baseEntity = ready.recording,
                    exportConfig = ready.config,
                    onProgress = { pct ->
                        updateReady { current ->
                            if (current.phase is ExportPhase.Exporting) {
                                current.copy(phase = ExportPhase.Exporting(pct.coerceIn(0, 100)))
                            } else current
                        }
                    }
                )
                result.onSuccess { output ->
                    updateReady { it.copy(phase = ExportPhase.Completed(output)) }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    updateReady {
                        it.copy(
                            phase = ExportPhase.Failed(
                                err.localizedMessage ?: "Export failed during transcoding."
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                updateReady { it.copy(phase = ExportPhase.Configuring) }
                _events.send(ExportUiEvent.ShowMessage("Export cancelled."))
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        updateReady { it.copy(phase = ExportPhase.Configuring) }
    }

    fun retryConfigure() {
        updateReady { it.copy(phase = ExportPhase.Configuring) }
    }

    fun shareOutput(output: EditorExportOutput) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, output.mediaUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        viewModelScope.launch {
            _events.send(ExportUiEvent.LaunchShareChooser(Intent.createChooser(shareIntent, "Share ${output.displayName}")))
        }
    }

    fun openOutput(output: EditorExportOutput) {
        viewModelScope.launch {
            _events.send(ExportUiEvent.OpenPlayer(output.entityId))
        }
    }

    fun deleteOutput(output: EditorExportOutput) {
        viewModelScope.launch {
            val deleted = withContext(ioDispatcher) {
                runCatching {
                    val rows = appContext.contentResolver.delete(output.mediaUri, null, null)
                    recordingDao.deleteById(output.entityId)
                    rows >= 0
                }.getOrDefault(false)
            }
            if (deleted) {
                _events.send(ExportUiEvent.ShowMessage("Exported file deleted."))
                _events.send(ExportUiEvent.DeletedAndBack)
            } else {
                _events.send(ExportUiEvent.ShowMessage("Unable to delete exported file."))
            }
        }
    }

    private inline fun updateReady(transform: (ExportUiState.Ready) -> ExportUiState.Ready) {
        val current = _uiState.value
        if (current is ExportUiState.Ready) {
            _uiState.value = transform(current)
        }
    }

    override fun onCleared() {
        super.onCleared()
        exportJob?.cancel()
    }
}
