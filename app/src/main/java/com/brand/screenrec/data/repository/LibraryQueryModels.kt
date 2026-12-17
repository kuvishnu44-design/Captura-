package com.brand.screenrec.data.repository

import android.content.IntentSender

enum class LibrarySort(val label: String) {
    DATE_DESC("Date"),
    SIZE_DESC("Size"),
    DURATION_DESC("Duration"),
    NAME_ASC("Name")
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    SCREENSHOTS("Screenshots"),
    FAVORITES("Favorites"),
    TRIMMED("Trimmed"),
    BY_LABEL("By Label")
}

data class StorageSummary(
    val capturaUsedBytes: Long = 0L,
    val deviceFreeBytes: Long = 0L,
    val deviceTotalBytes: Long = 1L
)

sealed interface ScopedStorageActionResult {
    data object Success : ScopedStorageActionResult
    data class RequiresUserConsent(
        val intentSender: IntentSender,
        val pendingIds: List<Long> = emptyList()
    ) : ScopedStorageActionResult
    data class Error(val message: String) : ScopedStorageActionResult
}

data class ClipDetailedMetadata(
    val path: String,
    val codec: String,
    val bitrateBps: Int,
    val fps: Int,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val audioTrackDescriptions: List<String>
)
