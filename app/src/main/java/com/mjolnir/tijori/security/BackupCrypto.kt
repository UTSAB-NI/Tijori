package com.mjolnir.tijori.security

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.AesGcmHkdfStreamingKey
import com.google.crypto.tink.streamingaead.AesGcmHkdfStreamingParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import com.google.crypto.tink.util.SecretBytes
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backup encryption: a key the USER controls (passphrase), independent of this phone's Keystore.
 *
 *   passphrase --PBKDF2(600k, salt)--> 256-bit backup key --> AES-256-GCM streaming AEAD
 *
 * Local copies of the derived key are stored wrapped by the Keystore (so background sync can
 * run without asking for the passphrase). The passphrase itself is never stored anywhere.
 */
@Singleton
class BackupCrypto @Inject constructor(
    @ApplicationContext context: Context,
    private val keystore: KeystoreHelper,
) {
    private val prefs = context.getSharedPreferences("tijori_backup", Context.MODE_PRIVATE)

    init { StreamingAeadConfig.register() }

    // ---- key derivation ----

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Turn raw key bytes into a streaming AEAD (same algorithm as the on-device vault). */
    fun streamingAead(key: ByteArray): StreamingAead {
        val params = AesGcmHkdfStreamingParameters.builder()
            .setKeySizeBytes(32)
            .setDerivedAesGcmKeySizeBytes(32)
            .setHkdfHashType(AesGcmHkdfStreamingParameters.HashType.SHA256)
            .setCiphertextSegmentSizeBytes(4096)
            .build()
        val tinkKey = AesGcmHkdfStreamingKey.create(
            params, SecretBytes.copyFrom(key, InsecureSecretKeyAccess.get()),
        )
        val handle = KeysetHandle.newBuilder()
            .addEntry(KeysetHandle.importKey(tinkKey).withFixedId(1).makePrimary())
            .build()
        return handle.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
    }

    // ---- passphrase check value (stored in Drive next to the salt) ----

    /** Encrypts a known string; decrypting it proves the passphrase was right. */
    fun createVerifier(key: ByteArray): String {
        val out = ByteArrayOutputStream()
        streamingAead(key).newEncryptingStream(out, VERIFIER_AAD).use { it.write(VERIFIER_PLAIN) }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun checkVerifier(key: ByteArray, verifier: String): Boolean = try {
        val bytes = Base64.decode(verifier, Base64.NO_WRAP)
        streamingAead(key).newDecryptingStream(ByteArrayInputStream(bytes), VERIFIER_AAD)
            .use { it.readBytes() }.contentEquals(VERIFIER_PLAIN)
    } catch (e: Exception) {
        false // wrong key => authentication failure
    }

    // ---- local storage of the derived key (Keystore-wrapped) ----

    fun hasKey(): Boolean = prefs.contains(KEY_WRAPPED)

    fun saveKey(key: ByteArray) {
        val wrapped = keystore.aead.encrypt(key, WRAP_AAD)
        prefs.edit().putString(KEY_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP)).apply()
    }

    fun loadKey(): ByteArray? = prefs.getString(KEY_WRAPPED, null)?.let {
        keystore.aead.decrypt(Base64.decode(it, Base64.NO_WRAP), WRAP_AAD)
    }

    /** Backup AEAD from the stored key, or null if backup isn't set up on this device. */
    fun loadStreamingAead(): StreamingAead? = loadKey()?.let(::streamingAead)

    fun clearKey() = prefs.edit().remove(KEY_WRAPPED).apply()

    companion object {
        const val ITERATIONS = 600_000
        private const val SALT_BYTES = 16
        private const val KEY_WRAPPED = "wrapped_key"
        private val WRAP_AAD = "tijori-backup-key".toByteArray()
        private val VERIFIER_AAD = "tijori-verifier".toByteArray()
        private val VERIFIER_PLAIN = "tijori-backup-v1".toByteArray()

        fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
        fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
    }
}
