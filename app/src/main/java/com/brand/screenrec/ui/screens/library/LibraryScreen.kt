package com.brand.screenrec.ui.screens.library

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.brand.screenrec.R
import com.brand.screenrec.data.local.MediaType
import com.brand.screenrec.data.local.RecordingEntity
import com.brand.screenrec.data.repository.LibraryFilter
import com.brand.screenrec.data.repository.LibrarySort
import com.brand.screenrec.data.repository.StorageSummary
import com.brand.screenrec.recorder.trim.TrimExportMode
import com.brand.screenrec.ui.theme.BrandButton
import com.brand.screenrec.ui.theme.BrandButtonShape
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandCardShape
import com.brand.screenrec.ui.theme.BrandChip
import com.brand.screenrec.ui.theme.BrandDivider
import com.brand.screenrec.ui.theme.BrandEmptyState
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.BrandProgressBar
import com.brand.screenrec.ui.theme.BrandTextField
import com.brand.screenrec.ui.theme.BrandTopBar
import com.brand.screenrec.ui.theme.LocalCapturaColors
import com.brand.screenrec.ui.theme.asTabularNumeric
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
    val extended = LocalCapturaColors.current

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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = extended.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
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
                BrandTopBar(
                    title = stringResource(R.string.library_title),
                    subtitle = stringResource(R.string.tagline),
                    showLogoMark = true,
                    actions = {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier.testTag("library_import_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                contentDescription = "Import clip via Photo Picker",
                                tint = extended.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.testTag("library_sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = "Sort clips",
                                    tint = extended.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = extended.card
                            ) {
                                LibrarySort.entries.forEach { sortOption ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Sort: ${sortOption.label}",
                                                color = if (uiState.sort == sortOption) extended.gradientStart else extended.textPrimary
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

                        IconButton(
                            onClick = viewModel::toggleGridMode,
                            modifier = Modifier.testTag("library_view_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isGridMode) {
                                    Icons.AutoMirrored.Outlined.ViewList
                                } else {
                                    Icons.Outlined.GridView
                                },
                                contentDescription = if (uiState.isGridMode) "Switch to list view" else "Switch to grid view",
                                tint = extended.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                StorageUsageBanner(summary = uiState.storageSummary)

                Spacer(modifier = Modifier.height(16.dp))

                BrandTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = "Search clips or labels...",
                    leadingIcon = Icons.Outlined.Search,
                    trailingClear = true,
                    modifier = Modifier.testTag("library_search_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 8.dp)
                ) {
                    items(
                        LibraryFilter.entries.filter { it != LibraryFilter.BY_LABEL },
                        key = { it.name }
                    ) { filter ->
                        BrandChip(
                            selected = uiState.filter == filter,
                            onClick = { viewModel.setFilter(filter) },
                            label = filter.label,
                            modifier = Modifier.testTag("library_filter_${filter.name.lowercase()}")
                        )
                    }
                    items(uiState.distinctLabels, key = { "label_$it" }) { label ->
                        val selected = uiState.filter == LibraryFilter.BY_LABEL && uiState.selectedLabel == label
                        BrandChip(
                            selected = selected,
                            onClick = {
                                if (selected) viewModel.setFilter(LibraryFilter.ALL)
                                else viewModel.setFilter(LibraryFilter.BY_LABEL, label)
                            },
                            label = label,
                            modifier = Modifier.testTag("library_filter_label_${label.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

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
                            verticalArrangement = Arrangement.spacedBy(12.dp),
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
    }

    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = extended.card,
            title = { Text("Rename Clip", color = extended.textPrimary) },
            text = {
                BrandTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = "Filename"
                )
            },
            confirmButton = {
                BrandButton(
                    text = "Save",
                    onClick = {
                        viewModel.renameClip(target, text)
                        renameTarget = null
                    }
                )
            },
            dismissButton = {
                BrandOutlinedButton(
                    text = "Cancel",
                    onClick = { renameTarget = null }
                )
            }
        )
    }

    moveFolderTargets?.let { targets ->
        var folderInput by remember { mutableStateOf("Highlights") }
        val presets = listOf("Captura", "Highlights", "Clips", "Archive")
        AlertDialog(
            onDismissRequest = { moveFolderTargets = null },
            containerColor = extended.card,
            title = { Text("Move ${targets.size} item(s) to Folder", color = extended.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(presets) { preset ->
                            BrandChip(
                                selected = folderInput == preset,
                                onClick = { folderInput = preset },
                                label = preset
                            )
                        }
                    }
                    BrandTextField(
                        value = folderInput,
                        onValueChange = { folderInput = it },
                        label = "Folder name"
                    )
                }
            },
            confirmButton = {
                BrandButton(
                    text = "Move",
                    onClick = {
                        viewModel.moveToFolder(targets, folderInput)
                        moveFolderTargets = null
                    }
                )
            },
            dismissButton = {
                BrandOutlinedButton(
                    text = "Cancel",
                    onClick = { moveFolderTargets = null }
                )
            }
        )
    }

    uiState.detailsClip?.let { clip ->
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissDetailsSheet,
            containerColor = extended.surface
        ) {
            val meta = uiState.detailsMetadata
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = clip.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = extended.textPrimary
                )
                BrandDivider()
                DetailRow("Path", meta?.path ?: clip.filePath)
                DetailRow("Label / Folder", "${clip.captureLabel} • ${clip.folderName}")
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
                        color = extended.gradientStart
                    )
                    val tracks = meta?.audioTrackDescriptions.orEmpty()
                    if (tracks.isEmpty()) {
                        Text("No audio tracks", style = MaterialTheme.typography.bodySmall, color = extended.textSecondary)
                    } else {
                        tracks.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall, color = extended.textSecondary)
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

    if (uiState.activeExportWorkId != null) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = extended.card,
            title = { Text("Exporting Clip", color = extended.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(uiState.exportStatusText, style = MaterialTheme.typography.bodyMedium, color = extended.textSecondary)
                    BrandProgressBar(progress = uiState.exportProgressPct / 100f)
                    Text(
                        text = "${uiState.exportProgressPct}%",
                        style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = extended.gradientStart
                    )
                }
            },
            confirmButton = {
                BrandOutlinedButton(
                    text = "Cancel",
                    onClick = viewModel::cancelActiveExport
                )
            }
        )
    }

    screenshotPreview?.let { shot ->
        Dialog(onDismissRequest = { screenshotPreview = null }) {
            BrandCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp)
            ) {
                AsyncImage(
                    model = shot.thumbnailPath ?: shot.mediaUri,
                    contentDescription = shot.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(BrandButtonShape)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(shot.title, style = MaterialTheme.typography.titleMedium, color = extended.textPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    BrandOutlinedButton(
                        text = "Close",
                        onClick = { screenshotPreview = null }
                    )
                    BrandButton(
                        text = "Share",
                        onClick = { viewModel.shareItems(listOf(shot)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageUsageBanner(summary: StorageSummary) {
    val context = LocalContext.current
    val extended = LocalCapturaColors.current
    val usedFormatted = Formatter.formatShortFileSize(context, summary.capturaUsedBytes)
    val freeFormatted = Formatter.formatShortFileSize(context, summary.deviceFreeBytes)
    val usedRatio = if (summary.deviceTotalBytes > 0L) {
        ((summary.deviceTotalBytes - summary.deviceFreeBytes).toFloat() / summary.deviceTotalBytes.toFloat())
            .coerceIn(0f, 1f)
    } else 0f

    BrandCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_storage_bar"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = extended.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Captura: $usedFormatted",
                    style = MaterialTheme.typography.labelLarge.asTabularNumeric().copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.textPrimary
                )
            }
            Text(
                text = "$freeFormatted free",
                style = MaterialTheme.typography.labelMedium.asTabularNumeric(),
                color = extended.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        BrandProgressBar(progress = usedRatio)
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
    val extended = LocalCapturaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(extended.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("library_multiselect_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClear) {
            Icon(Icons.Outlined.Close, contentDescription = "Exit selection", tint = extended.textPrimary, modifier = Modifier.size(24.dp))
        }
        Text(
            text = "$selectedCount",
            style = MaterialTheme.typography.titleMedium.asTabularNumeric().copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = extended.textPrimary,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onSelectAll, modifier = Modifier.testTag("multi_select_all")) {
            Icon(Icons.Outlined.SelectAll, contentDescription = "Select all", tint = extended.textSecondary, modifier = Modifier.size(24.dp))
        }
        IconButton(onClick = onFavorite, modifier = Modifier.testTag("multi_favorite")) {
            Icon(Icons.Outlined.Favorite, contentDescription = "Toggle favorites", tint = extended.textSecondary, modifier = Modifier.size(24.dp))
        }
        IconButton(onClick = onMoveFolder, modifier = Modifier.testTag("multi_move")) {
            Icon(Icons.Outlined.DriveFileMove, contentDescription = "Move to folder", tint = extended.textSecondary, modifier = Modifier.size(24.dp))
        }
        IconButton(onClick = onShare, modifier = Modifier.testTag("multi_share")) {
            Icon(Icons.Outlined.Share, contentDescription = "Share selected", tint = extended.textSecondary, modifier = Modifier.size(24.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("multi_delete")) {
            Icon(Icons.Outlined.Delete, contentDescription = "Delete selected", tint = extended.recordRed, modifier = Modifier.size(24.dp))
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
    val extended = LocalCapturaColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BrandCardShape)
            .background(extended.card, BrandCardShape)
            .border(
                width = 1.dp,
                color = if (selected) extended.gradientStart else extended.cardBorder,
                shape = BrandCardShape
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("library_card_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(extended.surface)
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

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(extended.background.copy(alpha = 0.85f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (item.mediaType == MediaType.SCREENSHOT) {
                        item.codec
                    } else {
                        "${item.height}p • ${item.fps}fps"
                    },
                    style = MaterialTheme.typography.labelSmall.asTabularNumeric().copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.gradientStart
                )
            }

            if (multiSelectMode || selected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (selected) extended.gradientStart else extended.textPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                )
            } else if (item.isFavorite) {
                Icon(
                    imageVector = Icons.Outlined.Favorite,
                    contentDescription = "Favorite",
                    tint = extended.recordRed,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(extended.background.copy(alpha = 0.85f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (item.mediaType == MediaType.SCREENSHOT) "SHOT" else formatDuration(item.durationMs),
                    style = MaterialTheme.typography.labelSmall.asTabularNumeric().copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.textPrimary
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = extended.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatter.formatShortFileSize(context, item.sizeBytes)} • ${item.captureLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "Clip actions",
                        tint = extended.textSecondary,
                        modifier = Modifier.size(24.dp)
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
    val extended = LocalCapturaColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BrandCardShape)
            .background(extended.card, BrandCardShape)
            .border(
                width = 1.dp,
                color = if (selected) extended.gradientStart else extended.cardBorder,
                shape = BrandCardShape
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp)
            .testTag("library_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .aspectRatio(16f / 10f)
                .clip(BrandButtonShape)
                .background(extended.surface)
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
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(extended.background.copy(alpha = 0.85f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (item.mediaType == MediaType.SCREENSHOT) "IMG" else formatDuration(item.durationMs),
                    style = MaterialTheme.typography.labelSmall.asTabularNumeric().copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = extended.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (item.mediaType == MediaType.SCREENSHOT) {
                    "${item.width}×${item.height} • ${item.codec}"
                } else {
                    "${item.height}p ${item.fps}fps • ${item.codec}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = extended.gradientStart,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${Formatter.formatShortFileSize(context, item.sizeBytes)} • ${item.folderName}",
                style = MaterialTheme.typography.bodySmall,
                color = extended.textSecondary,
                maxLines = 1
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Clip actions",
                    tint = extended.textSecondary,
                    modifier = Modifier.size(24.dp)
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
    val extended = LocalCapturaColors.current
    val isVideo = item.mediaType == MediaType.VIDEO
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = extended.card
    ) {
        DropdownMenuItem(
            text = { Text(if (isVideo) "Play" else "Preview") },
            leadingIcon = { Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp)) },
            onClick = { onDismiss(); onPlay() }
        )
        if (isVideo) {
            DropdownMenuItem(
                text = { Text("Open in Video Editor") },
                leadingIcon = { Icon(Icons.Outlined.ContentCut, contentDescription = null, modifier = Modifier.size(24.dp)) },
                onClick = { onDismiss(); onTrim() }
            )
            DropdownMenuItem(
                text = { Text("Export 720p Copy") },
                leadingIcon = { Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(24.dp)) },
                onClick = { onDismiss(); onCompress720p() }
            )
            DropdownMenuItem(
                text = { Text("Export GIF") },
                leadingIcon = { Icon(Icons.Outlined.GifBox, contentDescription = null, modifier = Modifier.size(24.dp)) },
                onClick = { onDismiss(); onExportGif() }
            )
        }
        DropdownMenuItem(
            text = { Text(if (item.isFavorite) "Remove Favorite" else "Add to Favorites") },
            leadingIcon = {
                Icon(
                    if (item.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            },
            onClick = { onDismiss(); onToggleFavorite() }
        )
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(24.dp)) },
            onClick = { onDismiss(); onRename() }
        )
        DropdownMenuItem(
            text = { Text("Move to Folder") },
            leadingIcon = { Icon(Icons.Outlined.DriveFileMove, contentDescription = null, modifier = Modifier.size(24.dp)) },
            onClick = { onDismiss(); onMoveFolder() }
        )
        DropdownMenuItem(
            text = { Text("Details") },
            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(24.dp)) },
            onClick = { onDismiss(); onDetails() }
        )
        DropdownMenuItem(
            text = { Text("Share") },
            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(24.dp)) },
            onClick = { onDismiss(); onShare() }
        )
        DropdownMenuItem(
            text = { Text("Open in Gallery") },
            leadingIcon = { Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(24.dp)) },
            onClick = { onDismiss(); onOpenGallery() }
        )
        DropdownMenuItem(
            text = { Text("Delete", color = extended.recordRed) },
            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = extended.recordRed, modifier = Modifier.size(24.dp)) },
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
    BrandEmptyState(
        icon = Icons.Outlined.VideoLibrary,
        title = if (hasSearchOrFilter) "No Matching Clips" else stringResource(R.string.library_empty_title),
        subtitle = if (hasSearchOrFilter) {
            "Try clearing your search query or selecting All filters."
        } else {
            stringResource(R.string.library_empty_body)
        },
        actionText = if (hasSearchOrFilter) "Clear Filters" else "Import Clip from Device",
        onAction = if (hasSearchOrFilter) onClearFilters else onImportClick,
        modifier = Modifier.padding(top = 16.dp)
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    val extended = LocalCapturaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = extended.textSecondary
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = extended.textPrimary,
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
