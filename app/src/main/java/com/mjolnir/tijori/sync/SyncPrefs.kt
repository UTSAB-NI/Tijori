package com.mjolnir.tijori.sync

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Sync settings (toggled in Settings, Step 11) and the outcome of the latest sync. */
@Singleton
class SyncPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("tijori_sync", Context.MODE_PRIVATE)

    data class Status(val lastSyncMillis: Long? = null, val error: String? = null)

    var autoBackupEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO, value).apply()

    var wifiOnly: Boolean
        get() = prefs.getBoolean(KEY_WIFI, false)
        set(value) = prefs.edit().putBoolean(KEY_WIFI, value).apply()

    private val _status = MutableStateFlow(
        Status(prefs.getLong(KEY_LAST, 0L).takeIf { it > 0 }, prefs.getString(KEY_ERROR, null)),
    )
    val status: StateFlow<Status> = _status.asStateFlow()

    fun recordSuccess() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST, now).remove(KEY_ERROR).apply()
        _status.value = Status(now, null)
    }

    fun recordError(message: String) {
        prefs.edit().putString(KEY_ERROR, message).apply()
        _status.value = _status.value.copy(error = message)
    }

    private companion object {
        const val KEY_AUTO = "auto_backup"
        const val KEY_WIFI = "wifi_only"
        const val KEY_LAST = "last_sync"
        const val KEY_ERROR = "last_error"
    }
}
