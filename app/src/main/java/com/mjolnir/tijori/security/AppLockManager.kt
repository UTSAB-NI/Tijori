package com.mjolnir.tijori.security

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.mjolnir.tijori.data.thumbnail.ThumbnailLoader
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
    private val thumbnails: ThumbnailLoader,
) {
    private val _state = MutableStateFlow(
        if (pinStore.hasPin()) LockState.LOCKED else LockState.NEEDS_SETUP,
    )
    val state: StateFlow<LockState> = _state.asStateFlow()

    private var backgroundedAt: Long? = null

    /** Call once from Application.onCreate (must run on the main thread). */
    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                backgroundedAt = SystemClock.elapsedRealtime()
            }

            override fun onStart(owner: LifecycleOwner) {
                val at = backgroundedAt ?: return
                backgroundedAt = null
                if (SystemClock.elapsedRealtime() - at >= securityPrefs.lockTimeoutMs.value) lock()
            }
        })
    }

    fun unlock() { _state.value = LockState.UNLOCKED }

    fun lock() {
        if (_state.value != LockState.UNLOCKED) return
        _state.value = LockState.LOCKED
        thumbnails.clearMemory()
        // Don't leave decrypted viewer/share copies lying around while locked.
        CoroutineScope(Dispatchers.IO).launch { fileStore.clearTempFiles() }
    }
}
