package com.mjolnir.tijori.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.reminders.rememberNotificationPermissionRequester
import com.mjolnir.tijori.security.SecurityPrefs
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.SettingsRow
import com.mjolnir.tijori.ui.components.SettingsSectionHeader
import com.mjolnir.tijori.ui.components.SwitchSettingsRow
import com.mjolnir.tijori.ui.components.TijoriTopBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onAccountClick: () -> Unit,
    onChangePinClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCategoriesClick: () -> Unit = {},
    onPeopleClick: () -> Unit = {},
    onFoldersClick: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showTimeoutDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val permissionRequester = rememberNotificationPermissionRequester()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    // Backup is set up on the Account screen; re-read it each time this screen comes back.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshBackupReady()
        viewModel.refreshNotificationsGranted()
        onPauseOrDispose { }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TijoriTopBar(
                title = { Text("Settings") },
                navigationIcon = { BackNavigationIcon(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        // The scrolling column applies the horizontal/bottom insets itself, so they are not counted twice.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                ),
        ) {
            val account = state.account
            SettingsSectionHeader("Organize")
            SettingsRow(headlineContent = { Text("Categories") }, onClick = onCategoriesClick)
            SettingsRow(headlineContent = { Text("People") }, onClick = onPeopleClick)
            SettingsRow(headlineContent = { Text("Folders") }, onClick = onFoldersClick)

            HorizontalDivider()
            AppearanceSection()

            HorizontalDivider()
            SettingsSectionHeader("Account")
            SettingsRow(
                headlineContent = { Text(account?.displayName ?: account?.email ?: "Not signed in") },
                onClick = onAccountClick,
                supportingContent = {
                    Text(if (account != null) "${account.email} · manage backup" else "Sign in with Google to enable backup")
                },
            )

            HorizontalDivider()
            SettingsSectionHeader("Backup")
            val canAuto = state.backupReady
            SwitchSettingsRow(
                title = "Automatic backup",
                subtitle = if (canAuto) "Back up new documents in the background" else "Set up encrypted backup in Account first",
                checked = state.autoBackup && canAuto,
                onCheckedChange = viewModel::setAutoBackup,
                enabled = canAuto,
            )
            SwitchSettingsRow(
                title = "Wi-Fi only",
                subtitle = "Don't use mobile data for backups",
                checked = state.wifiOnly,
                onCheckedChange = viewModel::setWifiOnly,
                enabled = canAuto && state.autoBackup,
            )

            HorizontalDivider()
            SettingsSectionHeader("Reminders")
            SwitchSettingsRow(
                title = "Expiry reminders",
                subtitle = "Get a notification 30 days, 7 days and on the day an entry expires",
                checked = state.remindersEnabled,
                onCheckedChange = { turnOn ->
                    when (reminderToggleAction(turnOn, state.notificationsGranted)) {
                        ReminderToggleAction.Apply -> viewModel.setRemindersEnabled(turnOn)
                        ReminderToggleAction.RequestPermissionFirst -> permissionRequester.request {
                            viewModel.setRemindersEnabled(true)
                            viewModel.refreshNotificationsGranted()
                        }
                    }
                },
            )
            if (state.reminderRowState == ReminderRowState.NeedsPermission) {
                SettingsRow(
                    headlineContent = { Text("Notifications are blocked") },
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    supportingContent = { Text("Allow notifications for Tijori in system settings to receive reminders") },
                )
            }

            HorizontalDivider()
            SettingsSectionHeader("Security")
            SettingsRow(
                headlineContent = { Text("Change PIN") },
                onClick = onChangePinClick,
            )
            SwitchSettingsRow(
                title = "Fingerprint unlock",
                subtitle = if (state.biometricAvailable) "Use a fingerprint instead of typing the PIN"
                else "No strong biometric enrolled on this phone",
                checked = state.biometric && state.biometricAvailable,
                onCheckedChange = viewModel::setBiometric,
                enabled = state.biometricAvailable,
            )
            val timeout = state.lockTimeoutMs
            SettingsRow(
                headlineContent = { Text("Auto-lock") },
                onClick = { showTimeoutDialog = true },
                supportingContent = {
                    Text("After " + (SecurityPrefs.TIMEOUT_OPTIONS.firstOrNull { it.first == timeout }?.second ?: "${timeout / 1000} seconds") + " in the background")
                },
            )
            SwitchSettingsRow(
                title = "Block screenshots",
                subtitle = "Also hides the app in the recent-apps view",
                checked = state.blockScreenshots,
                onCheckedChange = viewModel::setBlockScreenshots,
            )

            HorizontalDivider()
            SettingsSectionHeader("About")
            SettingsRow(
                headlineContent = { Text("Tijori") },
                supportingContent = { Text("Version ${viewModel.versionName}") },
            )
            SettingsRow(
                headlineContent = { Text("How your documents are protected") },
                supportingContent = {
                    Text(
                        "Files are encrypted on this phone (AES-256-GCM) with a key held in the Android " +
                            "Keystore. Backups are encrypted again with your own passphrase before they " +
                            "reach Google Drive, so only you can read them.",
                    )
                },
            )
        }
    }

    if (showTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            title = { Text("Auto-lock") },
            text = {
                Column {
                    SecurityPrefs.TIMEOUT_OPTIONS.forEach { (ms, label) ->
                        val select = { viewModel.setLockTimeout(ms); showTimeoutDialog = false }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = ms == state.lockTimeoutMs, onClick = select, role = Role.RadioButton),
                        ) {
                            RadioButton(selected = ms == state.lockTimeoutMs, onClick = null)
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTimeoutDialog = false }) { Text("Close") } },
        )
    }
}
