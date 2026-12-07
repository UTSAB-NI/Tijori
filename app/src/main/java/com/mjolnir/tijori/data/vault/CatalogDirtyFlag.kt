package com.mjolnir.tijori.data.vault

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persisted "metadata changed since the last catalog upload" flag. Set by every repository
 * metadata mutation; cleared by the backup after the catalog was uploaded.
 */
@Singleton
class CatalogDirtyFlag private constructor(private val prefs: SharedPreferences) {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE))

    private val _dirty = MutableStateFlow(prefs.getBoolean(KEY, false))
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()

    fun isDirty(): Boolean = _dirty.value

    fun markDirty() = set(true)

    fun clear() = set(false)

    private fun set(value: Boolean) {
        prefs.edit { putBoolean(KEY, value) }
        _dirty.value = value
    }

    private companion object {
        const val PREFS = "tijori_catalog"
        const val KEY = "dirty"
    }
}
