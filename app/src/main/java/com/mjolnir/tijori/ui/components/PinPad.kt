package com.mjolnir.tijori.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mjolnir.tijori.security.PinStore
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.theme.TijoriTheme

// Component-intrinsic sizes.
private val KeySize = 76.dp
private val DotSize = 16.dp
private const val KeyPressedScale = 0.92f
private const val DotPulseScale = 1.25f

/**
 * A PIN entry pad: [PinDots] above an optional [statusContent] line above a [Keypad].
 *
 * The dots and the keypad are separate composables with their own parameters, so entering a digit
 * (a new [filledCount]) recomposes the dots but lets the keypad skip.
 */
@Composable
fun PinPad(
    filledCount: Int,
    enabled: Boolean,
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    errorTick: Int = 0,
    statusContent: @Composable () -> Unit = {},
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PinDots(filled = filledCount, shakeTrigger = errorTick)
        statusContent()
        Keypad(enabled = enabled, onDigit = onDigit, onBackspace = onBackspace)
    }
}

/** One dot per PIN digit; shakes with a haptic whenever [shakeTrigger] increases past zero. */
@Composable
fun PinDots(filled: Int, modifier: Modifier = Modifier, shakeTrigger: Int = 0) {
    val offset = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            for (target in TijoriMotion.shakeOffsetsDp) {
                offset.animateTo(target, TijoriMotion.fastSpatial())
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.lg),
        modifier = modifier
            .offset { IntOffset(offset.value.dp.roundToPx(), 0) }
            .semantics { contentDescription = "$filled of ${PinStore.PIN_LENGTH} digits entered" },
    ) {
        repeat(PinStore.PIN_LENGTH) { i -> PinDot(active = i < filled) }
    }
}

@Composable
private fun PinDot(active: Boolean) {
    val color by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = TijoriMotion.effects(),
        label = "pin-dot-color",
    )
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(active) {
        if (active) {
            pulse.animateTo(DotPulseScale, TijoriMotion.fastSpatial())
            pulse.animateTo(1f, TijoriMotion.fastSpatial())
        }
    }
    Box(
        Modifier
            .size(DotSize)
            .graphicsLayer {
                scaleX = pulse.value
                scaleY = pulse.value
            }
            .drawBehind { drawCircle(color) },
    )
}

@Composable
fun Keypad(
    enabled: Boolean,
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xl)) {
                row.forEach { d -> Key("$d", enabled) { onDigit(d) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xl)) {
            Spacer(Modifier.size(KeySize))
            Key("0", enabled) { onDigit(0) }
            Key("⌫", enabled, description = "Delete") { onBackspace() }
        }
    }
}

@Composable
private fun Key(
    label: String,
    enabled: Boolean,
    description: String = label,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) KeyPressedScale else 1f,
        animationSpec = TijoriMotion.fastSpatial(),
        label = "key-press-scale",
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        interactionSource = interactionSource,
        modifier = Modifier
            .size(KeySize)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .semantics { contentDescription = description },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

fun formatWait(seconds: Long): String =
    if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
