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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Whether a watch item is an OSV package or an NVD/CPE product. */
object WatchKind {
    const val PACKAGE = "PACKAGE"
    const val PRODUCT = "PRODUCT"
}

/**
 * One thing the user is tracking.
 *  - PACKAGE: ecosystem + packageName (+ optional version) → OSV.
 *  - PRODUCT: cpeName identifies the product/version → NVD. ecosystem is "NVD",
 *    packageName holds "vendor:product", displayName is a friendly title.
 */
@Entity(
    tableName = "watch_items",
    indices = [Index(value = ["ecosystem", "packageName", "version", "sourceRepo"], unique = true)],
)
data class WatchItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ecosystem: String,
    val packageName: String,
    val version: String?,
    val kind: String = WatchKind.PACKAGE,
    val cpeName: String? = null,
    val displayName: String? = null,
    /**
     * GitHub repo ("owner/name") this item was imported from; empty for items added
     * manually or for NVD products. Part of the unique index so the same package can be
     * tracked once per repo it appears in (powers the feed's repo provenance + filter).
     */
    val sourceRepo: String = "",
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

    /** Remove all imported rows for one repo (used to replace a repo's deps on re-import). */
    @Query("DELETE FROM watch_items WHERE sourceRepo = :repo")
    suspend fun deleteBySourceRepo(repo: String): Int

    /**
     * Remove imported rows whose repo is no longer accessible. Manually-added items and NVD
     * products (sourceRepo = "") are never touched.
     */
    @Query("DELETE FROM watch_items WHERE sourceRepo != '' AND sourceRepo NOT IN (:keepRepos)")
    suspend fun deleteImportedReposNotIn(keepRepos: List<String>): Int
}

/**
 * Cached ranked feed, persisted so a cold start can show the last-known feed instantly while
 * a fresh one is fetched in the background. Single row (id = 0); [json] is the serialized
 * `List<Vulnerability>`. Derived data — safe to drop on a destructive migration.
 */
@Entity(tableName = "feed_cache")
data class FeedCacheEntity(
    @PrimaryKey val id: Int = 0,
    val json: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface FeedCacheDao {
    @Query("SELECT * FROM feed_cache WHERE id = 0")
    suspend fun get(): FeedCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: FeedCacheEntity)

    @Query("DELETE FROM feed_cache")
    suspend fun clear()
}

/**
 * A vulnerability the user has manually confirmed does not affect them and dismissed. Its
 * [vulnId] (the OSV/CVE id) is filtered out of the feed until restored. Keyed by id so the
 * same advisory stays dismissed across refreshes and re-imports.
 */
@Entity(tableName = "dismissed_vulns")
data class DismissedVulnEntity(
    @PrimaryKey val vulnId: String,
    val dismissedAt: Long = System.currentTimeMillis(),
)

@Dao
interface DismissedVulnDao {
    @Query("SELECT vulnId FROM dismissed_vulns")
    fun observeIds(): Flow<List<String>>

    @Query("SELECT * FROM dismissed_vulns ORDER BY dismissedAt DESC")
    fun observeAll(): Flow<List<DismissedVulnEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DismissedVulnEntity)

    @Query("DELETE FROM dismissed_vulns WHERE vulnId = :vulnId")
    suspend fun delete(vulnId: String)
}

@Database(
    entities = [WatchItemEntity::class, FeedCacheEntity::class, DismissedVulnEntity::class],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun watchDao(): WatchDao
    abstract fun feedCacheDao(): FeedCacheDao
    abstract fun dismissedVulnDao(): DismissedVulnDao
}

/**
 * v3 → v4 adds the derived [FeedCacheEntity] table. It must be a real migration, NOT a
 * destructive one: the watch_items table holds the user's GitHub-imported watchlist, which is
 * expensive to rebuild and must survive schema changes. Any future schema bump must add a
 * migration here rather than fall back to wiping the database.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `feed_cache` " +
                "(`id` INTEGER NOT NULL, `json` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
    }
}

/**
 * v4 → v5 adds [DismissedVulnEntity]. Non-destructive, like [MIGRATION_3_4]: it only CREATEs
 * the new table and leaves watch_items (the user's watchlist) and feed_cache untouched.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `dismissed_vulns` " +
                "(`vulnId` TEXT NOT NULL, `dismissedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`vulnId`))",
        )
    }
}
