package com.mjolnir.tijori.ui.lock

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.security.PinStore

@Composable
fun LockScreen(viewModel: LockViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    var showForgotDialog by remember { mutableStateOf(false) }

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
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("तिजोरी", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(24.dp))
            Text(
                when (state.mode) {
                    LockMode.SETUP_NEW -> "Create a 6-digit PIN"
                    LockMode.SETUP_CONFIRM -> "Confirm your PIN"
                    LockMode.ENTER -> "Enter your PIN"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(16.dp))
            PinDots(filled = state.enteredCount, shakeTrigger = state.errorTick)
            Spacer(Modifier.height(12.dp))

            // Reserve the line so the keypad doesn't jump when a message appears.
            val info = when {
                state.lockoutSeconds > 0 -> "Too many attempts. Try again in ${formatWait(state.lockoutSeconds)}"
                else -> state.message ?: " "
            }
            Text(
                info,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.message != null || state.lockoutSeconds > 0) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.height(40.dp),
            )
            Spacer(Modifier.height(12.dp))

            Keypad(
                enabled = !state.busy && state.lockoutSeconds == 0L,
                onDigit = viewModel::onDigit,
                onBackspace = viewModel::onBackspace,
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

@Composable
internal fun PinDots(filled: Int, shakeTrigger: Int = 0) {
    val offset = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            // wiggle left-right, settling back to centre
            for (target in listOf(-14f, 14f, -10f, 10f, -5f, 0f)) {
                offset.animateTo(target, tween(45))
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .offset { IntOffset(offset.value.dp.roundToPx(), 0) }
            .semantics { contentDescription = "$filled of ${PinStore.PIN_LENGTH} digits entered" },
    ) {
        repeat(PinStore.PIN_LENGTH) { i ->
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(
                        if (i < filled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
            )
        }
    }
}

@Composable
internal fun Keypad(enabled: Boolean, onDigit: (Int) -> Unit, onBackspace: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { d -> Key("$d", enabled) { onDigit(d) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Spacer(Modifier.size(KEY_SIZE))
            Key("0", enabled) { onDigit(0) }
            Key("⌫", enabled, description = "Delete") { onBackspace() }
        }
    }
}

private val KEY_SIZE = 76.dp

@Composable
private fun Key(label: String, enabled: Boolean, description: String = label, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(KEY_SIZE)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.headlineSmall)
    }
}

internal fun formatWait(seconds: Long): String =
    if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"

/** There is deliberately no PIN recovery: the only way back in is to erase this phone's copy. */
@Composable
private fun ForgotPinDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Erase and start over?") },
        text = {
            Text(
                "There is no way to recover a forgotten PIN. You can erase Tijori on this phone " +
                    "(all documents stored here are deleted) and set it up again.\n\n" +
                    "Documents you backed up to Google Drive stay there, and you can restore them " +
                    "with your backup passphrase.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Erase everything", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
