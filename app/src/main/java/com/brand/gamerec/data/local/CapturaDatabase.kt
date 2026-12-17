package com.brand.gamerec.data.local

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
    val gameName: String = "Gameplay",
    val gamePackageName: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val mediaType: String = MediaType.VIDEO,
    val folderName: String = "Captura",
    val isFavorite: Boolean = false,
    val audioTrackCount: Int = 1,
    val isTrimmed: Boolean = false
)

@Entity(tableName = "game_profiles")
data class GameProfileEntity(
    @PrimaryKey val packageName: String,
    val gameName: String,
    val resolutionWidth: Int,
    val resolutionHeight: Int,
    val targetFps: Int,
    val bitrateMbps: Float,
    val recordInternalAudio: Boolean,
    val recordMicAudio: Boolean,
    val orientationMode: String,
    val autoApplyOnLaunch: Boolean = true
)

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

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

    @Query("SELECT DISTINCT gameName FROM recordings WHERE gameName != '' ORDER BY gameName ASC")
    fun observeDistinctGames(): Flow<List<String>>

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

@Dao
interface GameProfileDao {
    @Query("SELECT * FROM game_profiles ORDER BY gameName ASC")
    fun observeAll(): Flow<List<GameProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: GameProfileEntity)

    @Query("DELETE FROM game_profiles WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}

@Database(
    entities = [RecordingEntity::class, GameProfileEntity::class],
    version = 3,
    exportSchema = false
)
abstract class CapturaDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun gameProfileDao(): GameProfileDao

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
    }
}
