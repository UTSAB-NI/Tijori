package com.mjolnir.tijori.ui.backup

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Backup controls. Lives on the Account screen for now; Step 11 moves it into Settings. */
@Composable
fun BackupSection(viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sync by viewModel.sync.collectAsStateWithLifecycle()

    // Google's one-time consent screen for the Drive app-data scope.
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsentResult(it.data)
    }
    LaunchedEffect(state.consent) {
        state.consent?.let {
            consentLauncher.launch(IntentSenderRequest.Builder(it).build())
            viewModel.consentLaunched()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Encrypted backup", style = MaterialTheme.typography.titleMedium)

        when (state.phase) {
            BackupPhase.NOT_SET_UP, BackupPhase.NEEDS_NEW_PASSPHRASE, BackupPhase.NEEDS_EXISTING_PASSPHRASE -> {
                Text(
                    "Documents are encrypted on this phone with a passphrase only you know, " +
                        "then stored in a hidden folder in your Google Drive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = viewModel::startSetup, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Set up encrypted backup")
                }
            }
            BackupPhase.READY -> {
                Text("${state.syncedDocs} of ${state.totalDocs} documents backed up")
                sync.lastSyncMillis?.let {
                    Text(
                        "Auto-backup is on · last synced " + DateUtils.getRelativeTimeSpanString(
                            it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                sync.error?.let {
                    Text("Needs attention: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = viewModel::backupNow, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Back up now")
                }
                OutlinedButton(onClick = viewModel::restoreFromDrive, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Restore from Drive")
                }
            }
        }

        if (state.busy) CircularProgressIndicator()
        state.progress?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        state.error?.let {
            if (state.phase == BackupPhase.NOT_SET_UP || state.phase == BackupPhase.READY) {
                Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
        }
    }

    if (state.phase == BackupPhase.NEEDS_NEW_PASSPHRASE || state.phase == BackupPhase.NEEDS_EXISTING_PASSPHRASE) {
        PassphraseDialog(
            creating = state.phase == BackupPhase.NEEDS_NEW_PASSPHRASE,
            busy = state.busy,
            error = state.error,
            onSubmit = { p, c ->
                if (state.phase == BackupPhase.NEEDS_NEW_PASSPHRASE) viewModel.submitNewPassphrase(p, c)
                else viewModel.submitExistingPassphrase(p)
            },
            onCancel = viewModel::cancelPassphrase,
        )
    }
}

@Composable
private fun PassphraseDialog(
    creating: Boolean,
    busy: Boolean,
    error: String?,
    onSubmit: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    // Held only in memory; never saved to instance state.
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text(if (creating) "Create backup passphrase" else "Enter your backup passphrase") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (creating) {
                        "This passphrase encrypts your backup. If you forget it, your backup CANNOT " +
                            "be recovered, not by us and not by Google. Write it down somewhere safe."
                    } else {
                        "A Tijori backup already exists in this Google account. Enter the passphrase you chose when you created it."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it }, label = { Text("Passphrase") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = keyboard, modifier = Modifier.fillMaxWidth(),
                )
                if (creating) {
                    OutlinedTextField(
                        value = confirm, onValueChange = { confirm = it }, label = { Text("Confirm passphrase") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = keyboard, modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (busy) CircularProgressIndicator()
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(pass, confirm) }, enabled = !busy && pass.isNotEmpty()) {
                Text(if (creating) "Create backup" else "Unlock")
            }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") } },
    )
}
