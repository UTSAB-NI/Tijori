package com.mjolnir.tijori.ui.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

/**
 * Tijori's motion tokens. Material3 1.4.0 keeps `MotionScheme` internal, so the app owns
 * equivalent specs here: springs for spatial motion, tweens for effects.
 *
 * Choosing a spec:
 * - Use [spatial] / [fastSpatial] (springs) for anything that moves or changes geometry:
 *   position, size, shape, scale, slide. Springs keep velocity when interrupted, so a
 *   reversed transition does not jerk.
 * - Use [effects] (a tween with the standard easing) for anything that changes appearance in
 *   place: alpha and color. Springs overshoot, which is visible and wrong on alpha and color.
 *
 * Pure values and factories only: no composables and no dependency on any screen.
 * [fadeThrough], [forward] and [backward] are plain functions, so they can be called from any
 * `AnimatedContent` or `NavDisplay` transition-spec lambda, whatever its scope receiver.
 */
object TijoriMotion {
    const val DurationShortMillis = 150
    const val DurationMediumMillis = 300
    const val DurationLongMillis = 450

    /** Default easing for effects and simple tweens. */
    val EasingStandard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** For elements entering the screen. */
    val EasingEmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** For elements leaving the screen. */
    val EasingEmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Spring for position, size and shape changes. */
    fun <T> spatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)

    /** Stiffer spring for small controls (switches, chips, icons). */
    fun <T> fastSpatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessHigh)

    /** Tween for alpha and color. */
    fun <T> effects(): FiniteAnimationSpec<T> =
        tween(durationMillis = DurationMediumMillis, easing = EasingStandard)

    /** Content swaps in place: the old content fades out quickly, then the new one fades in. */
    fun fadeThrough(): ContentTransform =
        fadeIn(
            animationSpec = tween(
                durationMillis = DurationMediumMillis - DurationShortMillis,
                delayMillis = DurationShortMillis,
                easing = EasingStandard,
            ),
        ) togetherWith fadeOut(
            animationSpec = tween(durationMillis = DurationShortMillis, easing = EasingStandard),
        )

    /** Navigating deeper: new content slides in from the end, old content slides out to the start. */
    fun forward(): ContentTransform = slide(towardEnd = true)

    /** Navigating back: new content slides in from the start, old content slides out to the end. */
    fun backward(): ContentTransform = slide(towardEnd = false)

    private fun slide(towardEnd: Boolean): ContentTransform {
        val direction = if (towardEnd) 1 else -1
        return (
            slideInHorizontally(
                animationSpec = spatial<IntOffset>(),
                initialOffsetX = { fullWidth -> direction * (fullWidth * SlideFraction).toInt() },
            ) + fadeIn(animationSpec = effects())
            ) togetherWith (
            slideOutHorizontally(
                animationSpec = spatial<IntOffset>(),
                targetOffsetX = { fullWidth -> -direction * (fullWidth * SlideFraction).toInt() },
            ) + fadeOut(animationSpec = effects())
            )
    }

    private const val SlideFraction = 0.3f

    /** Horizontal offsets, in dp, for the wrong-PIN shake, applied one per [shakeStepMillis]. */
    val shakeOffsetsDp: List<Float> = listOf(-14f, 14f, -10f, 10f, -5f, 0f)

    /** Duration of each step of the wrong-PIN shake. */
    const val shakeStepMillis = 45
}
