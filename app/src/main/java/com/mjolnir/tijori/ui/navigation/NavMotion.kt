package com.mjolnir.tijori.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.navigationevent.NavigationEvent
import com.mjolnir.tijori.ui.motion.TijoriMotion

/**
 * Transition for predictive back. The screen being left shrinks, slides away from the swipe
 * edge and fades; the screen underneath scales up into place. Built only from [TijoriMotion]
 * specs so it follows the same motion language as ordinary navigation.
 *
 * @param swipeEdge a [NavigationEvent] `EDGE_*` constant. A swipe from the right edge drags
 * the leaving screen toward the start; any other edge drags it toward the end.
 */
internal fun predictiveBackTransition(swipeEdge: Int): ContentTransform {
    val direction = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1 else 1
    return (
        scaleIn(animationSpec = TijoriMotion.spatial(), initialScale = PredictiveScale) +
            fadeIn(animationSpec = TijoriMotion.effects())
        ) togetherWith (
        scaleOut(animationSpec = TijoriMotion.spatial(), targetScale = PredictiveScale) +
            slideOutHorizontally(
                animationSpec = TijoriMotion.spatial<IntOffset>(),
                targetOffsetX = { fullWidth -> direction * (fullWidth * PredictiveSlide).toInt() },
            ) +
            fadeOut(animationSpec = TijoriMotion.effects())
        )
}

private const val PredictiveScale = 0.9f
private const val PredictiveSlide = 0.15f
