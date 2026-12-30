package com.recve.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.recve.app.data.repository.GithubTokenStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on a real device/emulator — exercises the AndroidKeyStore AES-GCM round-trip that
 * can't be unit-tested on the JVM.
 */
@RunWith(AndroidJUnit4::class)
class GithubTokenStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun setUp() = GithubTokenStore(context).clear()
    @After fun tearDown() = GithubTokenStore(context).clear()

    @Test
    fun roundTripsThroughKeystore() {
        val store = GithubTokenStore(context)
        assertNull(store.token)
        store.token = "gho_test_token_ABC123"
        assertEquals("gho_test_token_ABC123", store.token)
    }

    @Test
    fun persistsAcrossInstances() {
        GithubTokenStore(context).token = "gho_persist_me"
        // A fresh instance (as after process restart) must decrypt the same value.
        assertEquals("gho_persist_me", GithubTokenStore(context).token)
    }

    @Test
    fun clearRemovesToken() {
        val store = GithubTokenStore(context)
        store.token = "gho_to_be_cleared"
        store.clear()
        assertNull(store.token)
    }

    @Test
    fun storedBlobIsNotPlaintext() {
        val secret = "gho_PLAINTEXT_MARKER_xyz"
        GithubTokenStore(context).token = secret
        val raw = context.getSharedPreferences("recve_github", Context.MODE_PRIVATE)
            .all.values.joinToString("|") { it.toString() }
        assertFalse("token must not be stored in plaintext", raw.contains(secret))
    }
}
