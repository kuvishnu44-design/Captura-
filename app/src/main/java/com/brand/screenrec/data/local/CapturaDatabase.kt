package com.brand.screenrec.data.local

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

object MediaType {
    const val VIDEO = "VIDEO"
    const val SCREENSHOT = "SCREENSHOT"
}

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val mediaUri: String,
    val filePath: String = "",
    val thumbnailPath: String? = null,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateBps: Int,
    val codec: String,
    val captureLabel: String = "Screen",
    val sourceTag: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val mediaType: String = MediaType.VIDEO,
    val folderName: String = "Captura",
    val isFavorite: Boolean = false,
    val audioTrackCount: Int = 1,
    val isTrimmed: Boolean = false
)

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings ORDER BY createdAtEpochMs DESC LIMIT 1")
    fun observeLatest(): Flow<RecordingEntity?>

    @RawQuery(observedEntities = [RecordingEntity::class])
    fun pagedRecordings(query: SupportSQLiteQuery): PagingSource<Int, RecordingEntity>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<RecordingEntity?>

    @Query("SELECT * FROM recordings ORDER BY createdAtEpochMs DESC")
    suspend fun getAllSnapshot(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE mediaUri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): RecordingEntity?

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM recordings")
    fun observeTotalBytesUsed(): Flow<Long>

    @Query("SELECT DISTINCT captureLabel FROM recordings WHERE captureLabel != '' ORDER BY captureLabel ASC")
    fun observeDistinctLabels(): Flow<List<String>>

    @Query("SELECT DISTINCT folderName FROM recordings WHERE folderName != '' ORDER BY folderName ASC")
    fun observeDistinctFolders(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecordingEntity): Long

    @Query("UPDATE recordings SET title = :newTitle WHERE id = :id")
    suspend fun renameById(id: Long, newTitle: String)

    @Query("UPDATE recordings SET title = :newTitle, filePath = :newFilePath, mediaUri = :newUri WHERE id = :id")
    suspend fun updateTitleAndPath(id: Long, newTitle: String, newFilePath: String, newUri: String)

    @Query("UPDATE recordings SET folderName = :folderName, filePath = :newFilePath, mediaUri = :newUri WHERE id = :id")
    suspend fun updateFolderAndPath(id: Long, folderName: String, newFilePath: String, newUri: String)

    @Query("UPDATE recordings SET isFavorite = :favorite WHERE id IN (:ids)")
    suspend fun updateFavorite(ids: List<Long>, favorite: Boolean)

    @Query("UPDATE recordings SET sizeBytes = :sizeBytes, durationMs = :durationMs, width = :width, height = :height, isTrimmed = :isTrimmed WHERE id = :id")
    suspend fun updateClipMetrics(
        id: Long,
        sizeBytes: Long,
        durationMs: Long,
        width: Int,
        height: Int,
        isTrimmed: Boolean
    )

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recordings WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Entity(tableName = "editor_drafts")
data class EditorDraftEntity(
    @PrimaryKey val recordingId: Long,
    val projectJson: String,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Dao
interface EditorDraftDao {
    @Query("SELECT * FROM editor_drafts WHERE recordingId = :recordingId LIMIT 1")
    suspend fun getDraft(recordingId: Long): EditorDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: EditorDraftEntity)

    @Query("DELETE FROM editor_drafts WHERE recordingId = :recordingId")
    suspend fun deleteDraft(recordingId: Long)
}

@Database(
    entities = [RecordingEntity::class, EditorDraftEntity::class],
    version = 6,
    exportSchema = false
)
abstract class CapturaDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun editorDraftDao(): EditorDraftDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recordings ADD COLUMN mediaType TEXT NOT NULL DEFAULT 'VIDEO'")
                db.execSQL("ALTER TABLE recordings ADD COLUMN folderName TEXT NOT NULL DEFAULT 'Captura'")
                db.execSQL("ALTER TABLE recordings ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recordings ADD COLUMN audioTrackCount INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE recordings ADD COLUMN isTrimmed INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `editor_drafts` (`recordingId` INTEGER NOT NULL, `projectJson` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`recordingId`))"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `game_profiles`")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recordings_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `mediaUri` TEXT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `thumbnailPath` TEXT,
                        `durationMs` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `fps` INTEGER NOT NULL,
                        `bitrateBps` INTEGER NOT NULL,
                        `codec` TEXT NOT NULL,
                        `captureLabel` TEXT NOT NULL,
                        `sourceTag` TEXT,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `mediaType` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `audioTrackCount` INTEGER NOT NULL,
                        `isTrimmed` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `recordings_new` (
                        `id`, `title`, `mediaUri`, `filePath`, `thumbnailPath`, `durationMs`,
                        `sizeBytes`, `width`, `height`, `fps`, `bitrateBps`, `codec`,
                        `captureLabel`, `sourceTag`, `createdAtEpochMs`, `mediaType`,
                        `folderName`, `isFavorite`, `audioTrackCount`, `isTrimmed`
                    )
                    SELECT
                        `id`, `title`, `mediaUri`, `filePath`, `thumbnailPath`, `durationMs`,
                        `sizeBytes`, `width`, `height`, `fps`, `bitrateBps`, `codec`,
                        CASE WHEN `gameName` = 'Gameplay' THEN 'Screen' ELSE `gameName` END,
                        `gamePackageName`, `createdAtEpochMs`, `mediaType`,
                        `folderName`, `isFavorite`, `audioTrackCount`, `isTrimmed`
                    FROM `recordings`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `recordings`")
                db.execSQL("ALTER TABLE `recordings_new` RENAME TO `recordings`")
            }
        }
    }
}
