package com.mjolnir.tijori.security

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the 32-byte SQLCipher key of the vault database.
 *
 * The key is random, generated once, wrapped with the Keystore-backed [KeystoreHelper.aead]
 * (AAD [AAD]) and stored base64 in SharedPreferences. Only the wrapped form is on disk. The key
 * is never logged.
 */
@Singleton
class DbKeyProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keystoreHelper: KeystoreHelper,
) {
    /** A fresh copy of the key (generated and stored on first call). The caller owns the array. */
    @Synchronized
    fun getKey(): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(KEY_WRAPPED, null)
        if (wrapped != null) {
            return keystoreHelper.aead.decrypt(Base64.decode(wrapped, Base64.NO_WRAP), AAD)
        }
        val key = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val encoded = Base64.encodeToString(keystoreHelper.aead.encrypt(key, AAD), Base64.NO_WRAP)
        // commit(): the key must be durable before any database is created with it.
        prefs.edit(commit = true) { putString(KEY_WRAPPED, encoded) }
        check(prefs.contains(KEY_WRAPPED)) { "Could not persist database key" }
        return key
    }

    private companion object {
        const val PREFS = "tijori_db_key"
        const val KEY_WRAPPED = "wrapped_key"
        const val KEY_BYTES = 32
        val AAD = "tijori-db-key".toByteArray()
    }
}
