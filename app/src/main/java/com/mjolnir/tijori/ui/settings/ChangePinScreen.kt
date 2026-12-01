package com.mjolnir.tijori.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.lock.Keypad
import com.mjolnir.tijori.ui.lock.PinDots
import com.mjolnir.tijori.ui.lock.formatWait

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePinScreen(onDone: () -> Unit, viewModel: ChangePinViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.done) {
        if (state.done) {
            Toast.makeText(context, "PIN changed", Toast.LENGTH_SHORT).show()
            onDone()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Change PIN") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                when (state.step) {
                    ChangePinStep.CURRENT -> "Enter your current PIN"
                    ChangePinStep.NEW -> "Enter a new 6-digit PIN"
                    ChangePinStep.CONFIRM -> "Confirm your new PIN"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(16.dp))
            PinDots(filled = state.enteredCount)
            Spacer(Modifier.height(12.dp))
            val error = state.lockoutSeconds > 0 || state.message != null
            Text(
                if (state.lockoutSeconds > 0) "Too many attempts. Try again in ${formatWait(state.lockoutSeconds)}" else state.message ?: " ",
                style = MaterialTheme.typography.bodyMedium,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.height(40.dp),
            )
            Spacer(Modifier.height(12.dp))
            Keypad(
                enabled = !state.busy && state.lockoutSeconds == 0L,
                onDigit = viewModel::onDigit,
                onBackspace = viewModel::onBackspace,
            )
        }
    }
}
