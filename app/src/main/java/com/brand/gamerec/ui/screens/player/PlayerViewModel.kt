package com.brand.gamerec.ui.screens.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.data.repository.MediaLibraryRepository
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
import javax.inject.Inject

sealed interface PlayerUiState {
    data object Loading : PlayerUiState
    data class Ready(
        val recording: RecordingEntity,
        val isPlaying: Boolean = false,
        val currentPositionMs: Long = 0L,
        val durationMs: Long = 0L,
        val playbackSpeed: Float = 1.0f,
        val isLooping: Boolean = false,
        val videoSize: VideoSize = VideoSize.UNKNOWN,
        val audioTrackCount: Int = 1,
        val internalVolume: Float = 1.0f,
        val micVolume: Float = 1.0f,
        val internalMuted: Boolean = false,
        val micMuted: Boolean = false,
        val scrubPreviewBitmap: Bitmap? = null,
        val scrubPreviewMs: Long? = null
    ) : PlayerUiState

    data class Error(val message: String) : PlayerUiState
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val repository: MediaLibraryRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val recordingId: Long = savedStateHandle.get<Long>("recordingId") ?: -1L

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Loading)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private var secondaryAudioPlayer: ExoPlayer? = null
    private var dualTrackSplitApplied = false

    private var positionJob: Job? = null
    private var scrubJob: Job? = null
    private var retriever: MediaMetadataRetriever? = null

    init {
        loadClip()
    }

    private fun loadClip() {
        viewModelScope.launch {
            val recording = repository.getRecording(recordingId)
            if (recording == null) {
                _uiState.value = PlayerUiState.Error("Recording could not be found.")
                return@launch
            }

            val uri = Uri.parse(recording.mediaUri)
            _uiState.value = PlayerUiState.Ready(
                recording = recording,
                durationMs = recording.durationMs.coerceAtLeast(1L),
                audioTrackCount = recording.audioTrackCount
            )

            initScrubRetriever(uri)
            attachPrimaryListeners()

            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true

            if (recording.audioTrackCount >= 2) {
                setupSecondaryMicPlayer(uri)
            }

            startPositionTicker()
        }
    }

    private fun attachPrimaryListeners() {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateReady { it.copy(isPlaying = isPlaying) }
                syncSecondaryPlayState()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = exoPlayer.duration.takeIf { it > 0L }
                if (dur != null) {
                    updateReady { it.copy(durationMs = dur) }
                }
                if (playbackState == Player.STATE_ENDED) {
                    syncSecondarySeek(0L)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                updateReady { it.copy(videoSize = videoSize) }
            }

            @OptIn(UnstableApi::class)
            override fun onTracksChanged(tracks: Tracks) {
                val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                updateReady { it.copy(audioTrackCount = audioGroups.size) }

                if (audioGroups.size >= 2 && !dualTrackSplitApplied) {
                    dualTrackSplitApplied = true
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(
                            TrackSelectionOverride(audioGroups[0].mediaTrackGroup, 0)
                        )
                        .build()

                    if (secondaryAudioPlayer == null) {
                        val uri = (uiState.value as? PlayerUiState.Ready)?.recording?.mediaUri?.let(Uri::parse)
                        if (uri != null) setupSecondaryMicPlayer(uri)
                    }
                    secondaryAudioPlayer?.let { sec ->
                        sec.trackSelectionParameters = sec.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                            .setOverrideForType(
                                TrackSelectionOverride(audioGroups[1].mediaTrackGroup, 0)
                            )
                            .build()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _uiState.value = PlayerUiState.Error(
                    error.localizedMessage ?: "Unable to play this media file."
                )
            }
        })
    }

    @OptIn(UnstableApi::class)
    private fun setupSecondaryMicPlayer(uri: Uri) {
        if (secondaryAudioPlayer != null) return
        val micPlayer = ExoPlayer.Builder(appContext).build()
        micPlayer.trackSelectionParameters = micPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
        micPlayer.setMediaItem(MediaItem.fromUri(uri))
        micPlayer.prepare()
        micPlayer.seekTo(exoPlayer.currentPosition.coerceAtLeast(0L))
        micPlayer.playWhenReady = exoPlayer.playWhenReady
        micPlayer.playbackParameters = exoPlayer.playbackParameters
        micPlayer.repeatMode = exoPlayer.repeatMode
        micPlayer.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                if (audioGroups.size >= 2) {
                    micPlayer.trackSelectionParameters = micPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                        .setOverrideForType(
                            TrackSelectionOverride(audioGroups[1].mediaTrackGroup, 0)
                        )
                        .build()
                }
            }
        })
        secondaryAudioPlayer = micPlayer
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (isActive) {
                val ready = _uiState.value as? PlayerUiState.Ready
                if (ready != null) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: ready.durationMs
                    if (pos != ready.currentPositionMs || dur != ready.durationMs) {
                        _uiState.value = ready.copy(currentPositionMs = pos, durationMs = dur)
                    }
                    // Keep secondary mic track drift under 80ms
                    secondaryAudioPlayer?.let { sec ->
                        val drift = kotlin.math.abs(sec.currentPosition - pos)
                        if (drift > 80L && exoPlayer.playbackState == Player.STATE_READY) {
                            sec.seekTo(pos)
                        }
                    }
                }
                delay(120L)
            }
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
            secondaryAudioPlayer?.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0L)
                secondaryAudioPlayer?.seekTo(0L)
            }
            exoPlayer.play()
            secondaryAudioPlayer?.play()
        }
    }

    fun pauseIfPlaying() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
            secondaryAudioPlayer?.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        val ready = _uiState.value as? PlayerUiState.Ready ?: return
        val clamped = positionMs.coerceIn(0L, ready.durationMs.coerceAtLeast(0L))
        exoPlayer.seekTo(clamped)
        syncSecondarySeek(clamped)
        updateReady { it.copy(currentPositionMs = clamped) }
    }

    fun seekRelative(deltaMs: Long) {
        val current = exoPlayer.currentPosition.coerceAtLeast(0L)
        seekTo(current + deltaMs)
    }

    fun stepFrame(forward: Boolean) {
        val ready = _uiState.value as? PlayerUiState.Ready ?: return
        pauseIfPlaying()
        val fps = ready.recording.fps.coerceIn(24, 120)
        val stepMs = (1000L / fps).coerceAtLeast(16L)
        val delta = if (forward) stepMs else -stepMs
        seekTo(exoPlayer.currentPosition + delta)
    }

    fun setPlaybackSpeed(speed: Float) {
        val params = PlaybackParameters(speed)
        exoPlayer.playbackParameters = params
        secondaryAudioPlayer?.playbackParameters = params
        updateReady { it.copy(playbackSpeed = speed) }
    }

    fun toggleLoop() {
        val ready = _uiState.value as? PlayerUiState.Ready ?: return
        val nextLoop = !ready.isLooping
        val mode = if (nextLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exoPlayer.repeatMode = mode
        secondaryAudioPlayer?.repeatMode = mode
        updateReady { it.copy(isLooping = nextLoop) }
    }

    fun setInternalVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        updateReady { ready ->
            exoPlayer.volume = if (ready.internalMuted) 0f else v
            ready.copy(internalVolume = v)
        }
    }

    fun toggleInternalMute() {
        updateReady { ready ->
            val nextMute = !ready.internalMuted
            exoPlayer.volume = if (nextMute) 0f else ready.internalVolume
            ready.copy(internalMuted = nextMute)
        }
    }

    fun setMicVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        updateReady { ready ->
            secondaryAudioPlayer?.volume = if (ready.micMuted) 0f else v
            ready.copy(micVolume = v)
        }
    }

    fun toggleMicMute() {
        updateReady { ready ->
            val nextMute = !ready.micMuted
            secondaryAudioPlayer?.volume = if (nextMute) 0f else ready.micVolume
            ready.copy(micMuted = nextMute)
        }
    }

    fun requestScrubPreview(positionMs: Long) {
        updateReady { it.copy(scrubPreviewMs = positionMs) }
        scrubJob?.cancel()
        scrubJob = viewModelScope.launch {
            delay(45L)
            val bmp = extractPreviewBitmap(positionMs)
            updateReady { it.copy(scrubPreviewBitmap = bmp, scrubPreviewMs = positionMs) }
        }
    }

    fun clearScrubPreview() {
        scrubJob?.cancel()
        updateReady { it.copy(scrubPreviewBitmap = null, scrubPreviewMs = null) }
    }

    private fun initScrubRetriever(uri: Uri) {
        viewModelScope.launch(ioDispatcher) {
            val r = MediaMetadataRetriever()
            runCatching { r.setDataSource(appContext, uri) }
                .onSuccess { retriever = r }
                .onFailure { runCatching { r.release() } }
        }
    }

    private suspend fun extractPreviewBitmap(positionMs: Long): Bitmap? = withContext(ioDispatcher) {
        val r = retriever ?: return@withContext null
        runCatching {
            val timeUs = (positionMs * 1000L).coerceAtLeast(0L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                r.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 224, 126)
            } else {
                r.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        }.getOrNull()
    }

    private fun syncSecondaryPlayState() {
        secondaryAudioPlayer?.let { sec ->
            sec.playWhenReady = exoPlayer.playWhenReady
            if (exoPlayer.isPlaying && !sec.isPlaying) sec.play()
            else if (!exoPlayer.isPlaying && sec.isPlaying) sec.pause()
        }
    }

    private fun syncSecondarySeek(posMs: Long) {
        secondaryAudioPlayer?.seekTo(posMs)
    }

    private inline fun updateReady(transform: (PlayerUiState.Ready) -> PlayerUiState.Ready) {
        val current = _uiState.value
        if (current is PlayerUiState.Ready) {
            _uiState.value = transform(current)
        }
    }

    override fun onCleared() {
        positionJob?.cancel()
        scrubJob?.cancel()
        runCatching { exoPlayer.release() }
        runCatching { secondaryAudioPlayer?.release() }
        runCatching { retriever?.release() }
        super.onCleared()
    }
}
