package com.brand.gamerec.ui.screens.editor

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.EditorDraftDao
import com.brand.gamerec.data.local.EditorDraftEntity
import com.brand.gamerec.data.local.MediaType
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.data.repository.MediaLibraryRepository
import com.brand.gamerec.recorder.editor.ColorFilterConfig
import com.brand.gamerec.recorder.editor.CropAspectPreset
import com.brand.gamerec.recorder.editor.CropConfig
import com.brand.gamerec.recorder.editor.EditorExportEngine
import com.brand.gamerec.recorder.editor.EditorProject
import com.brand.gamerec.recorder.editor.EditorSegment
import com.brand.gamerec.recorder.editor.EditorStickerOverlay
import com.brand.gamerec.recorder.editor.EditorTextOverlay
import com.brand.gamerec.recorder.editor.EditorTool
import com.brand.gamerec.recorder.editor.EditorUndoRedoHistory
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToLong

sealed interface EditorUiState {
    data object Loading : EditorUiState

    data class Ready(
        val recording: RecordingEntity,
        val project: EditorProject,
        val selectedTool: EditorTool = EditorTool.TRIM,
        val activeSegmentIndex: Int = 0,
        val playheadMs: Long = 0L,
        val isPlaying: Boolean = false,
        val canUndo: Boolean = false,
        val canRedo: Boolean = false,
        val autosaveLabel: String = "Draft ready",
        val isBusy: Boolean = false,
        val busyLabel: String = "",
        val selectedOverlayId: String? = null
    ) : EditorUiState

    data class Error(val message: String) : EditorUiState
}

sealed interface EditorUiEvent {
    data class ShowMessage(val message: String) : EditorUiEvent
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val repository: MediaLibraryRepository,
    private val editorDraftDao: EditorDraftDao,
    private val exportEngine: EditorExportEngine,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val recordingId: Long = savedStateHandle.get<Long>("recordingId") ?: -1L
    private val history = EditorUndoRedoHistory()

    private val _uiState = MutableStateFlow<EditorUiState>(EditorUiState.Loading)
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _events = Channel<EditorUiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private val musicPlayer: ExoPlayer = ExoPlayer.Builder(appContext).apply {
        // Dedicated lightweight player for optional background music preview
    }.build().apply {
        repeatMode = Player.REPEAT_MODE_ALL
    }

    private var tickerJob: Job? = null
    private var autosaveJob: Job? = null
    private var lastPlaylistKey: String = ""
    private var lastMusicUri: String? = null

    init {
        loadEditorProject()
    }

    private fun loadEditorProject() {
        viewModelScope.launch {
            val recording = repository.getRecording(recordingId)
            if (recording == null) {
                _uiState.value = EditorUiState.Error("Recording could not be found.")
                return@launch
            }
            if (recording.mediaType != MediaType.VIDEO) {
                _uiState.value = EditorUiState.Error("Only video clips can be opened in the Video Editor.")
                return@launch
            }

            val savedDraft = withContext(ioDispatcher) {
                editorDraftDao.getDraft(recordingId)
            }
            val restoredProject = savedDraft?.let {
                EditorProject.fromJson(it.projectJson).getOrNull()
            }?.takeIf { it.segments.isNotEmpty() }

            val initialDurationMs = recording.durationMs.coerceAtLeast(500L)
            val project = restoredProject ?: EditorProject(
                recordingId = recording.id,
                segments = listOf(
                    EditorSegment(
                        uri = recording.mediaUri,
                        label = recording.title,
                        sourceDurationMs = initialDurationMs,
                        trimStartMs = 0L,
                        trimEndMs = initialDurationMs
                    )
                )
            )

            val autosaveLabel = if (savedDraft != null) {
                "Autosaved ${formatClock(savedDraft.updatedAtEpochMs)}"
            } else {
                "Autosaved"
            }

            _uiState.value = EditorUiState.Ready(
                recording = recording,
                project = project,
                autosaveLabel = autosaveLabel
            )

            attachPlayerListeners()
            syncExoPlayerWithProject(project, forceSeekStart = true)
            startTicker()
        }
    }

    private fun attachPlayerListeners() {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateReady { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    if (lastMusicUri != null && !musicPlayer.isPlaying) {
                        musicPlayer.play()
                    }
                } else {
                    if (musicPlayer.isPlaying) musicPlayer.pause()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    exoPlayer.pause()
                    exoPlayer.seekTo(0, 0L)
                    musicPlayer.pause()
                    musicPlayer.seekTo(0L)
                    updateReady { it.copy(isPlaying = false, playheadMs = 0L) }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                viewModelScope.launch {
                    _events.send(EditorUiEvent.ShowMessage("Preview error: ${error.localizedMessage ?: "Unsupported stream"}"))
                }
            }
        })
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val ready = _uiState.value as? EditorUiState.Ready
                if (ready != null) {
                    val globalPos = computeGlobalPlayheadMs(ready.project)
                    if (globalPos != ready.playheadMs) {
                        updateReady { it.copy(playheadMs = globalPos) }
                    }
                }
                delay(50L)
            }
        }
    }

    private fun computeGlobalPlayheadMs(project: EditorProject): Long {
        val currentIdx = exoPlayer.currentMediaItemIndex.coerceIn(0, project.segments.lastIndex.coerceAtLeast(0))
        var offset = 0L
        for (i in 0 until currentIdx) {
            offset += project.segments.getOrNull(i)?.activeDurationMs ?: 0L
        }
        val localPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        return (offset + localPos).coerceIn(0L, project.rawTotalDurationMs)
    }

    private fun syncExoPlayerWithProject(project: EditorProject, forceSeekStart: Boolean = false) {
        val playlistKey = project.segments.joinToString("|") {
            "${it.id}:${it.uri}:${it.trimStartMs}:${it.trimEndMs}"
        }
        if (playlistKey != lastPlaylistKey) {
            lastPlaylistKey = playlistKey
            val wasPlaying = exoPlayer.isPlaying
            val items = project.segments.map { seg ->
                MediaItem.Builder()
                    .setUri(Uri.parse(seg.uri))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(seg.trimStartMs.coerceAtLeast(0L))
                            .setEndPositionMs(seg.trimEndMs.coerceAtLeast(seg.trimStartMs + 250L))
                            .build()
                    )
                    .build()
            }
            exoPlayer.setMediaItems(items, if (forceSeekStart) 0 else exoPlayer.currentMediaItemIndex.coerceIn(0, items.lastIndex), 0L)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = wasPlaying
        }

        exoPlayer.playbackParameters = PlaybackParameters(project.speed.coerceIn(0.25f, 4.0f))
        val mainVol = if (project.muted) 0f else ((project.internalVolume + project.micVolume) * 0.5f).coerceIn(0f, 1f)
        exoPlayer.volume = mainVol

        if (project.musicUri != lastMusicUri) {
            lastMusicUri = project.musicUri
            if (project.musicUri.isNullOrBlank()) {
                musicPlayer.stop()
                musicPlayer.clearMediaItems()
            } else {
                musicPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(project.musicUri)))
                musicPlayer.prepare()
                if (exoPlayer.isPlaying) musicPlayer.play()
            }
        }
        musicPlayer.volume = if (project.musicUri.isNullOrBlank()) 0f else project.musicVolume.coerceIn(0f, 1f)
    }

    fun selectTool(tool: EditorTool) {
        updateReady { it.copy(selectedTool = tool) }
    }

    fun selectSegment(index: Int) {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val safeIdx = index.coerceIn(0, ready.project.segments.lastIndex.coerceAtLeast(0))
        var startOffset = 0L
        for (i in 0 until safeIdx) {
            startOffset += ready.project.segments[i].activeDurationMs
        }
        exoPlayer.seekTo(safeIdx, 0L)
        updateReady { it.copy(activeSegmentIndex = safeIdx, playheadMs = startOffset) }
    }

    fun selectOverlay(id: String?) {
        updateReady { it.copy(selectedOverlayId = id) }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
            musicPlayer.pause()
        } else {
            exoPlayer.play()
            if (lastMusicUri != null) musicPlayer.play()
        }
    }

    fun seekToGlobal(globalMs: Long) {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val clamped = globalMs.coerceIn(0L, ready.project.rawTotalDurationMs)
        var acc = 0L
        var targetIdx = ready.project.segments.lastIndex.coerceAtLeast(0)
        var localPos = 0L
        for ((idx, seg) in ready.project.segments.withIndex()) {
            val dur = seg.activeDurationMs
            if (clamped <= acc + dur || idx == ready.project.segments.lastIndex) {
                targetIdx = idx
                localPos = (clamped - acc).coerceIn(0L, dur)
                break
            }
            acc += dur
        }
        exoPlayer.seekTo(targetIdx, localPos)
        if (lastMusicUri != null) {
            musicPlayer.seekTo(clamped)
        }
        updateReady { it.copy(activeSegmentIndex = targetIdx, playheadMs = clamped) }
    }

    fun undo() {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val prev = history.undo(ready.project) ?: return
        applyProject(prev, pushHistory = false)
    }

    fun redo() {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val next = history.redo(ready.project) ?: return
        applyProject(next, pushHistory = false)
    }

    // --- 1. TRIM ---
    fun updateSegmentTrim(segmentIndex: Int, newStartMs: Long, newEndMs: Long) {
        mutateProject { project ->
            val seg = project.segments.getOrNull(segmentIndex) ?: return@mutateProject project
            val safeStart = newStartMs.coerceIn(0L, (seg.sourceDurationMs - 300L).coerceAtLeast(0L))
            val safeEnd = newEndMs.coerceIn(safeStart + 300L, seg.sourceDurationMs)
            val updated = project.segments.toMutableList().apply {
                this[segmentIndex] = seg.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
            }
            project.copy(segments = updated)
        }
    }

    // --- 2. SPLIT ---
    fun splitAtPlayhead() {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val globalPos = ready.playheadMs
        var acc = 0L
        var targetIdx = -1
        var localOffset = 0L
        for ((idx, seg) in ready.project.segments.withIndex()) {
            val dur = seg.activeDurationMs
            if (globalPos >= acc && globalPos <= acc + dur) {
                targetIdx = idx
                localOffset = globalPos - acc
                break
            }
            acc += dur
        }
        if (targetIdx < 0) return
        val targetSeg = ready.project.segments[targetIdx]
        val absoluteSplitMs = targetSeg.trimStartMs + localOffset
        if (absoluteSplitMs - targetSeg.trimStartMs < 350L || targetSeg.trimEndMs - absoluteSplitMs < 350L) {
            viewModelScope.launch {
                _events.send(EditorUiEvent.ShowMessage("Move the playhead at least 0.35s inside a clip to split."))
            }
            return
        }

        val firstHalf = targetSeg.copy(trimEndMs = absoluteSplitMs)
        val secondHalf = targetSeg.copy(
            id = java.util.UUID.randomUUID().toString(),
            label = "${targetSeg.label} (2)",
            trimStartMs = absoluteSplitMs
        )
        mutateProject { project ->
            val list = project.segments.toMutableList().apply {
                removeAt(targetIdx)
                add(targetIdx, secondHalf)
                add(targetIdx, firstHalf)
            }
            project.copy(segments = list)
        }
        updateReady { it.copy(activeSegmentIndex = targetIdx + 1) }
    }

    // --- 3. MERGE CLIPS ---
    fun appendClipUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            updateReady { it.copy(isBusy = true, busyLabel = "Adding clip(s) to timeline…") }
            val newSegments = withContext(ioDispatcher) {
                uris.mapNotNull { uri ->
                    runCatching {
                        val retriever = MediaMetadataRetriever()
                        var durationMs = 0L
                        try {
                            retriever.setDataSource(appContext, uri)
                            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        } finally {
                            runCatching { retriever.release() }
                        }
                        if (durationMs < 250L) return@runCatching null
                        val title = resolveDisplayName(uri) ?: "Clip"
                        EditorSegment(
                            uri = uri.toString(),
                            label = title.substringBeforeLast('.'),
                            sourceDurationMs = durationMs,
                            trimStartMs = 0L,
                            trimEndMs = durationMs
                        )
                    }.getOrNull()
                }
            }
            updateReady { it.copy(isBusy = false, busyLabel = "") }
            if (newSegments.isEmpty()) {
                _events.send(EditorUiEvent.ShowMessage("Could not read video duration for selected clip(s)."))
                return@launch
            }
            mutateProject { project ->
                project.copy(segments = project.segments + newSegments)
            }
            _events.send(EditorUiEvent.ShowMessage("Merged ${newSegments.size} clip(s) onto timeline."))
        }
    }

    fun removeSegment(index: Int) {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        if (ready.project.segments.size <= 1) {
            viewModelScope.launch {
                _events.send(EditorUiEvent.ShowMessage("Timeline must contain at least one clip."))
            }
            return
        }
        mutateProject { project ->
            val updated = project.segments.toMutableList().apply {
                if (index in indices) removeAt(index)
            }
            project.copy(segments = updated)
        }
        updateReady {
            it.copy(activeSegmentIndex = it.activeSegmentIndex.coerceIn(0, (it.project.segments.size - 1).coerceAtLeast(0)))
        }
    }

    fun moveSegment(fromIndex: Int, toIndex: Int) {
        mutateProject { project ->
            if (fromIndex !in project.segments.indices || toIndex !in project.segments.indices) {
                return@mutateProject project
            }
            val list = project.segments.toMutableList()
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            project.copy(segments = list)
        }
        updateReady { it.copy(activeSegmentIndex = toIndex) }
    }

    // --- 4. CROP / ASPECT RATIO ---
    fun setCropAspect(preset: CropAspectPreset) {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val rec = ready.recording
        val rotated = ready.project.rotationDegrees % 180 != 0
        val srcW = (if (rotated) rec.height else rec.width).coerceAtLeast(1).toFloat()
        val srcH = (if (rotated) rec.width else rec.height).coerceAtLeast(1).toFloat()
        val srcRatio = srcW / srcH

        val targetRatio = preset.ratio
        val crop = if (targetRatio == null) {
            CropConfig(preset = CropAspectPreset.FREE)
        } else if (targetRatio > srcRatio) {
            // Crop top/bottom to widen ratio
            val visibleHeightFrac = (srcRatio / targetRatio).coerceIn(0.2f, 1f)
            val padY = (1f - visibleHeightFrac) / 2f
            CropConfig(
                preset = preset,
                leftFraction = 0f,
                topFraction = padY,
                rightFraction = 1f,
                bottomFraction = 1f - padY
            )
        } else {
            // Crop left/right to narrow ratio
            val visibleWidthFrac = (targetRatio / srcRatio).coerceIn(0.2f, 1f)
            val padX = (1f - visibleWidthFrac) / 2f
            CropConfig(
                preset = preset,
                leftFraction = padX,
                topFraction = 0f,
                rightFraction = 1f - padX,
                bottomFraction = 1f
            )
        }
        mutateProject { it.copy(crop = crop) }
    }

    fun updateFreeCrop(left: Float, top: Float, right: Float, bottom: Float) {
        val safeL = left.coerceIn(0f, 0.75f)
        val safeT = top.coerceIn(0f, 0.75f)
        val safeR = right.coerceIn(safeL + 0.2f, 1f)
        val safeB = bottom.coerceIn(safeT + 0.2f, 1f)
        mutateProject {
            it.copy(
                crop = CropConfig(
                    preset = CropAspectPreset.FREE,
                    leftFraction = safeL,
                    topFraction = safeT,
                    rightFraction = safeR,
                    bottomFraction = safeB
                )
            )
        }
    }

    // --- 5. ROTATE / FLIP ---
    fun rotate90() {
        mutateProject { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    }

    fun toggleFlipHorizontal() {
        mutateProject { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun toggleFlipVertical() {
        mutateProject { it.copy(flipVertical = !it.flipVertical) }
    }

    // --- 6. SPEED (0.25x - 4.0x) ---
    fun setSpeed(speed: Float) {
        mutateProject { it.copy(speed = speed.coerceIn(0.25f, 4.0f)) }
    }

    // --- 7 & 8. VOLUME PER TRACK & MUTE ---
    fun setInternalVolume(vol: Float) {
        mutateProject { it.copy(internalVolume = vol.coerceIn(0f, 2f), muted = false) }
    }

    fun setMicVolume(vol: Float) {
        mutateProject { it.copy(micVolume = vol.coerceIn(0f, 2f), muted = false) }
    }

    fun setMusicVolume(vol: Float) {
        mutateProject { it.copy(musicVolume = vol.coerceIn(0f, 2f)) }
    }

    fun toggleMute() {
        mutateProject { it.copy(muted = !it.muted) }
    }

    // --- 9. TEXT OVERLAY ---
    fun addTextOverlay(text: String, colorHex: Long = 0xFFFFFFFF, pillBackground: Boolean = true) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val item = EditorTextOverlay(text = clean, colorHex = colorHex, hasPillBackground = pillBackground)
        mutateProject { it.copy(textOverlays = it.textOverlays + item) }
        updateReady { it.copy(selectedOverlayId = item.id) }
    }

    fun moveTextOverlay(id: String, deltaXFrac: Float, deltaYFrac: Float) {
        mutateProject(pushHistory = false) { project ->
            project.copy(
                textOverlays = project.textOverlays.map { item ->
                    if (item.id == id) {
                        item.copy(
                            xFraction = (item.xFraction + deltaXFrac).coerceIn(0.08f, 0.92f),
                            yFraction = (item.yFraction + deltaYFrac).coerceIn(0.08f, 0.92f)
                        )
                    } else item
                }
            )
        }
    }

    fun updateTextOverlayScale(id: String, scale: Float) {
        mutateProject { project ->
            project.copy(
                textOverlays = project.textOverlays.map {
                    if (it.id == id) it.copy(scale = scale.coerceIn(0.5f, 2.2f)) else it
                }
            )
        }
    }

    fun removeTextOverlay(id: String) {
        mutateProject { it.copy(textOverlays = it.textOverlays.filterNot { t -> t.id == id }) }
    }

    // --- 10. STICKERS / EMOJI ---
    fun addSticker(emoji: String) {
        val sticker = EditorStickerOverlay(emoji = emoji)
        mutateProject { it.copy(stickers = it.stickers + sticker) }
        updateReady { it.copy(selectedOverlayId = sticker.id) }
    }

    fun moveSticker(id: String, deltaXFrac: Float, deltaYFrac: Float) {
        mutateProject(pushHistory = false) { project ->
            project.copy(
                stickers = project.stickers.map { item ->
                    if (item.id == id) {
                        item.copy(
                            xFraction = (item.xFraction + deltaXFrac).coerceIn(0.08f, 0.92f),
                            yFraction = (item.yFraction + deltaYFrac).coerceIn(0.08f, 0.92f)
                        )
                    } else item
                }
            )
        }
    }

    fun updateStickerScale(id: String, scale: Float) {
        mutateProject { project ->
            project.copy(
                stickers = project.stickers.map {
                    if (it.id == id) it.copy(scale = scale.coerceIn(0.5f, 2.5f)) else it
                }
            )
        }
    }

    fun removeSticker(id: String) {
        mutateProject { it.copy(stickers = it.stickers.filterNot { s -> s.id == id }) }
    }

    // --- 11. FILTERS (brightness, contrast, saturation) ---
    fun updateFilter(brightness: Float? = null, contrast: Float? = null, saturation: Float? = null) {
        mutateProject { project ->
            val current = project.filter
            project.copy(
                filter = ColorFilterConfig(
                    brightness = (brightness ?: current.brightness).coerceIn(-0.5f, 0.5f),
                    contrast = (contrast ?: current.contrast).coerceIn(-0.5f, 0.5f),
                    saturation = (saturation ?: current.saturation).coerceIn(-1f, 1f)
                )
            )
        }
    }

    fun resetFilter() {
        mutateProject { it.copy(filter = ColorFilterConfig()) }
    }

    // --- 12. FADE IN / OUT ---
    fun setFadeInMs(ms: Int) {
        mutateProject { it.copy(fadeInMs = ms.coerceIn(0, 3000)) }
    }

    fun setFadeOutMs(ms: Int) {
        mutateProject { it.copy(fadeOutMs = ms.coerceIn(0, 3000)) }
    }

    // --- 13. ADD MUSIC ---
    fun setMusicTrack(uri: Uri) {
        val label = resolveDisplayName(uri) ?: "Background Music"
        mutateProject { it.copy(musicUri = uri.toString(), musicLabel = label) }
        viewModelScope.launch {
            _events.send(EditorUiEvent.ShowMessage("Music added: $label"))
        }
    }

    fun clearMusicTrack() {
        mutateProject { it.copy(musicUri = null, musicLabel = null) }
    }

    // --- 14. EXTRACT AUDIO ---
    fun extractAudio() {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        if (ready.isBusy) return
        exoPlayer.pause()
        musicPlayer.pause()

        viewModelScope.launch {
            updateReady { it.copy(isBusy = true, busyLabel = "Extracting M4A audio track…") }
            val result = exportEngine.extractAudio(
                project = ready.project,
                baseTitle = ready.recording.title
            ) { pct ->
                updateReady { it.copy(busyLabel = "Extracting audio ($pct%)…") }
            }
            updateReady { it.copy(isBusy = false, busyLabel = "") }
            result.onSuccess { out ->
                _events.send(EditorUiEvent.ShowMessage("Saved audio: Music/Captura/${out.displayName}"))
            }.onFailure { err ->
                _events.send(EditorUiEvent.ShowMessage("Extract audio failed: ${err.localizedMessage ?: "Unknown error"}"))
            }
        }
    }

    // --- 15. SCREENSHOT FRAME ---
    fun captureScreenshotFrame() {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        if (ready.isBusy) return
        exoPlayer.pause()
        musicPlayer.pause()

        val target = resolveSegmentAndLocalTime(ready.project, ready.playheadMs)
        viewModelScope.launch {
            updateReady { it.copy(isBusy = true, busyLabel = "Saving video frame PNG…") }
            val result = exportEngine.captureScreenshotFrame(
                segmentUri = Uri.parse(target.first.uri),
                positionMs = target.second,
                project = ready.project,
                gameName = ready.recording.gameName
            )
            updateReady { it.copy(isBusy = false, busyLabel = "") }
            result.onSuccess { out ->
                _events.send(EditorUiEvent.ShowMessage("Frame saved to Pictures/Captura/${out.displayName}"))
            }.onFailure { err ->
                _events.send(EditorUiEvent.ShowMessage("Frame capture failed: ${err.localizedMessage ?: "Unknown error"}"))
            }
        }
    }

    fun resetProject() {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val dur = ready.recording.durationMs.coerceAtLeast(500L)
        val fresh = EditorProject(
            recordingId = ready.recording.id,
            segments = listOf(
                EditorSegment(
                    uri = ready.recording.mediaUri,
                    label = ready.recording.title,
                    sourceDurationMs = dur,
                    trimStartMs = 0L,
                    trimEndMs = dur
                )
            )
        )
        history.pushState(ready.project)
        applyProject(fresh, pushHistory = false)
    }

    private fun resolveSegmentAndLocalTime(project: EditorProject, globalMs: Long): Pair<EditorSegment, Long> {
        var acc = 0L
        for ((idx, seg) in project.segments.withIndex()) {
            val dur = seg.activeDurationMs
            if (globalMs <= acc + dur || idx == project.segments.lastIndex) {
                val localOffset = (globalMs - acc).coerceIn(0L, dur)
                return seg to (seg.trimStartMs + localOffset)
            }
            acc += dur
        }
        val first = project.segments.first()
        return first to first.trimStartMs
    }

    private inline fun mutateProject(
        pushHistory: Boolean = true,
        transform: (EditorProject) -> EditorProject
    ) {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        val next = transform(ready.project)
        if (next == ready.project) return
        applyProject(next, pushHistory = pushHistory)
    }

    private fun applyProject(next: EditorProject, pushHistory: Boolean) {
        val ready = _uiState.value as? EditorUiState.Ready ?: return
        if (pushHistory) {
            history.pushState(ready.project)
        }
        _uiState.value = ready.copy(
            project = next,
            activeSegmentIndex = ready.activeSegmentIndex.coerceIn(0, next.segments.lastIndex.coerceAtLeast(0)),
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            autosaveLabel = "Saving draft…"
        )
        syncExoPlayerWithProject(next)
        scheduleAutosave(next)
    }

    private fun scheduleAutosave(project: EditorProject) {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(260L)
            val now = System.currentTimeMillis()
            withContext(ioDispatcher) {
                editorDraftDao.saveDraft(
                    EditorDraftEntity(
                        recordingId = project.recordingId,
                        projectJson = project.toJson(),
                        updatedAtEpochMs = now
                    )
                )
            }
            updateReady { it.copy(autosaveLabel = "Autosaved ${formatClock(now)}") }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private inline fun updateReady(transform: (EditorUiState.Ready) -> EditorUiState.Ready) {
        val current = _uiState.value
        if (current is EditorUiState.Ready) {
            _uiState.value = transform(current)
        }
    }

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
        autosaveJob?.cancel()
        exoPlayer.release()
        musicPlayer.release()
    }

    private fun formatClock(epochMs: Long): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
    }
}
