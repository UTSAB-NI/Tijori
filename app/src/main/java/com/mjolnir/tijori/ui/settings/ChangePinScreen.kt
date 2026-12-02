package com.mjolnir.tijori.ui.settings

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.PinPad
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.components.formatWait
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.theme.TijoriTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePinScreen(onDone: () -> Unit, viewModel: ChangePinViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val spacing = TijoriTheme.spacing

    // Stable lambdas so the keypad does not recompose when only the digit count changes.
    val onDigit = remember(viewModel) { { digit: Int -> viewModel.onDigit(digit) } }
    val onBackspace = remember(viewModel) { { viewModel.onBackspace() } }

    LaunchedEffect(state.done) {
        if (state.done) {
            Toast.makeText(context, "PIN changed", Toast.LENGTH_SHORT).show()
            onDone()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TijoriTopBar(
                title = { Text("Change PIN") },
                navigationIcon = { BackNavigationIcon(onClick = onDone) },
            )
        },
        // The top bar pads itself for the status bar, so Scaffold's content padding.top already
        // includes it. The scrolling column adds only horizontal + bottom safe-drawing insets
        // (navigation bar, cutout, IME), so no inset is counted twice.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(spacing.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StepTitle(step = state.step)
            Spacer(Modifier.height(spacing.lg))
            PinPad(
                filledCount = state.enteredCount,
                enabled = !state.busy && state.lockoutSeconds == 0L,
                onDigit = onDigit,
                onBackspace = onBackspace,
                errorTick = state.errorTick,
                statusContent = {
                    val info = if (state.lockoutSeconds > 0) {
                        "Too many attempts. Try again in ${formatWait(state.lockoutSeconds)}"
                    } else {
                        state.message
                    }
                    StatusLine(info)
                },
            )
        }
    }
}

/** Moving forward through the steps slides; a mismatch restart (CONFIRM to NEW) fades through. */
@Composable
private fun StepTitle(step: ChangePinStep, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = step,
        modifier = modifier,
        transitionSpec = {
            if (targetState.ordinal > initialState.ordinal) TijoriMotion.forward() else TijoriMotion.fadeThrough()
        },
        label = "change-pin-step",
    ) { target ->
        Text(
            when (target) {
                ChangePinStep.CURRENT -> "Enter your current PIN"
                ChangePinStep.NEW -> "Enter a new 6-digit PIN"
                ChangePinStep.CONFIRM -> "Confirm your new PIN"
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Error or lockout message. The line has a fixed height so the keypad never jumps when a
 * message appears; a changing countdown updates in place and only appear/disappear fades.
 */
@Composable
private fun StatusLine(message: String?, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    Box(
        modifier = modifier
            .padding(vertical = spacing.md)
            .height(spacing.xxl + spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = message,
            transitionSpec = { TijoriMotion.fadeThrough() },
            contentKey = { it != null },
            label = "change-pin-status",
        ) { text ->
            if (text != null) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
