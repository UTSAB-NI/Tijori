package com.mjolnir.tijori.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.backup.BackupSection
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.theme.TijoriTheme

private val AvatarSize = 48.dp

/**
 * Account screen. Shown once after first setup (with "Skip"), and reachable later from Home.
 * Step 11 folds this into Settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    onClose: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val context = LocalContext.current // the Activity: required by Credential Manager

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TijoriTopBar(
                title = { Text("Account") },
                navigationIcon = { BackNavigationIcon(onClose) },
            )
        },
        // The scrolling column applies the horizontal/bottom insets itself, so they are not counted twice.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .padding(TijoriTheme.spacing.xl),
        ) {
            // Keyed by presence of the account: a changed account stays in the signed-in content.
            AnimatedContent(
                targetState = account,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = {
                    TijoriMotion.fadeThrough().using(SizeTransform(clip = false) { _, _ -> TijoriMotion.spatial() })
                },
                contentKey = { it != null },
                label = "accountState",
            ) { acc ->
                if (acc == null) {
                    SignedOutContent(
                        isConfigured = viewModel.isConfigured,
                        isLoading = state.isLoading,
                        error = state.error,
                        onSignIn = { viewModel.signIn(context) },
                        onSkip = onClose,
                    )
                } else {
                    SignedInContent(
                        displayName = acc.displayName,
                        email = acc.email,
                        onDone = onClose,
                        onSignOut = { viewModel.signOut(context) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SignedOutContent(
    isConfigured: Boolean,
    isLoading: Boolean,
    error: String?,
    onSignIn: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Back up your documents", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Sign in with Google to keep an encrypted backup in your own private Drive " +
                "app folder. This is optional: Tijori works fully offline without it.",
            modifier = Modifier.padding(top = spacing.md),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!isConfigured) {
            Text(
                "Google Sign-In isn't configured in this build (GOOGLE_WEB_CLIENT_ID is missing).",
                modifier = Modifier.padding(top = spacing.xl),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Button(
            onClick = onSignIn,
            enabled = isConfigured && !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (isConfigured) spacing.xl else spacing.lg),
        ) {
            if (isLoading) CircularProgressIndicator(modifier = Modifier.padding(spacing.xs))
            else Text("Sign in with Google")
        }
        error?.let {
            Text(
                it,
                modifier = Modifier.padding(top = spacing.md),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        TextButton(onClick = onSkip) { Text("Skip for now") }
    }
}

@Composable
private fun SignedInContent(
    displayName: String?,
    email: String,
    onDone: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xl),
    ) {
        AccountHeader(displayName = displayName, email = email)
        BackupSection()
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
        }
    }
}

@Composable
private fun AccountHeader(displayName: String?, email: String, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            val initial = (displayName?.takeIf { it.isNotBlank() } ?: email).firstOrNull()?.uppercase().orEmpty()
            Box(
                modifier = Modifier
                    .size(AvatarSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initial,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Signed in", style = MaterialTheme.typography.labelLarge)
                displayName?.let { Text(it, style = MaterialTheme.typography.headlineSmall) }
                Text(email, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
