package com.brand.gamerec.data.repository

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.sqlite.db.SimpleSQLiteQuery
import com.brand.gamerec.core.di.IoDispatcher
import com.brand.gamerec.data.local.MediaType
import com.brand.gamerec.data.local.RecordingDao
import com.brand.gamerec.data.local.RecordingEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unified repository bridging Room [RecordingDao] and Android Scoped Storage [MediaStore].
 *
 * Scoped storage compliance:
 * Captura queries and modifies its own MediaStore collections (`Movies/Captura` and `Pictures/Captura`)
 * without requesting broad `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE` permissions. Any external
 * file modification or bulk deletion on Android 11+ routes cleanly through `MediaStore.createDeleteRequest`
 * / `createWriteRequest` or `RecoverableSecurityException` user consent.
 */
@Singleton
class MediaLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recordingDao: RecordingDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    fun pagedRecordings(
        sort: LibrarySort,
        filter: LibraryFilter,
        selectedGame: String?,
        searchQuery: String
    ): Flow<PagingData<RecordingEntity>> {
        val whereClauses = mutableListOf<String>()
        val args = mutableListOf<Any>()

        when (filter) {
            LibraryFilter.ALL -> Unit
            LibraryFilter.VIDEOS -> {
                whereClauses += "mediaType = ?"
                args += MediaType.VIDEO
            }
            LibraryFilter.SCREENSHOTS -> {
                whereClauses += "mediaType = ?"
                args += MediaType.SCREENSHOT
            }
            LibraryFilter.FAVORITES -> {
                whereClauses += "isFavorite = 1"
            }
            LibraryFilter.TRIMMED -> {
                whereClauses += "isTrimmed = 1"
            }
            LibraryFilter.BY_GAME -> {
                if (!selectedGame.isNullOrBlank()) {
                    whereClauses += "gameName = ?"
                    args += selectedGame
                }
            }
        }

        val trimmedSearch = searchQuery.trim()
        if (trimmedSearch.isNotBlank()) {
            whereClauses += "(title LIKE ? OR gameName LIKE ?)"
            args += "%$trimmedSearch%"
            args += "%$trimmedSearch%"
        }

        val whereSql = if (whereClauses.isEmpty()) {
            ""
        } else {
            "WHERE " + whereClauses.joinToString(" AND ")
        }

        val orderSql = when (sort) {
            LibrarySort.DATE_DESC -> "ORDER BY createdAtEpochMs DESC"
            LibrarySort.SIZE_DESC -> "ORDER BY sizeBytes DESC"
            LibrarySort.DURATION_DESC -> "ORDER BY durationMs DESC"
            LibrarySort.NAME_ASC -> "ORDER BY title COLLATE NOCASE ASC"
        }

        val sql = "SELECT * FROM recordings $whereSql $orderSql"
        val query = SimpleSQLiteQuery(sql, args.toTypedArray())

        return Pager(
            config = PagingConfig(pageSize = 20, enablePlaceholders = false),
            pagingSourceFactory = { recordingDao.pagedRecordings(query) }
        ).flow
    }

    fun observeRecording(id: Long): Flow<RecordingEntity?> = recordingDao.observeById(id)

    suspend fun getRecording(id: Long): RecordingEntity? = withContext(ioDispatcher) {
        recordingDao.getById(id)
    }

    fun observeDistinctGames(): Flow<List<String>> = recordingDao.observeDistinctGames()

    fun observeStorageSummary(): Flow<StorageSummary> =
        recordingDao.observeTotalBytesUsed().map { usedBytes ->
            val stats = runCatching { StatFs(Environment.getDataDirectory().absolutePath) }.getOrNull()
            val total = stats?.totalBytes?.coerceAtLeast(1L) ?: 1L
            val free = stats?.availableBytes?.coerceAtLeast(0L) ?: 0L
            StorageSummary(
                capturaUsedBytes = usedBytes.coerceAtLeast(0L),
                deviceFreeBytes = free,
                deviceTotalBytes = total
            )
        }

    suspend fun toggleFavorites(ids: List<Long>, favorite: Boolean) = withContext(ioDispatcher) {
        if (ids.isNotEmpty()) {
            recordingDao.updateFavorite(ids, favorite)
        }
    }

    /**
     * Reconciles Room database entries with MediaStore:
     * 1. Removes Room rows whose MediaStore URI was deleted outside Captura.
     * 2. Updates Room title/path if renamed or moved externally.
     * 3. Indexes any new Captura-owned MediaStore videos/screenshots missing from Room.
     */
    suspend fun syncWithMediaStore(): Result<Int> = withContext(ioDispatcher) {
        runCatching {
            val resolver = context.contentResolver
            val existingRows = recordingDao.getAllSnapshot()
            val byUri = existingRows.associateBy { it.mediaUri }.toMutableMap()
            var changeCount = 0

            // 1. Validate existing Room rows against MediaStore / local files
            for (row in existingRows) {
                val uri = Uri.parse(row.mediaUri)
                if (uri.scheme == "file") {
                    val file = File(uri.path ?: "")
                    if (!file.exists()) {
                        recordingDao.deleteById(row.id)
                        changeCount++
                    }
                    continue
                }

                val existsResult = runCatching {
                    resolver.query(
                        uri,
                        arrayOf(
                            MediaStore.MediaColumns._ID,
                            MediaStore.MediaColumns.DISPLAY_NAME,
                            MediaStore.MediaColumns.RELATIVE_PATH,
                            MediaStore.MediaColumns.SIZE
                        ),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (!cursor.moveToFirst()) {
                            false
                        } else {
                            val displayName = cursor.getString(1) ?: row.title
                            val relPath = cursor.getString(2) ?: ""
                            val size = cursor.getLong(3)
                            val cleanTitle = displayName.substringBeforeLast('.')
                            val folder = relPath.trimEnd('/').substringAfterLast('/').ifBlank { row.folderName }
                            val fullPath = if (relPath.isNotBlank()) "${relPath.trimEnd('/')}/$displayName" else row.filePath
                            if (cleanTitle != row.title || fullPath != row.filePath || (size > 0 && size != row.sizeBytes)) {
                                recordingDao.upsert(
                                    row.copy(
                                        title = cleanTitle,
                                        filePath = fullPath,
                                        folderName = folder,
                                        sizeBytes = if (size > 0) size else row.sizeBytes
                                    )
                                )
                                changeCount++
                            }
                            true
                        }
                    } ?: false
                }.getOrElse { err ->
                    if (err is SecurityException) {
                        // External URI permission revoked
                        false
                    } else {
                        true
                    }
                }

                if (!existsResult) {
                    row.thumbnailPath?.let { thumb ->
                        if (!thumb.startsWith("content://")) {
                            runCatching { File(thumb).delete() }
                        }
                    }
                    recordingDao.deleteById(row.id)
                    byUri.remove(row.mediaUri)
                    changeCount++
                }
            }

            // 2. Discover Captura's own videos in Movies/Captura (no READ_MEDIA_VIDEO needed for own files)
            changeCount += discoverMediaStoreEntries(
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                mediaType = MediaType.VIDEO,
                knownUris = byUri.keys
            )
            // 3. Discover Captura's own screenshots in Pictures/Captura
            changeCount += discoverMediaStoreEntries(
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                mediaType = MediaType.SCREENSHOT,
                knownUris = byUri.keys
            )

            changeCount
        }
    }

    private suspend fun discoverMediaStoreEntries(
        collection: Uri,
        mediaType: String,
        knownUris: Set<String>
    ): Int {
        val resolver = context.contentResolver
        var added = 0
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DATE_ADDED
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%Captura%")

        runCatching {
            resolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    if (contentUri in knownUris) continue

                    val displayName = cursor.getString(nameCol) ?: continue
                    val relPath = cursor.getString(pathCol) ?: ""
                    val sizeBytes = cursor.getLong(sizeCol)
                    val w = cursor.getInt(widthCol)
                    val h = cursor.getInt(heightCol)
                    val dateAddedMs = cursor.getLong(dateCol) * 1000L
                    val title = displayName.substringBeforeLast('.')
                    val folder = relPath.trimEnd('/').substringAfterLast('/').ifBlank { "Captura" }

                    val durationMs = if (mediaType == MediaType.VIDEO) {
                        extractDurationMs(Uri.parse(contentUri))
                    } else {
                        0L
                    }

                    recordingDao.upsert(
                        RecordingEntity(
                            title = title,
                            mediaUri = contentUri,
                            filePath = "${relPath.trimEnd('/')}/$displayName",
                            thumbnailPath = if (mediaType == MediaType.SCREENSHOT) contentUri else null,
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            width = w,
                            height = h,
                            fps = if (mediaType == MediaType.VIDEO) 60 else 0,
                            bitrateBps = 0,
                            codec = if (mediaType == MediaType.VIDEO) "H.264" else "PNG",
                            gameName = "Captura",
                            createdAtEpochMs = if (dateAddedMs > 0L) dateAddedMs else System.currentTimeMillis(),
                            mediaType = mediaType,
                            folderName = folder,
                            audioTrackCount = if (mediaType == MediaType.VIDEO) 1 else 0
                        )
                    )
                    added++
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "MediaStore sync skipped for $mediaType (${err.message})")
        }
        return added
    }

    suspend fun importPickedMedia(uri: Uri): Result<RecordingEntity> = withContext(ioDispatcher) {
        runCatching {
            val resolver = context.contentResolver
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            var displayName = "Imported_Clip"
            var sizeBytes = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    displayName = c.getString(0) ?: displayName
                    sizeBytes = c.getLong(1)
                }
            }

            val mime = resolver.getType(uri) ?: "video/mp4"
            val isImage = mime.startsWith("image/")
            val retriever = MediaMetadataRetriever()
            var durationMs = 0L
            var width = 0
            var height = 0
            if (!isImage) {
                runCatching {
                    retriever.setDataSource(context, uri)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                }
                runCatching { retriever.release() }
            }

            val entity = RecordingEntity(
                title = displayName.substringBeforeLast('.'),
                mediaUri = uri.toString(),
                filePath = "Imported/$displayName",
                thumbnailPath = if (isImage) uri.toString() else null,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                width = width,
                height = height,
                fps = if (isImage) 0 else 60,
                bitrateBps = 0,
                codec = if (isImage) "IMAGE" else "MP4",
                gameName = "Imported",
                mediaType = if (isImage) MediaType.SCREENSHOT else MediaType.VIDEO,
                folderName = "Imported",
                audioTrackCount = if (isImage) 0 else 1
            )
            val id = recordingDao.upsert(entity)
            entity.copy(id = id)
        }
    }

    suspend fun renameRecording(
        recording: RecordingEntity,
        newTitleRaw: String
    ): ScopedStorageActionResult = withContext(ioDispatcher) {
        val cleanTitle = newTitleRaw
            .trim()
            .replace(Regex("[^A-Za-z0-9._\\- ]"), "_")
            .trim()
        if (cleanTitle.isBlank()) {
            return@withContext ScopedStorageActionResult.Error("Filename cannot be empty.")
        }

        val uri = Uri.parse(recording.mediaUri)
        val ext = recording.filePath.substringAfterLast('.', missingDelimiterValue = if (recording.mediaType == MediaType.SCREENSHOT) "png" else "mp4")
        val newDisplayName = "$cleanTitle.$ext"

        return@withContext try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                put(MediaStore.MediaColumns.TITLE, cleanTitle)
            }
            val updated = context.contentResolver.update(uri, values, null, null)
            if (updated <= 0) {
                ScopedStorageActionResult.Error("MediaStore did not permit renaming this item.")
            } else {
                val parent = recording.filePath.substringBeforeLast('/', missingDelimiterValue = "Movies/Captura")
                recordingDao.updateTitleAndPath(
                    id = recording.id,
                    newTitle = cleanTitle,
                    newFilePath = "$parent/$newDisplayName",
                    newUri = recording.mediaUri
                )
                ScopedStorageActionResult.Success
            }
        } catch (sec: SecurityException) {
            handleSecurityException(sec, listOf(uri), listOf(recording.id))
        } catch (t: Throwable) {
            ScopedStorageActionResult.Error(t.localizedMessage ?: "Rename failed.")
        }
    }

    suspend fun moveToFolder(
        recordings: List<RecordingEntity>,
        targetSubfolder: String
    ): ScopedStorageActionResult = withContext(ioDispatcher) {
        val cleanFolder = targetSubfolder
            .trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "Captura" }

        val consentUris = mutableListOf<Uri>()
        val consentIds = mutableListOf<Long>()

        for (item in recordings) {
            val uri = Uri.parse(item.mediaUri)
            val baseDir = if (item.mediaType == MediaType.SCREENSHOT) {
                Environment.DIRECTORY_PICTURES
            } else {
                Environment.DIRECTORY_MOVIES
            }
            val relativePath = if (cleanFolder == "Captura") {
                "$baseDir/Captura"
            } else {
                "$baseDir/Captura/$cleanFolder"
            }
            val fileName = item.filePath.substringAfterLast('/', missingDelimiterValue = "${item.title}.mp4")

            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                }
                context.contentResolver.update(uri, values, null, null)
                recordingDao.updateFolderAndPath(
                    id = item.id,
                    folderName = cleanFolder,
                    newFilePath = "$relativePath/$fileName",
                    newUri = item.mediaUri
                )
            } catch (sec: SecurityException) {
                consentUris += uri
                consentIds += item.id
            } catch (t: Throwable) {
                return@withContext ScopedStorageActionResult.Error(t.localizedMessage ?: "Move failed.")
            }
        }

        if (consentUris.isNotEmpty()) {
            return@withContext createWriteConsentOrError(consentUris, consentIds)
        }
        ScopedStorageActionResult.Success
    }

    /**
     * Deletes recordings using Android 11+ [MediaStore.createDeleteRequest] system confirmation dialog
     * whenever possible, or direct ContentResolver delete on API 29.
     */
    suspend fun requestDelete(recordings: List<RecordingEntity>): ScopedStorageActionResult =
        withContext(ioDispatcher) {
            if (recordings.isEmpty()) return@withContext ScopedStorageActionResult.Success

            val contentUris = recordings.mapNotNull { rec ->
                val uri = Uri.parse(rec.mediaUri)
                if (uri.scheme == "content") uri else null
            }
            val ids = recordings.map { it.id }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && contentUris.isNotEmpty()) {
                return@withContext runCatching {
                    val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, contentUris)
                    ScopedStorageActionResult.RequiresUserConsent(
                        intentSender = pendingIntent.intentSender,
                        pendingIds = ids
                    )
                }.getOrElse { err ->
                    ScopedStorageActionResult.Error(err.localizedMessage ?: "Unable to request media deletion.")
                }
            }

            // API 29 fallback
            for (rec in recordings) {
                val uri = Uri.parse(rec.mediaUri)
                try {
                    if (uri.scheme == "content") {
                        context.contentResolver.delete(uri, null, null)
                    } else if (uri.scheme == "file") {
                        uri.path?.let { File(it).delete() }
                    }
                    rec.thumbnailPath?.let { path ->
                        if (!path.startsWith("content://")) File(path).delete()
                    }
                    recordingDao.deleteById(rec.id)
                } catch (sec: SecurityException) {
                    return@withContext handleSecurityException(sec, listOf(uri), listOf(rec.id))
                }
            }
            ScopedStorageActionResult.Success
        }

    suspend fun confirmDeleteInRoom(ids: List<Long>) = withContext(ioDispatcher) {
        for (id in ids) {
            val item = recordingDao.getById(id)
            item?.thumbnailPath?.let { thumb ->
                if (!thumb.startsWith("content://")) {
                    runCatching { File(thumb).delete() }
                }
            }
        }
        recordingDao.deleteByIds(ids)
    }

    suspend fun deleteOlderThanDays(days: Int): ScopedStorageActionResult = withContext(ioDispatcher) {
        val cutoffEpochMs = System.currentTimeMillis() - (days.coerceAtLeast(1) * 24L * 60L * 60L * 1000L)
        val expired = recordingDao.getAllSnapshot().filter { it.createdAtEpochMs < cutoffEpochMs }
        if (expired.isEmpty()) {
            return@withContext ScopedStorageActionResult.Success
        }
        requestDelete(expired)
    }

    fun buildShareIntent(recordings: List<RecordingEntity>): Intent {
        val uris = ArrayList<Uri>()
        var hasVideo = false
        var hasImage = false

        for (rec in recordings) {
            val rawUri = Uri.parse(rec.mediaUri)
            val shareUri = if (rawUri.scheme == "file") {
                val file = File(rawUri.path ?: "")
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } else {
                rawUri
            }
            uris += shareUri
            if (rec.mediaType == MediaType.SCREENSHOT) hasImage = true else hasVideo = true
        }

        val mimeType = when {
            hasVideo && hasImage -> "*/*"
            hasImage -> "image/*"
            else -> "video/*"
        }

        return if (uris.size <= 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris.firstOrNull())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun buildOpenInGalleryIntent(recording: RecordingEntity): Intent {
        val uri = Uri.parse(recording.mediaUri)
        val mime = if (recording.mediaType == MediaType.SCREENSHOT) "image/*" else "video/*"
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun inspectDetailedMetadata(recording: RecordingEntity): ClipDetailedMetadata =
        withContext(ioDispatcher) {
            val audioTracks = mutableListOf<String>()
            var resolvedWidth = recording.width
            var resolvedHeight = recording.height
            var resolvedCodec = recording.codec

            if (recording.mediaType == MediaType.VIDEO) {
                val extractor = MediaExtractor()
                runCatching {
                    extractor.setDataSource(context, Uri.parse(recording.mediaUri), null)
                    var audioIdx = 0
                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("video/")) {
                            if (resolvedWidth <= 0 && format.containsKey(MediaFormat.KEY_WIDTH)) {
                                resolvedWidth = format.getInteger(MediaFormat.KEY_WIDTH)
                            }
                            if (resolvedHeight <= 0 && format.containsKey(MediaFormat.KEY_HEIGHT)) {
                                resolvedHeight = format.getInteger(MediaFormat.KEY_HEIGHT)
                            }
                            if (mime.contains("hevc")) resolvedCodec = "H.265 (HEVC)"
                            else if (mime.contains("avc")) resolvedCodec = "H.264 (AVC)"
                        } else if (mime.startsWith("audio/")) {
                            val lang = if (format.containsKey(MediaFormat.KEY_LANGUAGE)) {
                                format.getString(MediaFormat.KEY_LANGUAGE) ?: "und"
                            } else {
                                "und"
                            }
                            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            } else {
                                48_000
                            }
                            val ch = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            } else {
                                2
                            }
                            val label = when {
                                lang.equals("gam", ignoreCase = true) -> "Internal Game Audio"
                                lang.equals("mic", ignoreCase = true) -> "Microphone Commentary"
                                audioIdx == 0 && recording.audioTrackCount >= 2 -> "Internal Game Audio"
                                audioIdx == 1 && recording.audioTrackCount >= 2 -> "Microphone Commentary"
                                else -> "Mixed Audio Track"
                            }
                            audioTracks += "Track ${audioIdx + 1}: $label (${sampleRate / 1000}kHz, ${ch}ch)"
                            audioIdx++
                        }
                    }
                }
                runCatching { extractor.release() }
            }

            if (audioTracks.isEmpty() && recording.mediaType == MediaType.VIDEO && recording.audioTrackCount > 0) {
                audioTracks += "Track 1: Mixed AAC Audio"
            }

            ClipDetailedMetadata(
                path = recording.filePath.ifBlank { recording.mediaUri },
                codec = resolvedCodec,
                bitrateBps = recording.bitrateBps,
                fps = recording.fps,
                width = resolvedWidth,
                height = resolvedHeight,
                fileSizeBytes = recording.sizeBytes,
                durationMs = recording.durationMs,
                audioTrackDescriptions = audioTracks
            )
        }

    private fun extractDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun handleSecurityException(
        sec: SecurityException,
        uris: List<Uri>,
        ids: List<Long>
    ): ScopedStorageActionResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return createWriteConsentOrError(uris, ids)
        }
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
            return ScopedStorageActionResult.RequiresUserConsent(
                intentSender = sec.userAction.actionIntent.intentSender,
                pendingIds = ids
            )
        }
        return ScopedStorageActionResult.Error("Storage permission denied for this external item.")
    }

    private fun createWriteConsentOrError(
        uris: List<Uri>,
        ids: List<Long>
    ): ScopedStorageActionResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uris.isNotEmpty()) {
            return runCatching {
                val pending = MediaStore.createWriteRequest(context.contentResolver, uris)
                ScopedStorageActionResult.RequiresUserConsent(pending.intentSender, ids)
            }.getOrElse {
                ScopedStorageActionResult.Error(it.localizedMessage ?: "Write permission required.")
            }
        }
        return ScopedStorageActionResult.Error("Write permission denied.")
    }

    private companion object {
        const val TAG = "MediaLibraryRepo"
    }
}
