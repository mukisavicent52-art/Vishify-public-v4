package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class DownloadStatus {
    DOWNLOADING,
    COMPLETED,
    FAILED
}

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artistName: String,
    val genre: String,
    val coverUrl: String?,
    val sourceUrl: String,
    val localFilePath: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val status: String,
    val progressPercent: Int,
    val lyrics: String?,
    val instrumental: Boolean,
    val downloadedAtMillis: Long = System.currentTimeMillis(),
    val album: String = "",
    val explicitContent: Boolean = false,
    val audioQuality: String? = null,
    val artworkStorageRef: String? = null,
    val offlineCoverPath: String? = null
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAtMillis DESC")
    fun observeDownloads(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks WHERE status = 'COMPLETED' ORDER BY downloadedAtMillis DESC")
    fun observeCompletedDownloads(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks WHERE trackId = :trackId LIMIT 1")
    suspend fun getDownloadById(trackId: String): DownloadedTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(entity: DownloadedTrackEntity)

    @Query("UPDATE downloaded_tracks SET progressPercent = :progress, status = :status, fileSizeBytes = :bytes WHERE trackId = :trackId")
    suspend fun updateProgress(trackId: String, progress: Int, status: String, bytes: Long)

    @Query("DELETE FROM downloaded_tracks WHERE trackId = :trackId")
    suspend fun deleteDownload(trackId: String)
}

@Database(entities = [DownloadedTrackEntity::class], version = 2, exportSchema = false)
abstract class VishifyDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloaded_tracks ADD COLUMN album TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE downloaded_tracks ADD COLUMN explicitContent INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloaded_tracks ADD COLUMN audioQuality TEXT")
                db.execSQL("ALTER TABLE downloaded_tracks ADD COLUMN artworkStorageRef TEXT")
                db.execSQL("ALTER TABLE downloaded_tracks ADD COLUMN offlineCoverPath TEXT")
            }
        }

        @Volatile
        private var INSTANCE: VishifyDatabase? = null

        fun getInstance(context: Context): VishifyDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VishifyDatabase::class.java,
                    "vishify_ug_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
