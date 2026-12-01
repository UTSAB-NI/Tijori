package com.mjolnir.tijori.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.security.SecurityPrefs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onAccountClick: () -> Unit,
    onChangePinClick: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    val autoBackup by viewModel.autoBackup.collectAsStateWithLifecycle()
    val wifiOnly by viewModel.wifiOnly.collectAsStateWithLifecycle()
    val biometric by viewModel.biometric.collectAsStateWithLifecycle()
    val timeout by viewModel.lockTimeoutMs.collectAsStateWithLifecycle()
    val blockShots by viewModel.blockScreenshots.collectAsStateWithLifecycle()
    var showTimeoutDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {

            Header("Account")
            ListItem(
                headlineContent = { Text(account?.displayName ?: account?.email ?: "Not signed in") },
                supportingContent = {
                    Text(if (account != null) "${account?.email} · manage backup" else "Sign in with Google to enable backup")
                },
                modifier = Modifier.clickable(onClick = onAccountClick),
            )

            HorizontalDivider()
            Header("Backup")
            val canAuto = viewModel.backupReady
            SwitchRow(
                title = "Automatic backup",
                subtitle = if (canAuto) "Back up new documents in the background" else "Set up encrypted backup in Account first",
                checked = autoBackup && canAuto,
                enabled = canAuto,
                onChange = viewModel::setAutoBackup,
            )
            SwitchRow(
                title = "Wi-Fi only",
                subtitle = "Don't use mobile data for backups",
                checked = wifiOnly,
                enabled = canAuto && autoBackup,
                onChange = viewModel::setWifiOnly,
            )

            HorizontalDivider()
            Header("Security")
            ListItem(
                headlineContent = { Text("Change PIN") },
                modifier = Modifier.clickable(onClick = onChangePinClick),
            )
            SwitchRow(
                title = "Fingerprint unlock",
                subtitle = if (viewModel.biometricAvailable) "Use a fingerprint instead of typing the PIN"
                else "No strong biometric enrolled on this phone",
                checked = biometric && viewModel.biometricAvailable,
                enabled = viewModel.biometricAvailable,
                onChange = viewModel::setBiometric,
            )
            ListItem(
                headlineContent = { Text("Auto-lock") },
                supportingContent = {
                    Text("After " + (SecurityPrefs.TIMEOUT_OPTIONS.firstOrNull { it.first == timeout }?.second ?: "${timeout / 1000} seconds") + " in the background")
                },
                modifier = Modifier.clickable { showTimeoutDialog = true },
            )
            SwitchRow(
                title = "Block screenshots",
                subtitle = "Also hides the app in the recent-apps view",
                checked = blockShots,
                onChange = viewModel::setBlockScreenshots,
            )

            HorizontalDivider()
            Header("About")
            ListItem(headlineContent = { Text("Tijori") }, supportingContent = { Text("Version ${viewModel.versionName}") })
            ListItem(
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setLockTimeout(ms); showTimeoutDialog = false },
                        ) {
                            RadioButton(selected = ms == timeout, onClick = { viewModel.setLockTimeout(ms); showTimeoutDialog = false })
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTimeoutDialog = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
    )
}
