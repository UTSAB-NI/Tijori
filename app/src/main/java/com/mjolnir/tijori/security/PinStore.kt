 package com.mjolnir.tijori.security

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PinResult {
    data object Success : PinResult
    data class Wrong(val failedAttempts: Int) : PinResult
    data class LockedOut(val remainingMs: Long) : PinResult
}

/**
 * Stores and verifies the app PIN. The PIN itself is never stored.
 *
 * verifier = HMAC-SHA256( keystoreKey, PBKDF2-SHA256(pin, randomSalt, 120k iterations) )
 *
 *  - PBKDF2 makes each guess slow.
 *  - The HMAC key lives in Android Keystore and can't be exported, so even someone who
 *    copies the prefs file (salt + verifier) cannot brute-force the 1,000,000 possible
 *    6-digit PINs offline: every guess would need THIS device's Keystore.
 *  - Failed attempts are persisted and cause escalating lockouts, so killing the app
 *    doesn't reset the counter.
 */
@Singleton
class PinStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences("tijori_lock", Context.MODE_PRIVATE)

    fun hasPin(): Boolean = prefs.contains(KEY_VERIFIER)

    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, true)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(KEY_SALT, salt.toHex())
            .putString(KEY_VERIFIER, derive(pin, salt).toHex())
            .putInt(KEY_FAILS, 0)
            .remove(KEY_LOCK_DURATION)
            .apply()
    }

    fun verify(pin: String): PinResult {
        val remaining = lockoutRemainingMs()
        if (remaining > 0) return PinResult.LockedOut(remaining)

        val salt = prefs.getString(KEY_SALT, null)?.fromHex()
        val expected = prefs.getString(KEY_VERIFIER, null)?.fromHex()
        if (salt == null || expected == null) return PinResult.Wrong(0)

        return if (MessageDigest.isEqual(derive(pin, salt), expected)) { // constant-time compare
            prefs.edit().putInt(KEY_FAILS, 0).remove(KEY_LOCK_DURATION).apply()
            PinResult.Success
        } else {
            val fails = prefs.getInt(KEY_FAILS, 0) + 1
            val edit = prefs.edit().putInt(KEY_FAILS, fails)
            if (fails >= FREE_ATTEMPTS) {
                val duration = LOCKOUTS_MS[(fails - FREE_ATTEMPTS).coerceAtMost(LOCKOUTS_MS.lastIndex)]
                edit.putLong(KEY_LOCK_DURATION, duration)
                    .putLong(KEY_LOCK_ELAPSED, SystemClock.elapsedRealtime())
                    .putLong(KEY_LOCK_WALL, System.currentTimeMillis())
                    .putInt(KEY_LOCK_BOOT, bootCount())
            }
            edit.apply()
            if (fails >= FREE_ATTEMPTS) PinResult.LockedOut(lockoutRemainingMs()) else PinResult.Wrong(fails)
        }
    }

    fun attemptsLeftBeforeLockout(): Int =
        (FREE_ATTEMPTS - prefs.getInt(KEY_FAILS, 0)).coerceAtLeast(0)

    /** Remaining lockout in ms, or 0. */
    fun lockoutRemainingMs(): Long {
        val duration = prefs.getLong(KEY_LOCK_DURATION, 0L)
        if (duration == 0L) return 0L
        // Same boot: trust the monotonic clock (immune to the user changing the date).
        // After a reboot the monotonic clock resets, so fall back to wall-clock time.
        val elapsed = if (prefs.getInt(KEY_LOCK_BOOT, -1) == bootCount()) {
            SystemClock.elapsedRealtime() - prefs.getLong(KEY_LOCK_ELAPSED, 0L)
        } else {
            System.currentTimeMillis() - prefs.getLong(KEY_LOCK_WALL, 0L)
        }
        return (duration - elapsed).coerceIn(0L, duration)
    }

    // ---- crypto ----

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val stretched = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256))
            .encoded
        return Mac.getInstance("HmacSHA256").run {
            init(hmacKey())
            doFinal(stretched)
        }
    }

    private fun hmacKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(HMAC_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
            .apply { init(KeyGenParameterSpec.Builder(HMAC_ALIAS, KeyProperties.PURPOSE_SIGN).build()) }
            .generateKey()
    }

    private fun bootCount(): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    private fun String.fromHex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    companion object {
        const val PIN_LENGTH = 6

        /** Rejects 000000, 111111, 123456, 654321 and similar. Null = acceptable. */
        fun weakPinProblem(pin: String): String? {
            val d = pin.map { it - '0' }
            val allSame = d.all { it == d[0] }
            val diffs = d.zipWithNext { a, b -> b - a }
            val sequence = diffs.all { it == 1 } || diffs.all { it == -1 }
            return if (allSame || sequence) "That PIN is too easy to guess. Choose another." else null
        }

        private const val FREE_ATTEMPTS = 5
        private val LOCKOUTS_MS = longArrayOf(30_000, 60_000, 300_000, 900_000, 3_600_000)
        private const val PBKDF2_ITERATIONS = 120_000
        private const val HMAC_ALIAS = "tijori_pin_hmac"
        private const val KEY_SALT = "salt"
        private const val KEY_VERIFIER = "verifier"
        private const val KEY_FAILS = "fails"
        private const val KEY_BIOMETRIC = "biometric"
        private const val KEY_LOCK_DURATION = "lock_duration"
        private const val KEY_LOCK_ELAPSED = "lock_elapsed"
        private const val KEY_LOCK_WALL = "lock_wall"
        private const val KEY_LOCK_BOOT = "lock_boot"
    }
}
