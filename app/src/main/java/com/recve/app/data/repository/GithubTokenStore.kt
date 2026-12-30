package com.recve.app.data.repository

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the GitHub OAuth token encrypted at rest with an AES-256-GCM key held in the
 * AndroidKeyStore (hardware-backed where available). The key never leaves the Keystore;
 * only the IV + ciphertext are kept in app-private SharedPreferences.
 *
 * If the key is ever invalidated or the stored blob can't be decrypted, the token is dropped
 * and the user is treated as signed out — never a crash.
 */
class GithubTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("recve_github", Context.MODE_PRIVATE)

    var token: String?
        get() {
            migrateLegacyIfNeeded()
            return decrypt()
        }
        set(value) {
            if (value == null) {
                clear()
                return
            }
            runCatching { encrypt(value) }.onSuccess { (iv, ct) ->
                prefs.edit()
                    .putString(KEY_IV, iv)
                    .putString(KEY_CIPHERTEXT, ct)
                    .remove(KEY_LEGACY)
                    .apply()
            }
        }

    fun clear() {
        prefs.edit().remove(KEY_CIPHERTEXT).remove(KEY_IV).remove(KEY_LEGACY).apply()
    }

    private fun encrypt(plain: String): Pair<String, String> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) to Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    private fun decrypt(): String? {
        val ivB64 = prefs.getString(KEY_IV, null) ?: return null
        val ctB64 = prefs.getString(KEY_CIPHERTEXT, null) ?: return null
        return runCatching {
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrElse {
            clear()
            null
        }
    }

    /** Migrate a v0.1 plaintext token, if present, to the encrypted form. */
    private fun migrateLegacyIfNeeded() {
        val legacy = prefs.getString(KEY_LEGACY, null) ?: return
        runCatching { encrypt(legacy) }
            .onSuccess { (iv, ct) ->
                prefs.edit()
                    .putString(KEY_IV, iv)
                    .putString(KEY_CIPHERTEXT, ct)
                    .remove(KEY_LEGACY)
                    .apply()
            }
            .onFailure { prefs.edit().remove(KEY_LEGACY).apply() }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "recve_github_token_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val KEY_IV = "token_iv"
        const val KEY_CIPHERTEXT = "token_ct"
        const val KEY_LEGACY = "token" // v0.1 plaintext key
    }
}
