package com.mjolnir.tijori.security

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.mjolnir.tijori.data.vault.thumbnail.EntryThumbnailLoader
import com.mjolnir.tijori.ui.entries.editor.ScannerCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class LockState { NEEDS_SETUP, LOCKED, UNLOCKED }

/**
 * Single source of truth for "is the app locked?". The UI shows the lock screen whenever the
 * state isn't UNLOCKED, and only then composes the real app, so nothing sensitive is even
 * in the UI tree while locked.
 *
 * Locks: on cold start, and when the app has been in the background longer than the configured timeout
 * (the timeout, set in Settings, keeps the system file picker / share sheet from re-locking you).
 */
@Singleton
class AppLockManager @Inject constructor(
    private val pinStore: PinStore,
    private val fileStore: SecureFileStore,
    private val securityPrefs: SecurityPrefs,
    private val entryThumbnails: EntryThumbnailLoader,
    @ApplicationContext private val context: Context,
) {
    private val _state = MutableStateFlow(
        if (pinStore.hasPin()) LockState.LOCKED else LockState.NEEDS_SETUP,
    )
    val state: StateFlow<LockState> = _state.asStateFlow()

    private var backgroundedAt: Long? = null

    // Lock pause for external flows (scanner/picker). Memory only, never persisted: a new process starts null.
    @Volatile private var externalFlowStartedAt: Long? = null

    /** Call right before launching the scanner/picker; the pause is capped by [LockGrace.MAX_EXTERNAL_FLOW_MS]. */
    fun beginExternalFlow() { externalFlowStartedAt = SystemClock.elapsedRealtime() }

    /** Call when the scanner/picker returns (result or cancel). */
    fun endExternalFlow() { externalFlowStartedAt = null }

    /** Call once from Application.onCreate (must run on the main thread). */
    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                backgroundedAt = SystemClock.elapsedRealtime()
            }

            override fun onStart(owner: LifecycleOwner) {
                val at = backgroundedAt ?: return
                backgroundedAt = null
                val now = SystemClock.elapsedRealtime()
                val flowStart = externalFlowStartedAt
                val shouldLock = LockGrace.shouldLock(
                    elapsedInBackgroundMs = now - at,
                    timeoutMs = securityPrefs.lockTimeoutMs.value,
                    externalFlowActive = flowStart != null,
                    externalFlowAgeMs = if (flowStart != null) now - flowStart else 0L,
                )
                if (shouldLock) lock()
            }
        })
    }

    fun unlock() { _state.value = LockState.UNLOCKED }

    fun lock() {
        if (_state.value != LockState.UNLOCKED) return
        _state.value = LockState.LOCKED
        entryThumbnails.clearMemory()
        // Don't leave decrypted viewer/share copies lying around while locked.
        CoroutineScope(Dispatchers.IO).launch {
            fileStore.clearTempFiles()
            ScannerCache.sweep(context)
        }
    }
}
