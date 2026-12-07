package com.mjolnir.tijori.ui.entries.shared

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Small UI preferences for entries. Stores only ids, never titles or other content. */
@Singleton
class EntryUiPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("tijori_entry_ui", Context.MODE_PRIVATE)

    private val _lastOwnerId = MutableStateFlow(prefs.getString(KEY_LAST_OWNER, null))
    /** Owner picked for the last saved entry; the editor preselects it. */
    val lastOwnerId: StateFlow<String?> = _lastOwnerId.asStateFlow()

    fun setLastOwnerId(id: String?) {
        prefs.edit().putString(KEY_LAST_OWNER, id).apply()
        _lastOwnerId.value = id
    }

    private companion object {
        const val KEY_LAST_OWNER = "last_owner_id"
    }
}
