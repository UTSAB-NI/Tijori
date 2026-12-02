package com.mjolnir.tijori.ui.entries.shared

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.mjolnir.tijori.ui.components.FolderIcon

/** Icon keys offered when editing a category, in display order. Keys are stored in the database. */
val CategoryIconKeys: List<String> = listOf(
    "person", "home", "lock", "info", "star", "favorite", "place", "date_range",
    "email", "phone", "notifications", "warning", "check", "build", "shopping_cart", "face", "folder",
)

const val DEFAULT_CATEGORY_ICON_KEY = "info"

/** Maps a stored icon key to an icon; unknown keys fall back to the default icon. */
fun categoryIcon(key: String): ImageVector = when (key) {
    "person" -> Icons.Filled.Person
    "home" -> Icons.Filled.Home
    "lock" -> Icons.Filled.Lock
    "info" -> Icons.Filled.Info
    "star" -> Icons.Filled.Star
    "favorite" -> Icons.Filled.Favorite
    "place" -> Icons.Filled.Place
    "date_range" -> Icons.Filled.DateRange
    "email" -> Icons.Filled.Email
    "phone" -> Icons.Filled.Phone
    "notifications" -> Icons.Filled.Notifications
    "warning" -> Icons.Filled.Warning
    "check" -> Icons.Filled.Check
    "build" -> Icons.Filled.Build
    "shopping_cart" -> Icons.Filled.ShoppingCart
    "face" -> Icons.Filled.Face
    "folder" -> FolderIcon
    else -> Icons.Filled.Info
}

/** A folder's icon: its own key, or the plain folder glyph when none is set. */
fun folderIcon(key: String): ImageVector = if (key.isBlank()) FolderIcon else categoryIcon(key)

/** Colour key of a folder without a chosen colour. */
const val DEFAULT_FOLDER_COLOR_KEY = "primary_container"

/** A category colour as a background and the content colour that stays legible on it. */
@Immutable
data class CategoryColors(val container: Color, val content: Color)

/** Colour keys offered when editing a category, in display order. Keys are stored in the database. */
val CategoryColorKeys: List<String> = listOf(
    "primary", "secondary", "tertiary", "error",
    "primary_container", "secondary_container", "tertiary_container", "error_container",
    "surface_variant", "inverse", "primary_tonal", "tertiary_tonal",
)

const val DEFAULT_CATEGORY_COLOR_KEY = "secondary_container"

/** Resolves [key] against the current color scheme, so contrast follows light/dark theme. */
@Composable
fun categoryColors(key: String): CategoryColors = MaterialTheme.colorScheme.categoryColors(key)

fun ColorScheme.categoryColors(key: String): CategoryColors = when (key) {
    "primary" -> CategoryColors(primary, onPrimary)
    "secondary" -> CategoryColors(secondary, onSecondary)
    "tertiary" -> CategoryColors(tertiary, onTertiary)
    "error" -> CategoryColors(error, onError)
    "primary_container" -> CategoryColors(primaryContainer, onPrimaryContainer)
    "secondary_container" -> CategoryColors(secondaryContainer, onSecondaryContainer)
    "tertiary_container" -> CategoryColors(tertiaryContainer, onTertiaryContainer)
    "error_container" -> CategoryColors(errorContainer, onErrorContainer)
    "surface_variant" -> CategoryColors(surfaceVariant, onSurfaceVariant)
    "inverse" -> CategoryColors(inverseSurface, inverseOnSurface)
    "primary_tonal" -> CategoryColors(surfaceContainerHigh, primary)
    "tertiary_tonal" -> CategoryColors(surfaceContainerHigh, tertiary)
    else -> CategoryColors(secondaryContainer, onSecondaryContainer)
}
