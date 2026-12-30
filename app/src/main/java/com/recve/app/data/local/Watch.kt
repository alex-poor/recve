package com.recve.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** One thing the user is tracking: a package (and optionally a pinned version). */
@Entity(
    tableName = "watch_items",
    indices = [Index(value = ["ecosystem", "packageName", "version"], unique = true)],
)
data class WatchItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ecosystem: String,
    val packageName: String,
    val version: String?,
    val addedAt: Long = System.currentTimeMillis(),
)

@Dao
interface WatchDao {
    @Query("SELECT * FROM watch_items ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchItemEntity>>

    @Query("SELECT * FROM watch_items ORDER BY addedAt DESC")
    suspend fun getAll(): List<WatchItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: WatchItemEntity): Long

    @Query("DELETE FROM watch_items WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(entities = [WatchItemEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun watchDao(): WatchDao
}
