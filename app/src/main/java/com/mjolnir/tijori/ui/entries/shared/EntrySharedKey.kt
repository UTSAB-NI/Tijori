package com.mjolnir.tijori.ui.entries.shared

/**
 * Shared-bounds key tagging the viewer on the detail screen of an entry. Nothing in the
 * category/owner lists carries the matching tag any more (no thumbnails), so the detail simply fades in. Use it with `Modifier.documentSharedBounds(key)`.
 *
 * Swap note: the Home FAB container transform keeps using `com.mjolnir.tijori.ui.motion.FabSharedKey`
 * unchanged; do not add a second FAB key.
 */
data class EntrySharedKey(val entryId: String)
