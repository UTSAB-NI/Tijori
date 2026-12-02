package com.mjolnir.tijori.ui.theme

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** How the app picks light or dark. [Black] is dark with true-black surfaces (saves power on OLED). */
enum class ThemeMode(val label: String) {
    System("Follow system"),
    Light("Light"),
    Dark("Dark"),
    Black("True black"),
    ;

    companion object {
        fun parse(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: System
    }
}

/** Accent colour of buttons, highlights and the hero card. */
enum class Accent(val label: String) {
    Gold("Gold"),
    Teal("Teal"),
    Rose("Rose"),
    Blue("Blue"),
    Green("Green"),
    Violet("Violet"),
    ;

    companion object {
        fun parse(name: String?): Accent = entries.firstOrNull { it.name == name } ?: Gold
    }
}

/** Blocks of the Home screen the user can hide or reorder. The category/person list itself is always shown. */
enum class HomeSection(val label: String) {
    Hero("Vault summary"),
    Pinned("Pinned"),
    Expired("Expired"),
    ExpiringSoon("Expiring soon"),
    ;

    companion object {
        val DefaultOrder: List<HomeSection> = entries.toList()

        /** The stored order, with sections missing from it (added later) appended in default order. */
        fun parseOrder(stored: String?): List<HomeSection> {
            val parsed = stored.orEmpty().split(',').mapNotNull { name -> entries.firstOrNull { it.name == name } }.distinct()
            return parsed + DefaultOrder.filter { it !in parsed }
        }

        fun parseHidden(stored: String?): Set<HomeSection> =
            stored.orEmpty().split(',').mapNotNull { name -> entries.firstOrNull { it.name == name } }.toSet()
    }
}

/** Look-and-feel choices, kept on this phone only. Stores no document data. */
@Singleton
class AppearancePrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("tijori_appearance", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(ThemeMode.parse(prefs.getString(KEY_MODE, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accent = MutableStateFlow(Accent.parse(prefs.getString(KEY_ACCENT, null)))
    val accent: StateFlow<Accent> = _accent.asStateFlow()

    private val _homeOrder = MutableStateFlow(HomeSection.parseOrder(prefs.getString(KEY_HOME_ORDER, null)))
    val homeOrder: StateFlow<List<HomeSection>> = _homeOrder.asStateFlow()

    private val _homeHidden = MutableStateFlow(HomeSection.parseHidden(prefs.getString(KEY_HOME_HIDDEN, null)))
    val homeHidden: StateFlow<Set<HomeSection>> = _homeHidden.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setAccent(accent: Accent) {
        prefs.edit().putString(KEY_ACCENT, accent.name).apply()
        _accent.value = accent
    }

    fun setHomeOrder(order: List<HomeSection>) {
        prefs.edit().putString(KEY_HOME_ORDER, order.joinToString(",") { it.name }).apply()
        _homeOrder.value = HomeSection.parseOrder(order.joinToString(",") { it.name })
    }

    fun setHomeSectionHidden(section: HomeSection, hidden: Boolean) {
        val next = if (hidden) _homeHidden.value + section else _homeHidden.value - section
        prefs.edit().putString(KEY_HOME_HIDDEN, next.joinToString(",") { it.name }).apply()
        _homeHidden.value = next
    }

    private companion object {
        const val KEY_MODE = "theme_mode"
        const val KEY_ACCENT = "accent"
        const val KEY_HOME_ORDER = "home_order"
        const val KEY_HOME_HIDDEN = "home_hidden"
    }
}
