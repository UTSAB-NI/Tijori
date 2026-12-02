package com.mjolnir.tijori.ui.settings

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.data.remote.auth.AuthManager
import com.mjolnir.tijori.data.repository.BackupRepository
import com.mjolnir.tijori.domain.model.UserAccount
import com.mjolnir.tijori.security.PinStore
import com.mjolnir.tijori.reminders.NotificationPermission
import com.mjolnir.tijori.reminders.ReminderPrefs
import com.mjolnir.tijori.reminders.ReminderScheduler
import com.mjolnir.tijori.security.SecurityPrefs
import com.mjolnir.tijori.sync.SyncPrefs
import com.mjolnir.tijori.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** How the reminders row presents itself. */
enum class ReminderRowState { Enabled, DisabledByUser, NeedsPermission }

/** Enabled in prefs but notifications blocked is [ReminderRowState.NeedsPermission]; below API 33 permission always counts as granted. */
fun reminderRowState(remindersEnabled: Boolean, notificationsGranted: Boolean): ReminderRowState = when {
    !remindersEnabled -> ReminderRowState.DisabledByUser
    !notificationsGranted -> ReminderRowState.NeedsPermission
    else -> ReminderRowState.Enabled
}

/** What flipping the reminders switch should do. */
enum class ReminderToggleAction { Apply, RequestPermissionFirst }

/** Turning on without notification permission asks for it first; turning off never needs it. */
fun reminderToggleAction(turnOn: Boolean, notificationsGranted: Boolean): ReminderToggleAction =
    if (turnOn && !notificationsGranted) ReminderToggleAction.RequestPermissionFirst else ReminderToggleAction.Apply

/** Everything the settings screen renders, delivered through a single collector. */
@Immutable
data class SettingsUiState(
    val account: UserAccount?,
    val autoBackup: Boolean,
    val wifiOnly: Boolean,
    val backupReady: Boolean,
    val biometric: Boolean,
    val biometricAvailable: Boolean,
    val lockTimeoutMs: Long,
    val blockScreenshots: Boolean,
    val remindersEnabled: Boolean,
    val notificationsGranted: Boolean,
) {
    val reminderRowState: ReminderRowState get() = reminderRowState(remindersEnabled, notificationsGranted)
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authManager: AuthManager,
    private val backup: BackupRepository,
    private val syncPrefs: SyncPrefs,
    private val scheduler: SyncScheduler,
    private val pinStore: PinStore,
    private val securityPrefs: SecurityPrefs,
    private val reminderPrefs: ReminderPrefs,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    private val biometricAvailable: Boolean = BiometricManager.from(context)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    private val _autoBackup = MutableStateFlow(syncPrefs.autoBackupEnabled)
    private val _wifiOnly = MutableStateFlow(syncPrefs.wifiOnly)
    private val _biometric = MutableStateFlow(pinStore.biometricEnabled)

    // Backup setup happens on the Account screen, so this is re-read on every resume of this screen.
    private val _backupReady = MutableStateFlow(backup.isSetUp)

    // The notification permission is changed outside the app, so it is re-read on every resume.
    private val _notificationsGranted = MutableStateFlow(NotificationPermission.isGranted(context))

    val uiState: StateFlow<SettingsUiState> = combine(
        authManager.account,
        _autoBackup,
        _wifiOnly,
        _backupReady,
        _biometric,
    ) { account, autoBackup, wifiOnly, backupReady, biometric ->
        SettingsUiState(
            account = account,
            autoBackup = autoBackup,
            wifiOnly = wifiOnly,
            backupReady = backupReady,
            biometric = biometric,
            biometricAvailable = biometricAvailable,
            lockTimeoutMs = securityPrefs.lockTimeoutMs.value,
            blockScreenshots = securityPrefs.blockScreenshots.value,
            remindersEnabled = reminderPrefs.enabled.value,
            notificationsGranted = _notificationsGranted.value,
        )
    }.combine(securityPrefs.lockTimeoutMs) { state, timeout -> state.copy(lockTimeoutMs = timeout) }
        .combine(securityPrefs.blockScreenshots) { state, block -> state.copy(blockScreenshots = block) }
        .combine(reminderPrefs.enabled) { state, enabled -> state.copy(remindersEnabled = enabled) }
        .combine(_notificationsGranted) { state, granted -> state.copy(notificationsGranted = granted) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialState())

    private fun initialState() = SettingsUiState(
        account = authManager.account.value,
        autoBackup = _autoBackup.value,
        wifiOnly = _wifiOnly.value,
        backupReady = _backupReady.value,
        biometric = _biometric.value,
        biometricAvailable = biometricAvailable,
        lockTimeoutMs = securityPrefs.lockTimeoutMs.value,
        blockScreenshots = securityPrefs.blockScreenshots.value,
        remindersEnabled = reminderPrefs.enabled.value,
        notificationsGranted = _notificationsGranted.value,
    )

    fun refreshNotificationsGranted() {
        _notificationsGranted.value = NotificationPermission.isGranted(context)
    }

    fun setRemindersEnabled(enabled: Boolean) {
        reminderPrefs.setEnabled(enabled)
        reminderScheduler.reschedule() // enqueues the daily check, or cancels it when off
    }

    fun refreshBackupReady() {
        _backupReady.value = backup.isSetUp
    }

    val versionName: String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?"

    fun setAutoBackup(enabled: Boolean) {
        syncPrefs.autoBackupEnabled = enabled
        _autoBackup.value = enabled
        scheduler.ensurePeriodic()          // starts or cancels the daily job
        if (enabled) scheduler.requestSync() // catch up on anything pending right away
    }

    fun setWifiOnly(enabled: Boolean) {
        syncPrefs.wifiOnly = enabled
        _wifiOnly.value = enabled
        scheduler.ensurePeriodic()          // re-registers the daily job with the new constraint
    }

    fun setBiometric(enabled: Boolean) {
        pinStore.biometricEnabled = enabled
        _biometric.value = enabled
    }

    fun setLockTimeout(ms: Long) = securityPrefs.setLockTimeout(ms)
    fun setBlockScreenshots(block: Boolean) = securityPrefs.setBlockScreenshots(block)
}
