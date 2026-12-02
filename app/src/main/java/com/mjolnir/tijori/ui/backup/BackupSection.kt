package com.mjolnir.tijori.ui.backup

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.theme.TijoriTheme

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

    BackupPanel(
        phase = state.phase,
        busy = state.busy,
        documents = state.documents,
        syncedFiles = state.syncedFiles,
        totalFiles = state.totalFiles,
        lastSyncMillis = sync.lastSyncMillis,
        syncError = sync.error,
        progress = state.progress,
        message = state.message,
        // While a passphrase is being asked for, the dialog shows the error instead.
        error = state.error?.takeIf { state.phase == BackupPhase.NOT_SET_UP || state.phase == BackupPhase.READY },
        onStartSetup = viewModel::startSetup,
        onBackupNow = viewModel::backupNow,
        onRestore = viewModel::restoreFromDrive,
    )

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

/**
 * The backup card. Receives only primitive fields and callbacks, so it can be skipped when an
 * unrelated field of the ViewModel state changes.
 */
@Composable
private fun BackupPanel(
    phase: BackupPhase,
    busy: Boolean,
    documents: Int,
    syncedFiles: Int,
    totalFiles: Int,
    lastSyncMillis: Long?,
    syncError: String?,
    progress: BackupProgress?,
    message: String?,
    error: String?,
    onStartSetup: () -> Unit,
    onBackupNow: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(spacing.lg)) {
            Text("Encrypted backup", style = MaterialTheme.typography.titleMedium)

            // The whole set-up flow (not set up / asking for a passphrase) is one visual group.
            AnimatedContent(
                targetState = phase,
                modifier = Modifier.padding(top = spacing.sm),
                transitionSpec = {
                    TijoriMotion.fadeThrough().using(SizeTransform(clip = false) { _, _ -> TijoriMotion.spatial() })
                },
                contentKey = { it == BackupPhase.READY },
                label = "backupPhase",
            ) { targetPhase ->
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    if (targetPhase == BackupPhase.READY) {
                        Text(BackupText.status(documents, syncedFiles, totalFiles))
                        lastSyncMillis?.let {
                            Text(
                                "Auto-backup is on · last synced " + DateUtils.getRelativeTimeSpanString(
                                    it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        syncError?.let {
                            Text(
                                "Needs attention: $it",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Button(onClick = onBackupNow, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text("Back up now")
                        }
                        OutlinedButton(onClick = onRestore, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text("Restore from Drive")
                        }
                    } else {
                        Text(
                            "Documents are encrypted on this phone with a passphrase only you know, " +
                                "then stored in a hidden folder in your Google Drive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onStartSetup, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text("Set up encrypted backup")
                        }
                    }
                }
            }

            // Spacing lives inside each animated item so the gap animates with it.
            AnimatedVisibility(
                visible = busy,
                enter = fadeIn(TijoriMotion.effects()) + expandVertically(TijoriMotion.spatial()),
                exit = fadeOut(TijoriMotion.effects()) + shrinkVertically(TijoriMotion.spatial()),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                CircularProgressIndicator(Modifier.padding(top = spacing.sm))
            }
            AnimatedNote(progress) { ProgressRow(it, Modifier.padding(top = spacing.sm)) }
            AnimatedNote(message) {
                Text(
                    it,
                    modifier = Modifier.padding(top = spacing.sm),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            AnimatedNote(error) {
                Text(
                    it,
                    modifier = Modifier.fillMaxWidth().padding(top = spacing.sm),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Appears and disappears as [value] becomes non-null / null. The content lambda renders from its
 * own target, so the last value stays on screen while it exits (no remembered copy needed).
 */
@Composable
private fun <T : Any> AnimatedNote(
    value: T?,
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = value,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = {
            (fadeIn(TijoriMotion.effects()) + expandVertically(TijoriMotion.spatial())) togetherWith
                (fadeOut(TijoriMotion.effects()) + shrinkVertically(TijoriMotion.spatial()))
        },
        contentKey = { it != null },
        label = "backupNote",
    ) { target ->
        if (target != null) content(target) else Box(Modifier)
    }
}

@Composable
private fun ProgressRow(progress: BackupProgress, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(
        targetValue = if (progress.total > 0) progress.done.toFloat() / progress.total else 0f,
        animationSpec = TijoriMotion.effects(),
        label = "backupProgress",
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.xs)) {
        Text(progress.label, style = MaterialTheme.typography.bodySmall)
        // Read inside the lambda: the animation invalidates only the indicator's draw, not this row.
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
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
            // The dialog window already resizes for the keyboard (Compose dialogs use adjustResize and
            // fit system windows), so no imePadding() here; scrolling keeps both fields reachable.
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.md),
            ) {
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
