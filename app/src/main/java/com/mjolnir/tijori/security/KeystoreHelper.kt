package com.mjolnir.tijori.security

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the app's file-encryption key material.
 *
 * Two layers of keys:
 *  1. DATA keyset (AES-256-GCM streaming, 4 KB segments): encrypts the document files.
 *     Stored in SharedPreferences, but only in ENCRYPTED form.
 *  2. MASTER key (AES-256-GCM): lives inside Android Keystore (secure hardware / TEE where
 *     available) and is non-exportable. It encrypts the data keyset above.
 *
 * Tink creates both on first use and reloads them afterwards.
 */
@Singleton
class KeystoreHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val streamingAead: StreamingAead by lazy {
        StreamingAeadConfig.register()
        val handle = AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
        handle.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
    }

    /** Small-secret AEAD (also protected by the Keystore master key). Used to wrap the backup key. */
    val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, WRAP_KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    private companion object {
        const val WRAP_KEYSET_NAME = "tijori_wrap_keyset"
        const val KEYSET_NAME = "tijori_data_keyset"
        const val KEYSET_PREFS = "tijori_keyset_prefs"
        const val MASTER_KEY_URI = "android-keystore://tijori_master_key"
    }
}
