package com.mjolnir.tijori.ui.settings

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.lifecycle.ViewModel
import com.mjolnir.tijori.data.remote.auth.AuthManager
import com.mjolnir.tijori.data.repository.BackupRepository
import com.mjolnir.tijori.domain.model.UserAccount
import com.mjolnir.tijori.security.PinStore
import com.mjolnir.tijori.security.SecurityPrefs
import com.mjolnir.tijori.sync.SyncPrefs
import com.mjolnir.tijori.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    authManager: AuthManager,
    private val backup: BackupRepository,
    private val syncPrefs: SyncPrefs,
    private val scheduler: SyncScheduler,
    private val pinStore: PinStore,
    private val securityPrefs: SecurityPrefs,
) : ViewModel() {

    val account: StateFlow<UserAccount?> = authManager.account
    val lockTimeoutMs: StateFlow<Long> = securityPrefs.lockTimeoutMs
    val blockScreenshots: StateFlow<Boolean> = securityPrefs.blockScreenshots

    val backupReady: Boolean get() = backup.isSetUp
    val biometricAvailable: Boolean = BiometricManager.from(context)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    private val _autoBackup = MutableStateFlow(syncPrefs.autoBackupEnabled)
    val autoBackup: StateFlow<Boolean> = _autoBackup.asStateFlow()

    private val _wifiOnly = MutableStateFlow(syncPrefs.wifiOnly)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    private val _biometric = MutableStateFlow(pinStore.biometricEnabled)
    val biometric: StateFlow<Boolean> = _biometric.asStateFlow()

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
