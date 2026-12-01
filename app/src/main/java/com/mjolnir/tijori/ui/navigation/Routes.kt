package com.mjolnir.tijori.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Navigation 3 destinations are plain serializable objects ("keys").
 * The back stack is just a list of these keys that WE own.
 * More routes (Detail, Add, Settings...) get added in later steps.
 */
@Serializable
data object HomeRoute : NavKey

@Serializable
data object AddRoute : NavKey

@Serializable
data class DetailRoute(val docId: String) : NavKey

@Serializable
data object AuthRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object ChangePinRoute : NavKey
