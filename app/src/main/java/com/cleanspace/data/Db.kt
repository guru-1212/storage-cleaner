package com.cleanspace.data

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
import kotlinx.coroutines.flow.Flow

/** Saved photo checks, so the next scan only looks at new or changed photos. */
@Entity(tableName = "analysis")
data class ImageAnalysis(
    @PrimaryKey val path: String,
    val size: Long,
    val modified: Long,
    val sharpness: Float,
    val brightness: Float,
    val contrast: Float,
    val dhash: Long,
)

/** A file in the Recycle bin. */
@Entity(tableName = "bin")
data class BinEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalPath: String,
    val binPath: String,
    val size: Long,
    val deletedAt: Long,
    val kind: String,
)

/** One clean-up, for the History screen. */
@Entity(tableName = "history")
data class CleanHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val items: Int,
    val bytes: Long,
    val toBin: Boolean,
    val category: String,
)

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM analysis")
    suspend fun all(): List<ImageAnalysis>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(items: List<ImageAnalysis>)
}

@Dao
interface BinDao {
    @Query("SELECT * FROM bin ORDER BY deletedAt DESC")
    fun observeAll(): Flow<List<BinEntry>>

    @Query("SELECT * FROM bin")
    suspend fun all(): List<BinEntry>

    @Query("SELECT * FROM bin WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<BinEntry>

    @Query("SELECT * FROM bin WHERE deletedAt < :before")
    suspend fun olderThan(before: Long): List<BinEntry>

    @Insert
    suspend fun insert(entry: BinEntry): Long

    @Query("DELETE FROM bin WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<Long>)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY time DESC")
    fun observeAll(): Flow<List<CleanHistory>>

    @Insert
    suspend fun insert(item: CleanHistory)
}

@Database(entities = [ImageAnalysis::class, BinEntry::class, CleanHistory::class], version = 1, exportSchema = false)
abstract class CleanDb : RoomDatabase() {
    abstract fun analysis(): AnalysisDao
    abstract fun bin(): BinDao
    abstract fun history(): HistoryDao

    companion object {
        @Volatile
        private var instance: CleanDb? = null

        fun get(context: Context): CleanDb =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, CleanDb::class.java, "cleanspace.db")
                    .build().also { instance = it }
            }
    }
}
