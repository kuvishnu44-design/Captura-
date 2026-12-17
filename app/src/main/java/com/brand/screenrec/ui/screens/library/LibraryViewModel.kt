package com.brand.screenrec.ui.screens.library

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.brand.screenrec.data.local.RecordingEntity
import com.brand.screenrec.data.repository.ClipDetailedMetadata
import com.brand.screenrec.data.repository.LibraryFilter
import com.brand.screenrec.data.repository.LibrarySort
import com.brand.screenrec.data.repository.MediaLibraryRepository
import com.brand.screenrec.data.repository.ScopedStorageActionResult
import com.brand.screenrec.data.repository.StorageSummary
import com.brand.screenrec.recorder.trim.MediaExportWorker
import com.brand.screenrec.recorder.trim.TrimExportMode
import com.brand.screenrec.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

sealed interface LibrarySyncState {
    data object Idle : LibrarySyncState
    data object Syncing : LibrarySyncState
    data class Error(val message: String) : LibrarySyncState
}

sealed interface LibraryUiEvent {
    data class LaunchIntentSender(val intentSender: IntentSender) : LibraryUiEvent
    data class LaunchActivityIntent(val intent: Intent, val chooserTitle: String? = null) : LibraryUiEvent
    data class ShowMessage(val message: String) : LibraryUiEvent
}

data class LibraryUiState(
    val sort: LibrarySort = LibrarySort.DATE_DESC,
    val filter: LibraryFilter = LibraryFilter.ALL,
    val selectedLabel: String? = null,
    val searchQuery: String = "",
    val isGridMode: Boolean = true,
    val selectedIds: Set<Long> = emptySet(),
    val isRefreshing: Boolean = false,
    val syncState: LibrarySyncState = LibrarySyncState.Idle,
    val storageSummary: StorageSummary = StorageSummary(),
    val distinctLabels: List<String> = emptyList(),
    val detailsClip: RecordingEntity? = null,
    val detailsMetadata: ClipDetailedMetadata? = null,
    val activeExportWorkId: UUID? = null,
    val exportProgressPct: Int = 0,
    val exportStatusText: String = ""
) {
    val isMultiSelectActive: Boolean get() = selectedIds.isNotEmpty()
}

private data class QueryParams(
    val sort: LibrarySort,
    val filter: LibraryFilter,
    val selectedLabel: String?,
    val searchQuery: String
)

private data class ConsentPendingOp(
    val isDelete: Boolean,
    val ids: List<Long>
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: MediaLibraryRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val sortFlow = MutableStateFlow(LibrarySort.DATE_DESC)
    private val filterFlow = MutableStateFlow(LibraryFilter.ALL)
    private val selectedLabelFlow = MutableStateFlow<String?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    private val isRefreshingFlow = MutableStateFlow(false)
    private val syncStateFlow = MutableStateFlow<LibrarySyncState>(LibrarySyncState.Idle)
    private val detailsClipFlow = MutableStateFlow<RecordingEntity?>(null)
    private val detailsMetadataFlow = MutableStateFlow<ClipDetailedMetadata?>(null)
    private val activeExportWorkIdFlow = MutableStateFlow<UUID?>(null)
    private val exportProgressFlow = MutableStateFlow(0)
    private val exportStatusFlow = MutableStateFlow("")

    private val _events = MutableSharedFlow<LibraryUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<LibraryUiEvent> = _events.asSharedFlow()

    private var pendingConsentOp: ConsentPendingOp? = null
    private val workManager = WorkManager.getInstance(appContext)

    val pagedItems: Flow<PagingData<RecordingEntity>> = combine(
        sortFlow,
        filterFlow,
        selectedLabelFlow,
        searchQueryFlow.debounce(200L)
    ) { sort, filter, label, search ->
        QueryParams(sort, filter, label, search)
    }.flatMapLatest { params ->
        repository.pagedRecordings(
            sort = params.sort,
            filter = params.filter,
            selectedLabel = params.selectedLabel,
            searchQuery = params.searchQuery
        )
    }.cachedIn(viewModelScope)

    private val queryGroupFlow = combine(
        sortFlow,
        filterFlow,
        selectedLabelFlow,
        searchQueryFlow,
        settingsRepository.libraryGridMode
    ) { sort, filter, label, query, isGrid ->
        listOf(sort, filter, label, query, isGrid)
    }

    private val metaGroupFlow = combine(
        selectedIdsFlow,
        isRefreshingFlow,
        syncStateFlow,
        repository.observeStorageSummary(),
        repository.observeDistinctLabels()
    ) { ids, refreshing, sync, storage, labels ->
        listOf(ids, refreshing, sync, storage, labels)
    }

    private val detailExportGroupFlow = combine(
        detailsClipFlow,
        detailsMetadataFlow,
        activeExportWorkIdFlow,
        exportProgressFlow,
        exportStatusFlow
    ) { detailClip, detailMeta, workId, pct, status ->
        listOf(detailClip, detailMeta, workId, pct, status)
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<LibraryUiState> = combine(
        queryGroupFlow,
        metaGroupFlow,
        detailExportGroupFlow
    ) { q, m, d ->
        LibraryUiState(
            sort = q[0] as LibrarySort,
            filter = q[1] as LibraryFilter,
            selectedLabel = q[2] as String?,
            searchQuery = q[3] as String,
            isGridMode = q[4] as Boolean,
            selectedIds = m[0] as Set<Long>,
            isRefreshing = m[1] as Boolean,
            syncState = m[2] as LibrarySyncState,
            storageSummary = m[3] as StorageSummary,
            distinctLabels = m[4] as List<String>,
            detailsClip = d[0] as RecordingEntity?,
            detailsMetadata = d[1] as ClipDetailedMetadata?,
            activeExportWorkId = d[2] as UUID?,
            exportProgressPct = d[3] as Int,
            exportStatusText = d[4] as String
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    init {
        refreshLibrary(userTriggered = false)
    }

    fun refreshLibrary(userTriggered: Boolean = true) {
        viewModelScope.launch {
            if (userTriggered) isRefreshingFlow.value = true
            syncStateFlow.value = LibrarySyncState.Syncing
            repository.syncWithMediaStore()
                .onSuccess {
                    syncStateFlow.value = LibrarySyncState.Idle
                }
                .onFailure { err ->
                    syncStateFlow.value = LibrarySyncState.Error(err.localizedMessage ?: "Sync failed")
                }
            isRefreshingFlow.value = false
        }
    }

    fun toggleGridMode() {
        val next = !uiState.value.isGridMode
        viewModelScope.launch {
            settingsRepository.setLibraryGridMode(next)
        }
    }

    fun setSort(sort: LibrarySort) {
        sortFlow.value = sort
    }

    fun setFilter(filter: LibraryFilter, captureLabel: String? = null) {
        filterFlow.value = filter
        selectedLabelFlow.value = if (filter == LibraryFilter.BY_LABEL) captureLabel else null
    }

    fun setSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleSelection(id: Long) {
        val current = selectedIdsFlow.value
        selectedIdsFlow.value = if (id in current) current - id else current + id
    }

    fun clearSelection() {
        selectedIdsFlow.value = emptySet()
    }

    fun selectAllVisible(items: List<RecordingEntity>) {
        selectedIdsFlow.value = items.map { it.id }.toSet()
    }

    fun renameClip(recording: RecordingEntity, newTitle: String) {
        viewModelScope.launch {
            when (val res = repository.renameRecording(recording, newTitle)) {
                is ScopedStorageActionResult.Success -> {
                    _events.tryEmit(LibraryUiEvent.ShowMessage("Renamed to $newTitle"))
                }
                is ScopedStorageActionResult.RequiresUserConsent -> {
                    pendingConsentOp = ConsentPendingOp(isDelete = false, ids = res.pendingIds)
                    _events.tryEmit(LibraryUiEvent.LaunchIntentSender(res.intentSender))
                }
                is ScopedStorageActionResult.Error -> {
                    _events.tryEmit(LibraryUiEvent.ShowMessage(res.message))
                }
            }
        }
    }

    fun moveToFolder(items: List<RecordingEntity>, subfolder: String) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            when (val res = repository.moveToFolder(items, subfolder)) {
                is ScopedStorageActionResult.Success -> {
                    clearSelection()
                    _events.tryEmit(LibraryUiEvent.ShowMessage("Moved to $subfolder"))
                }
                is ScopedStorageActionResult.RequiresUserConsent -> {
                    pendingConsentOp = ConsentPendingOp(isDelete = false, ids = res.pendingIds)
                    _events.tryEmit(LibraryUiEvent.LaunchIntentSender(res.intentSender))
                }
                is ScopedStorageActionResult.Error -> {
                    _events.tryEmit(LibraryUiEvent.ShowMessage(res.message))
                }
            }
        }
    }

    fun toggleFavorites(items: List<RecordingEntity>) {
        if (items.isEmpty()) return
        val targetFav = items.any { !it.isFavorite }
        viewModelScope.launch {
            repository.toggleFavorites(items.map { it.id }, targetFav)
            clearSelection()
            _events.tryEmit(
                LibraryUiEvent.ShowMessage(
                    if (targetFav) "Added to favorites" else "Removed from favorites"
                )
            )
        }
    }

    fun requestDelete(items: List<RecordingEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            when (val res = repository.requestDelete(items)) {
                is ScopedStorageActionResult.Success -> {
                    clearSelection()
                    _events.tryEmit(LibraryUiEvent.ShowMessage("Deleted ${items.size} item(s)"))
                }
                is ScopedStorageActionResult.RequiresUserConsent -> {
                    pendingConsentOp = ConsentPendingOp(isDelete = true, ids = res.pendingIds)
                    _events.tryEmit(LibraryUiEvent.LaunchIntentSender(res.intentSender))
                }
                is ScopedStorageActionResult.Error -> {
                    _events.tryEmit(LibraryUiEvent.ShowMessage(res.message))
                }
            }
        }
    }

    fun onScopedConsentResult(granted: Boolean) {
        val op = pendingConsentOp ?: return
        pendingConsentOp = null
        if (!granted) return

        viewModelScope.launch {
            if (op.isDelete) {
                repository.confirmDeleteInRoom(op.ids)
                clearSelection()
                _events.tryEmit(LibraryUiEvent.ShowMessage("Deleted ${op.ids.size} item(s)"))
            } else {
                refreshLibrary(userTriggered = false)
            }
        }
    }

    fun shareItems(items: List<RecordingEntity>) {
        if (items.isEmpty()) return
        val intent = repository.buildShareIntent(items)
        _events.tryEmit(LibraryUiEvent.LaunchActivityIntent(intent, "Share Captura Media"))
    }

    fun openInGallery(item: RecordingEntity) {
        val intent = repository.buildOpenInGalleryIntent(item)
        _events.tryEmit(LibraryUiEvent.LaunchActivityIntent(intent))
    }

    fun openDetailsSheet(item: RecordingEntity) {
        detailsClipFlow.value = item
        detailsMetadataFlow.value = null
        viewModelScope.launch {
            detailsMetadataFlow.value = repository.inspectDetailedMetadata(item)
        }
    }

    fun dismissDetailsSheet() {
        detailsClipFlow.value = null
        detailsMetadataFlow.value = null
    }

    fun importPickedMedia(uri: Uri) {
        viewModelScope.launch {
            repository.importPickedMedia(uri)
                .onSuccess { imported ->
                    _events.tryEmit(LibraryUiEvent.ShowMessage("Imported ${imported.title}"))
                }
                .onFailure { err ->
                    _events.tryEmit(LibraryUiEvent.ShowMessage(err.localizedMessage ?: "Import failed"))
                }
        }
    }

    fun enqueueQuickExport(item: RecordingEntity, mode: TrimExportMode) {
        val request = OneTimeWorkRequestBuilder<MediaExportWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(
                workDataOf(
                    MediaExportWorker.KEY_RECORDING_ID to item.id,
                    MediaExportWorker.KEY_START_MS to 0L,
                    MediaExportWorker.KEY_END_MS to item.durationMs.coerceAtLeast(1_000L),
                    MediaExportWorker.KEY_EXPORT_MODE to mode.name,
                    MediaExportWorker.KEY_REPLACE_ORIGINAL to false
                )
            )
            .build()

        activeExportWorkIdFlow.value = request.id
        exportProgressFlow.value = 0
        exportStatusFlow.value = "Starting ${mode.label}..."
        workManager.enqueue(request)

        viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(request.id).collect { info ->
                if (info == null) return@collect
                exportProgressFlow.value = info.progress.getInt(MediaExportWorker.KEY_PROGRESS, exportProgressFlow.value)
                info.progress.getString(MediaExportWorker.KEY_STATUS)?.let { exportStatusFlow.value = it }

                if (info.state.isFinished) {
                    activeExportWorkIdFlow.value = null
                    when (info.state) {
                        WorkInfo.State.SUCCEEDED -> {
                            _events.tryEmit(LibraryUiEvent.ShowMessage("${mode.label} saved to Library"))
                        }
                        WorkInfo.State.FAILED -> {
                            val err = info.outputData.getString(MediaExportWorker.KEY_ERROR) ?: "Export failed"
                            _events.tryEmit(LibraryUiEvent.ShowMessage(err))
                        }
                        WorkInfo.State.CANCELLED -> {
                            _events.tryEmit(LibraryUiEvent.ShowMessage("Export cancelled"))
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun cancelActiveExport() {
        val workId = activeExportWorkIdFlow.value ?: return
        workManager.cancelWorkById(workId)
        activeExportWorkIdFlow.value = null
    }
}
