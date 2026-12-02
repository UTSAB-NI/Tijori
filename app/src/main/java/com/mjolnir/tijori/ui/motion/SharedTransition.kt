package com.mjolnir.tijori.ui.motion

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/**
 * The [SharedTransitionScope] wrapped around the nav display, or null outside it (previews,
 * tests). Provided by `TijoriNavHost`.
 */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/** Shared-bounds key linking a Home card thumbnail to the Detail viewer of the same document. */
data class DocumentSharedKey(val docId: String)

/** Shared-bounds key linking the Home FAB to the Add screen (container transform). */
data object FabSharedKey

/**
 * Marks this element as one side of a shared-bounds transition identified by [key]: the same
 * key on two screens makes the element morph between them during navigation.
 *
 * [resizeMode] defaults to scaling the stable content to the animating bounds with
 * [ContentScale.Fit] (right for thumbnails and viewers); pass
 * `SharedTransitionScope.ResizeMode.RemeasureToBounds` for a layout that should reflow instead
 * (a whole screen). [clipShape], when set, clips the element to that shape while it renders in
 * the overlay, which is what morphs a rounded FAB into a screen. Bounds animate with
 * [TijoriMotion.spatial]. The overlay is composed in memory only; nothing is persisted.
 *
 * Returns the receiver unchanged when [LocalSharedTransitionScope] is null (previews, tests,
 * anything outside `TijoriNavHost`).
 *
 * [LocalNavAnimatedContentScope] has no default and throws outside a nav entry, and the Compose
 * compiler forbids try/catch (and `runCatching`) around a composable read, so it cannot be
 * guarded directly. Instead it is only read after the shared-transition scope is found: that
 * scope is provided solely by `TijoriNavHost`, whose content is composed inside nav entries, so
 * the read is safe wherever the first check passes. This file is the only one that touches
 * either local.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.documentSharedBounds(
    key: Any,
    resizeMode: SharedTransitionScope.ResizeMode =
        SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.Center),
    clipShape: Shape? = null,
): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalNavAnimatedContentScope.current
    return with(sharedScope) {
        val state = rememberSharedContentState(key)
        if (clipShape == null) {
            this@documentSharedBounds.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = SpatialBoundsTransform,
                resizeMode = resizeMode,
            )
        } else {
            this@documentSharedBounds.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = SpatialBoundsTransform,
                resizeMode = resizeMode,
                clipInOverlayDuringTransition = OverlayClip(clipShape),
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val SpatialBoundsTransform = BoundsTransform { _, _ -> TijoriMotion.spatial() }
