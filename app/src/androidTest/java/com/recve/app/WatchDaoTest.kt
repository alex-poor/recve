package com.recve.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.recve.app.data.local.AppDatabase
import com.recve.app.data.local.WatchDao
import com.recve.app.data.local.WatchItemEntity
import com.recve.app.data.local.WatchKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies the re-sync delete queries keep manual items and prune only the right rows. */
@RunWith(AndroidJUnit4::class)
class WatchDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: WatchDao

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.watchDao()
    }

    @After
    fun tearDown() = db.close()

    private fun pkg(name: String, repo: String) = WatchItemEntity(
        ecosystem = "NPM", packageName = name, version = "1.0.0",
        kind = WatchKind.PACKAGE, sourceRepo = repo,
    )

    @Test
    fun deleteBySourceRepo_removesOnlyThatRepo() = runBlocking {
        dao.insert(pkg("a", "acme/web"))
        dao.insert(pkg("b", "acme/web"))
        dao.insert(pkg("c", "acme/api"))
        dao.insert(pkg("manual", "")) // manual add

        val removed = dao.deleteBySourceRepo("acme/web")

        assertEquals(2, removed)
        val remaining = dao.getAll().map { it.packageName }.toSet()
        assertEquals(setOf("c", "manual"), remaining)
    }

    @Test
    fun deleteImportedReposNotIn_prunesOrphansButKeepsManual() = runBlocking {
        dao.insert(pkg("a", "acme/web"))
        dao.insert(pkg("c", "acme/api"))
        dao.insert(pkg("gone", "acme/removed"))
        dao.insert(pkg("manual", "")) // manual add must survive

        val removed = dao.deleteImportedReposNotIn(listOf("acme/web", "acme/api"))

        assertEquals(1, removed) // only acme/removed
        val remaining = dao.getAll().map { it.packageName }.toSet()
        assertEquals(setOf("a", "c", "manual"), remaining)
    }
}
