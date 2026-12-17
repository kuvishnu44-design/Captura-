package com.brand.gamerec.ui.screens.library

import android.app.Activity
import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.brand.gamerec.R
import com.brand.gamerec.data.local.MediaType
import com.brand.gamerec.data.local.RecordingEntity
import com.brand.gamerec.data.repository.LibraryFilter
import com.brand.gamerec.data.repository.LibrarySort
import com.brand.gamerec.data.repository.StorageSummary
import com.brand.gamerec.recorder.trim.TrimExportMode
import com.brand.gamerec.ui.theme.JetBrainsMonoFamily
import com.brand.gamerec.ui.theme.LocalCapturaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenPlayer: (Long) -> Unit = {},
    onOpenTrimmer: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pagingItems = viewModel.pagedItems.collectAsLazyPagingItems()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showSortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var moveFolderTargets by remember { mutableStateOf<List<RecordingEntity>?>(null) }
    var screenshotPreview by remember { mutableStateOf<RecordingEntity?>(null) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onScopedConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.importPickedMedia(it) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is LibraryUiEvent.LaunchIntentSender -> {
                    consentLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
                }
                is LibraryUiEvent.LaunchActivityIntent -> {
                    val launchIntent = if (event.chooserTitle != null) {
                        Intent.createChooser(event.intent, event.chooserTitle)
                    } else {
                        event.intent
                    }
                    runCatching { context.startActivity(launchIntent) }
                        .onFailure {
                            snackbarHostState.showSnackbar("No compatible app found to handle this media.")
                        }
                }
                is LibraryUiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    val loadedItemsSnapshot = remember(pagingItems.itemCount) {
        (0 until pagingItems.itemCount).mapNotNull { pagingItems.peek(it) }
    }
    val selectedEntities = remember(uiState.selectedIds, loadedItemsSnapshot) {
        loadedItemsSnapshot.filter { it.id in uiState.selectedIds }
    }

    val primary = MaterialTheme.colorScheme.primary

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top Storage Usage Bar
            StorageUsageBanner(summary = uiState.storageSummary)

            Spacer(modifier = Modifier.height(12.dp))

            // Contextual Multi-Select Bar OR Standard Header Bar
            AnimatedVisibility(visible = uiState.isMultiSelectActive) {
                MultiSelectActionBar(
                    selectedCount = uiState.selectedIds.size,
                    onClear = viewModel::clearSelection,
                    onSelectAll = { viewModel.selectAllVisible(loadedItemsSnapshot) },
                    onFavorite = { viewModel.toggleFavorites(selectedEntities) },
                    onMoveFolder = { moveFolderTargets = selectedEntities },
                    onShare = { viewModel.shareItems(selectedEntities) },
                    onDelete = { viewModel.requestDelete(selectedEntities) }
                )
            }

            AnimatedVisibility(visible = !uiState.isMultiSelectActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )

                    // Zero-permission Photo Picker import
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier.testTag("library_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = "Import clip via Photo Picker"
                        )
                    }

                    // Sort Menu
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("library_sort_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sort clips"
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            LibrarySort.entries.forEach { sortOption ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Sort: ${sortOption.label}",
                                            color = if (uiState.sort == sortOption) primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showSortMenu = false
                                        viewModel.setSort(sortOption)
                                    }
                                )
                            }
                        }
                    }

                    // Grid / List Toggle
                    IconButton(
                        onClick = viewModel::toggleGridMode,
                        modifier = Modifier.testTag("library_view_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isGridMode) {
                                Icons.AutoMirrored.Filled.ViewList
                            } else {
                                Icons.Filled.GridView
                            },
                            contentDescription = if (uiState.isGridMode) "Switch to list view" else "Switch to grid view"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Search Field
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text("Search clips or games...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Filters + Per-Game Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 8.dp)
            ) {
                items(
                    LibraryFilter.entries.filter { it != LibraryFilter.BY_GAME },
                    key = { it.name }
                ) { filter ->
                    FilterChip(
                        selected = uiState.filter == filter,
                        onClick = { viewModel.setFilter(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.testTag("library_filter_${filter.name.lowercase()}")
                    )
                }
                items(uiState.distinctGames, key = { "game_$it" }) { game ->
                    val selected = uiState.filter == LibraryFilter.BY_GAME && uiState.selectedGame == game
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (selected) viewModel.setFilter(LibraryFilter.ALL)
                            else viewModel.setFilter(LibraryFilter.BY_GAME, game)
                        },
                        label = { Text(game, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.testTag("library_filter_game_${game.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Pull-to-refresh + Paging 3 Grid / List
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.refreshLibrary(userTriggered = true) },
                modifier = Modifier.weight(1f)
            ) {
                val isEmpty = pagingItems.itemCount == 0 &&
                    pagingItems.loadState.refresh is LoadState.NotLoading

                if (isEmpty) {
                    LibraryEmptyState(
                        hasSearchOrFilter = uiState.searchQuery.isNotBlank() || uiState.filter != LibraryFilter.ALL,
                        onClearFilters = {
                            viewModel.setSearchQuery("")
                            viewModel.setFilter(LibraryFilter.ALL)
                        },
                        onImportClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                    )
                } else if (uiState.isGridMode) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = if (maxWidth >= 600.dp) 3 else 2
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                count = pagingItems.itemCount,
                                key = { idx -> pagingItems.peek(idx)?.id ?: "grid_$idx" }
                            ) { idx ->
                                val item = pagingItems[idx]
                                if (item != null) {
                                    LibraryClipGridCard(
                                        item = item,
                                        selected = item.id in uiState.selectedIds,
                                        multiSelectMode = uiState.isMultiSelectActive,
                                        onClick = {
                                            if (uiState.isMultiSelectActive) {
                                                viewModel.toggleSelection(item.id)
                                            } else if (item.mediaType == MediaType.SCREENSHOT) {
                                                screenshotPreview = item
                                            } else {
                                                onOpenPlayer(item.id)
                                            }
                                        },
                                        onLongClick = { viewModel.toggleSelection(item.id) },
                                        onPlay = {
                                            if (item.mediaType == MediaType.SCREENSHOT) screenshotPreview = item
                                            else onOpenPlayer(item.id)
                                        },
                                        onTrim = { onOpenTrimmer(item.id) },
                                        onRename = { renameTarget = item },
                                        onDetails = { viewModel.openDetailsSheet(item) },
                                        onShare = { viewModel.shareItems(listOf(item)) },
                                        onOpenGallery = { viewModel.openInGallery(item) },
                                        onMoveFolder = { moveFolderTargets = listOf(item) },
                                        onToggleFavorite = { viewModel.toggleFavorites(listOf(item)) },
                                        onCompress720p = { viewModel.enqueueQuickExport(item, TrimExportMode.COMPRESSED_720P) },
                                        onExportGif = { viewModel.enqueueQuickExport(item, TrimExportMode.GIF) },
                                        onDelete = { viewModel.requestDelete(listOf(item)) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            count = pagingItems.itemCount,
                            key = { idx -> pagingItems.peek(idx)?.id ?: "list_$idx" }
                        ) { idx ->
                            val item = pagingItems[idx]
                            if (item != null) {
                                LibraryClipListRow(
                                    item = item,
                                    selected = item.id in uiState.selectedIds,
                                    onClick = {
                                        if (uiState.isMultiSelectActive) {
                                            viewModel.toggleSelection(item.id)
                                        } else if (item.mediaType == MediaType.SCREENSHOT) {
                                            screenshotPreview = item
                                        } else {
                                            onOpenPlayer(item.id)
                                        }
                                    },
                                    onLongClick = { viewModel.toggleSelection(item.id) },
                                    onPlay = {
                                        if (item.mediaType == MediaType.SCREENSHOT) screenshotPreview = item
                                        else onOpenPlayer(item.id)
                                    },
                                    onTrim = { onOpenTrimmer(item.id) },
                                    onRename = { renameTarget = item },
                                    onDetails = { viewModel.openDetailsSheet(item) },
                                    onShare = { viewModel.shareItems(listOf(item)) },
                                    onOpenGallery = { viewModel.openInGallery(item) },
                                    onMoveFolder = { moveFolderTargets = listOf(item) },
                                    onToggleFavorite = { viewModel.toggleFavorites(listOf(item)) },
                                    onCompress720p = { viewModel.enqueueQuickExport(item, TrimExportMode.COMPRESSED_720P) },
                                    onExportGif = { viewModel.enqueueQuickExport(item, TrimExportMode.GIF) },
                                    onDelete = { viewModel.requestDelete(listOf(item)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Rename Dialog
    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Clip") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Filename") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameClip(target, text)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Move to Folder Dialog
    moveFolderTargets?.let { targets ->
        var folderInput by remember { mutableStateOf("Highlights") }
        val presets = listOf("Captura", "Highlights", "Montage", "Archive")
        AlertDialog(
            onDismissRequest = { moveFolderTargets = null },
            title = { Text("Move ${targets.size} item(s) to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(presets) { preset ->
                            FilterChip(
                                selected = folderInput == preset,
                                onClick = { folderInput = preset },
                                label = { Text(preset) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = folderInput,
                        onValueChange = { folderInput = it },
                        singleLine = true,
                        label = { Text("Folder name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.moveToFolder(targets, folderInput)
                    moveFolderTargets = null
                }) { Text("Move") }
            },
            dismissButton = {
                TextButton(onClick = { moveFolderTargets = null }) { Text("Cancel") }
            }
        )
    }

    // Details Bottom Sheet
    uiState.detailsClip?.let { clip ->
        ModalBottomSheet(onDismissRequest = viewModel::dismissDetailsSheet) {
            val meta = uiState.detailsMetadata
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = clip.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider()
                DetailRow("Path", meta?.path ?: clip.filePath)
                DetailRow("Game / Folder", "${clip.gameName} • ${clip.folderName}")
                DetailRow("Resolution", "${meta?.width ?: clip.width} × ${meta?.height ?: clip.height} @ ${clip.fps} FPS")
                DetailRow("Codec", meta?.codec ?: clip.codec)
                DetailRow(
                    "Bitrate",
                    if ((meta?.bitrateBps ?: clip.bitrateBps) > 0) {
                        "${(meta?.bitrateBps ?: clip.bitrateBps) / 1_000_000f} Mbps"
                    } else "Variable / Auto"
                )
                DetailRow("Size", Formatter.formatShortFileSize(context, meta?.fileSizeBytes ?: clip.sizeBytes))
                if (clip.mediaType == MediaType.VIDEO) {
                    DetailRow("Duration", formatDuration(meta?.durationMs ?: clip.durationMs))
                    Text(
                        text = "Audio Tracks",
                        style = MaterialTheme.typography.labelLarge,
                        color = primary
                    )
                    val tracks = meta?.audioTrackDescriptions.orEmpty()
                    if (tracks.isEmpty()) {
                        Text("No audio tracks", style = MaterialTheme.typography.bodySmall)
                    } else {
                        tracks.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                DetailRow(
                    "Captured",
                    SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault())
                        .format(Date(clip.createdAtEpochMs))
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Quick Export Progress Dialog
    if (uiState.activeExportWorkId != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Exporting Clip") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(uiState.exportStatusText, style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { uiState.exportProgressPct / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "${uiState.exportProgressPct}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = primary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::cancelActiveExport) {
                    Text("Cancel")
                }
            }
        )
    }

    // Screenshot Preview Dialog
    screenshotPreview?.let { shot ->
        Dialog(onDismissRequest = { screenshotPreview = null }) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    AsyncImage(
                        model = shot.thumbnailPath ?: shot.mediaUri,
                        contentDescription = shot.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(MaterialTheme.shapes.large)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(shot.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            viewModel.shareItems(listOf(shot))
                        }) { Text("Share") }
                        TextButton(onClick = { screenshotPreview = null }) { Text("Close") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageUsageBanner(summary: StorageSummary) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val usedFormatted = Formatter.formatShortFileSize(context, summary.capturaUsedBytes)
    val freeFormatted = Formatter.formatShortFileSize(context, summary.deviceFreeBytes)
    val usedRatio = if (summary.deviceTotalBytes > 0L) {
        ((summary.deviceTotalBytes - summary.deviceFreeBytes).toFloat() / summary.deviceTotalBytes.toFloat())
            .coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .testTag("library_storage_bar")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Storage,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Captura: $usedFormatted",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "$freeFormatted free",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { usedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onFavorite: () -> Unit,
    onMoveFolder: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_multiselect_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = "Exit selection")
            }
            Text(
                text = "$selectedCount",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onSelectAll, modifier = Modifier.testTag("multi_select_all")) {
                Icon(Icons.Filled.SelectAll, contentDescription = "Select all")
            }
            IconButton(onClick = onFavorite, modifier = Modifier.testTag("multi_favorite")) {
                Icon(Icons.Filled.Favorite, contentDescription = "Toggle favorites")
            }
            IconButton(onClick = onMoveFolder, modifier = Modifier.testTag("multi_move")) {
                Icon(Icons.Filled.DriveFileMove, contentDescription = "Move to folder")
            }
            IconButton(onClick = onShare, modifier = Modifier.testTag("multi_share")) {
                Icon(Icons.Filled.Share, contentDescription = "Share selected")
            }
            IconButton(onClick = onDelete, modifier = Modifier.testTag("multi_delete")) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete selected")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryClipGridCard(
    item: RecordingEntity,
    selected: Boolean,
    multiSelectMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    onTrim: () -> Unit,
    onRename: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onOpenGallery: () -> Unit,
    onMoveFolder: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCompress720p: () -> Unit,
    onExportGif: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) primary else MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.large
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("library_card_${item.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(Color(0xFF0A0F1C))
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.thumbnailPath ?: item.mediaUri)
                        .apply {
                            if (item.mediaType == MediaType.VIDEO && item.thumbnailPath == null) {
                                videoFrameMillis(500L)
                            }
                        }
                        .crossfade(true)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Resolution / FPS Badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xCC060911),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (item.mediaType == MediaType.SCREENSHOT) {
                            item.codec
                        } else {
                            "${item.height}p • ${item.fps}fps"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Favorite indicator or Selection check
                if (multiSelectMode || selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (selected) primary else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                    )
                } else if (item.isFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Favorite",
                        tint = LocalCapturaColors.current.recordLive,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }

                // Duration Badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xCC060911),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (item.mediaType == MediaType.SCREENSHOT) {
                            "SHOT"
                        } else {
                            formatDuration(item.durationMs)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${Formatter.formatShortFileSize(context, item.sizeBytes)} • ${item.gameName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Clip actions"
                        )
                    }
                    ClipOverflowMenu(
                        expanded = menuExpanded,
                        item = item,
                        onDismiss = { menuExpanded = false },
                        onPlay = onPlay,
                        onTrim = onTrim,
                        onRename = onRename,
                        onDetails = onDetails,
                        onShare = onShare,
                        onOpenGallery = onOpenGallery,
                        onMoveFolder = onMoveFolder,
                        onToggleFavorite = onToggleFavorite,
                        onCompress720p = onCompress720p,
                        onExportGif = onExportGif,
                        onDelete = onDelete
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryClipListRow(
    item: RecordingEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    onTrim: () -> Unit,
    onRename: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onOpenGallery: () -> Unit,
    onMoveFolder: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCompress720p: () -> Unit,
    onExportGif: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) primary else MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.large
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("library_row_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .aspectRatio(16f / 10f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(Color(0xFF0A0F1C))
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.thumbnailPath ?: item.mediaUri)
                        .apply {
                            if (item.mediaType == MediaType.VIDEO && item.thumbnailPath == null) {
                                videoFrameMillis(500L)
                            }
                        }
                        .crossfade(true)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xCC060911),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = if (item.mediaType == MediaType.SCREENSHOT) "IMG" else formatDuration(item.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (item.mediaType == MediaType.SCREENSHOT) {
                        "${item.width}×${item.height} • ${item.codec}"
                    } else {
                        "${item.height}p ${item.fps}fps • ${item.codec}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = primary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${Formatter.formatShortFileSize(context, item.sizeBytes)} • ${item.folderName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Clip actions")
                }
                ClipOverflowMenu(
                    expanded = menuExpanded,
                    item = item,
                    onDismiss = { menuExpanded = false },
                    onPlay = onPlay,
                    onTrim = onTrim,
                    onRename = onRename,
                    onDetails = onDetails,
                    onShare = onShare,
                    onOpenGallery = onOpenGallery,
                    onMoveFolder = onMoveFolder,
                    onToggleFavorite = onToggleFavorite,
                    onCompress720p = onCompress720p,
                    onExportGif = onExportGif,
                    onDelete = onDelete
                )
            }
        }
    }
}

@Composable
private fun ClipOverflowMenu(
    expanded: Boolean,
    item: RecordingEntity,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onTrim: () -> Unit,
    onRename: () -> Unit,
    onDetails: () -> Unit,
    onShare: () -> Unit,
    onOpenGallery: () -> Unit,
    onMoveFolder: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCompress720p: () -> Unit,
    onExportGif: () -> Unit,
    onDelete: () -> Unit
) {
    val isVideo = item.mediaType == MediaType.VIDEO
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(if (isVideo) "Play" else "Preview") },
            leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
            onClick = { onDismiss(); onPlay() }
        )
        if (isVideo) {
            DropdownMenuItem(
                text = { Text("Trim & Export") },
                leadingIcon = { Icon(Icons.Filled.ContentCut, contentDescription = null) },
                onClick = { onDismiss(); onTrim() }
            )
            DropdownMenuItem(
                text = { Text("Export 720p Copy") },
                leadingIcon = { Icon(Icons.Filled.Compress, contentDescription = null) },
                onClick = { onDismiss(); onCompress720p() }
            )
            DropdownMenuItem(
                text = { Text("Export GIF") },
                leadingIcon = { Icon(Icons.Filled.GifBox, contentDescription = null) },
                onClick = { onDismiss(); onExportGif() }
            )
        }
        DropdownMenuItem(
            text = { Text(if (item.isFavorite) "Remove Favorite" else "Add to Favorites") },
            leadingIcon = {
                Icon(
                    if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null
                )
            },
            onClick = { onDismiss(); onToggleFavorite() }
        )
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
            onClick = { onDismiss(); onRename() }
        )
        DropdownMenuItem(
            text = { Text("Move to Folder") },
            leadingIcon = { Icon(Icons.Filled.DriveFileMove, contentDescription = null) },
            onClick = { onDismiss(); onMoveFolder() }
        )
        DropdownMenuItem(
            text = { Text("Details") },
            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
            onClick = { onDismiss(); onDetails() }
        )
        DropdownMenuItem(
            text = { Text("Share") },
            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
            onClick = { onDismiss(); onShare() }
        )
        DropdownMenuItem(
            text = { Text("Open in Gallery") },
            leadingIcon = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
            onClick = { onDismiss(); onOpenGallery() }
        )
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDelete() }
        )
    }
}

@Composable
private fun LibraryEmptyState(
    hasSearchOrFilter: Boolean,
    onClearFilters: () -> Unit,
    onImportClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraLarge)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.14f))
                    .border(1.dp, primary.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.VideoLibrary,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (hasSearchOrFilter) "No Matching Clips" else stringResource(R.string.library_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (hasSearchOrFilter) {
                    "Try clearing your search query or selecting All filters."
                } else {
                    stringResource(R.string.library_empty_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            if (hasSearchOrFilter) {
                Button(onClick = onClearFilters) { Text("Clear Filters") }
            } else {
                OutlinedButton(onClick = onImportClick) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Clip from Device")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val min = (totalSec % 3600L) / 60L
    val sec = totalSec % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, min, sec)
    } else {
        String.format(Locale.US, "%02d:%02d", min, sec)
    }
}
