package com.mjolnir.tijori.ui.backup

import android.content.Intent
import android.content.IntentSender
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.data.remote.drive.BackupMeta
import com.mjolnir.tijori.data.remote.drive.DriveAuth
import com.mjolnir.tijori.data.remote.drive.DriveAuthorizer
import com.mjolnir.tijori.data.remote.drive.DriveException
import com.mjolnir.tijori.data.repository.BackupRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.sync.SyncPrefs
import com.mjolnir.tijori.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

enum class BackupPhase { NOT_SET_UP, NEEDS_NEW_PASSPHRASE, NEEDS_EXISTING_PASSPHRASE, READY }

/** Determinate upload/restore progress: [done] of [total] items, described by [label]. */
@Immutable
data class BackupProgress(val label: String, val done: Int, val total: Int)

data class BackupUiState(
    val phase: BackupPhase = BackupPhase.NOT_SET_UP,
    val busy: Boolean = false,
    val progress: BackupProgress? = null,
    val message: String? = null,
    val error: String? = null,
    val totalDocs: Int = 0,
    val syncedDocs: Int = 0,
    val consent: IntentSender? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val authorizer: DriveAuthorizer,
    private val backup: BackupRepository,
    private val entries: EntryRepository,
    private val scheduler: SyncScheduler,
    syncPrefs: SyncPrefs,
) : ViewModel() {

    val sync: StateFlow<SyncPrefs.Status> = syncPrefs.status

    private val _state = MutableStateFlow(
        BackupUiState(phase = if (backup.isSetUp) BackupPhase.READY else BackupPhase.NOT_SET_UP),
    )
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    private var remoteMeta: BackupMeta? = null
    private var pendingAction: (suspend (String) -> Unit)? = null

    init {
        viewModelScope.launch { refreshCounts() }
    }

    /** Counts are files (total vs already uploaded); refreshed at start and after every action. */
    private suspend fun refreshCounts() {
        val total = entries.getAllFileIds().size
        val unsynced = entries.getUnsyncedFiles().size
        _state.update { it.copy(totalDocs = total, syncedDocs = total - unsynced) }
    }

    fun startSetup() = withToken { token ->
        val meta = backup.fetchRemoteMeta(token)
        remoteMeta = meta
        _state.update {
            it.copy(phase = if (meta == null) BackupPhase.NEEDS_NEW_PASSPHRASE else BackupPhase.NEEDS_EXISTING_PASSPHRASE)
        }
    }

    fun cancelPassphrase() = _state.update { it.copy(phase = BackupPhase.NOT_SET_UP, error = null) }

    fun submitNewPassphrase(pass: String, confirm: String) {
        when {
            pass.length < MIN_PASSPHRASE -> fail("Use at least $MIN_PASSPHRASE characters")
            pass != confirm -> fail("Passphrases don't match")
            else -> withToken { token ->
                backup.createBackup(token, pass)
                _state.update { it.copy(phase = BackupPhase.READY, message = "Backup set up") }
                uploadPending(token)
                scheduler.ensurePeriodic()
            }
        }
    }

    fun submitExistingPassphrase(pass: String) = withToken { token ->
        val meta = remoteMeta ?: backup.fetchRemoteMeta(token) ?: error("Backup not found")
        if (backup.unlockExisting(meta, pass)) {
            _state.update { it.copy(phase = BackupPhase.READY, message = "Backup unlocked") }
            // New phone / reinstall: bring the documents back first, then upload anything local.
            restore(token)
            uploadPending(token)
            scheduler.ensurePeriodic()
        } else {
            fail("Wrong passphrase")
        }
    }

    fun backupNow() = withToken { token ->
        backup.syncPendingDeletions(token)
        uploadPending(token)
    }

    fun restoreFromDrive() = withToken { token -> restore(token) }

    private suspend fun restore(token: String) {
        val r = backup.restoreMissing(token) { done, total ->
            _state.update { it.copy(progress = if (total > 0) BackupProgress("Restoring $done of $total…", done, total) else null) }
        }
        _state.update {
            it.copy(
                progress = null,
                message = when {
                    r.failed > 0 -> "${r.restored} restored, ${r.failed} could not be restored"
                    r.restored == 0 -> "Nothing to restore: this phone already has every backed-up document"
                    else -> "${r.restored} document(s) restored"
                },
            )
        }
    }

    private suspend fun uploadPending(token: String) {
        val r = backup.backupAllPending(token) { done, total ->
            _state.update { it.copy(progress = if (total > 0) BackupProgress("Uploading $done of $total…", done, total) else null) }
        }
        _state.update {
            it.copy(
                progress = null,
                message = when {
                    r.failed > 0 -> "${r.uploaded} uploaded, ${r.failed} failed. Try again."
                    r.uploaded == 0 -> "Everything is already backed up"
                    else -> "${r.uploaded} document(s) backed up"
                },
            )
        }
    }

    // ---- authorization plumbing ----

    private fun withToken(action: suspend (String) -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val a = authorizer.authorize()) {
                is DriveAuth.Token -> run(a.accessToken, action)
                is DriveAuth.NeedsConsent -> {
                    pendingAction = action
                    _state.update { it.copy(consent = a.intentSender) }
                }
                is DriveAuth.Failure -> _state.update { it.copy(busy = false, error = a.message) }
            }
        }
    }

    fun consentLaunched() = _state.update { it.copy(consent = null) }

    fun onConsentResult(data: Intent?) {
        val action = pendingAction
        pendingAction = null
        val token = authorizer.tokenFromConsentResult(data)
        if (token == null || action == null) {
            _state.update { it.copy(busy = false, error = "Drive access was not granted") }
        } else {
            viewModelScope.launch { run(token, action) }
        }
    }

    private suspend fun run(token: String, action: suspend (String) -> Unit) {
        try {
            action(token)
        } catch (e: DriveException) {
            fail(
                when (e.code) {
                    401 -> "Google session expired. Please try again."
                    403 -> driveForbiddenMessage(e.reason)
                    else -> "Drive error (${e.code})"
                },
            )
        } catch (e: IOException) {
            fail("Network problem. Check your connection and try again.")
        } catch (e: Exception) {
            fail(e.message ?: "Something went wrong")
        } finally {
            _state.update { it.copy(busy = false) }
            runCatching { refreshCounts() }
        }
    }

    private fun driveForbiddenMessage(reason: String?): String = when (reason) {
        "accessNotConfigured", "SERVICE_DISABLED" ->
            "The Google Drive API is not enabled for this project yet. Enable it in Google Cloud " +
                "(it can take a few minutes to apply), then try again."
        "insufficientPermissions", "PERMISSION_DENIED" ->
            "Drive access for app data was not granted. Sign out, sign in again and allow the " +
                "Drive app-data permission."
        "storageQuotaExceeded", "quotaExceeded" ->
            "Your Google account storage is full, so Drive cannot save the backup. Free up space " +
                "in Google Drive, Photos or Gmail (they share one quota) and try again."
        "rateLimitExceeded", "userRateLimitExceeded" ->
            "Google asked the app to slow down. Wait a minute and try again."
        else -> "Drive denied access (403${reason?.let { ": $it" }.orEmpty()})."
    }

    private fun fail(message: String) = _state.update { it.copy(error = message, busy = false) }

    private companion object {
        const val MIN_PASSPHRASE = 10
    }
}
