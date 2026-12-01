package com.mjolnir.tijori.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** User-tunable security behaviour. Flows, so the UI and the Activity react instantly. */
@Singleton
class SecurityPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("tijori_security", Context.MODE_PRIVATE)

    private val _lockTimeoutMs = MutableStateFlow(prefs.getLong(KEY_TIMEOUT, DEFAULT_TIMEOUT_MS))
    /** How long the app may stay in the background before it locks. */
    val lockTimeoutMs: StateFlow<Long> = _lockTimeoutMs.asStateFlow()

    private val _blockScreenshots = MutableStateFlow(prefs.getBoolean(KEY_BLOCK, true))
    /** FLAG_SECURE: no screenshots, no screen recording, blank preview in recents. */
    val blockScreenshots: StateFlow<Boolean> = _blockScreenshots.asStateFlow()

    fun setLockTimeout(ms: Long) {
        prefs.edit().putLong(KEY_TIMEOUT, ms).apply()
        _lockTimeoutMs.value = ms
    }

    fun setBlockScreenshots(block: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK, block).apply()
        _blockScreenshots.value = block
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 30_000L
        /** Never "immediately": the system file picker and share sheet would re-lock you mid-task. */
        val TIMEOUT_OPTIONS = listOf(
            15_000L to "15 seconds",
            30_000L to "30 seconds",
            60_000L to "1 minute",
            300_000L to "5 minutes",
        )
        private const val KEY_TIMEOUT = "lock_timeout_ms"
        private const val KEY_BLOCK = "block_screenshots"
    }
}
