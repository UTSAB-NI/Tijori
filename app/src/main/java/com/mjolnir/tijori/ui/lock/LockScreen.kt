package com.mjolnir.tijori.ui.lock

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.ConfirmDialog
import com.mjolnir.tijori.ui.components.DialogTone
import com.mjolnir.tijori.ui.components.PinPad
import com.mjolnir.tijori.ui.components.formatWait
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.theme.TijoriTheme

@Composable
fun LockScreen(viewModel: LockViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    var showForgotDialog by remember { mutableStateOf(false) }
    val spacing = TijoriTheme.spacing

    // Stable lambdas so the keypad does not recompose when only the digit count changes.
    val onDigit = remember(viewModel) { { digit: Int -> viewModel.onDigit(digit) } }
    val onBackspace = remember(viewModel) { { viewModel.onBackspace() } }

    // Offer fingerprint immediately when the lock screen appears.
    LaunchedEffect(state.biometricAvailable, state.mode) {
        if (state.mode == LockMode.ENTER && state.biometricAvailable && activity != null) {
            showBiometricPrompt(activity, viewModel::onBiometricSuccess)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(spacing.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("तिजोरी", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(spacing.xl))
            AnimatedContent(
                targetState = state.mode,
                transitionSpec = { TijoriMotion.fadeThrough() },
                label = "lock-prompt",
            ) { mode ->
                Text(
                    when (mode) {
                        LockMode.SETUP_NEW -> "Create a 6-digit PIN"
                        LockMode.SETUP_CONFIRM -> "Confirm your PIN"
                        LockMode.ENTER -> "Enter your PIN"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(spacing.lg))

            PinPad(
                filledCount = state.enteredCount,
                enabled = !state.busy && state.lockoutSeconds == 0L,
                onDigit = onDigit,
                onBackspace = onBackspace,
                errorTick = state.errorTick,
                statusContent = {
                    val info = when {
                        state.lockoutSeconds > 0 ->
                            "Too many attempts. Try again in ${formatWait(state.lockoutSeconds)}"
                        else -> state.message
                    }
                    StatusLine(info)
                },
            )

            if (state.biometricAvailable && activity != null && state.mode == LockMode.ENTER) {
                TextButton(onClick = { showBiometricPrompt(activity, viewModel::onBiometricSuccess) }) {
                    Text("Use fingerprint")
                }
            }
            if (state.mode == LockMode.ENTER) {
                TextButton(onClick = { showForgotDialog = true }) { Text("Forgot PIN?") }
            }
        }
    }

    if (showForgotDialog) {
        ForgotPinDialog(
            onConfirm = {
                // Wipes ALL app data (database, vault, prefs, keys) and restarts the process.
                (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
            },
            onDismiss = { showForgotDialog = false },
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
            label = "lock-status",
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

/** There is deliberately no PIN recovery: the only way back in is to erase this phone's copy. */
@Composable
private fun ForgotPinDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = "Erase and start over?",
        text = {
            Text(
                "There is no way to recover a forgotten PIN. You can erase Tijori on this phone " +
                    "(all documents stored here are deleted) and set it up again.\n\n" +
                    "Documents you backed up to Google Drive stay there, and you can restore them " +
                    "with your backup passphrase.",
            )
        },
        confirmLabel = "Erase everything",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        tone = DialogTone.Destructive,
    )
}
