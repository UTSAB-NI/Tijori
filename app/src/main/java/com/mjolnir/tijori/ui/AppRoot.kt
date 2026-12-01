package com.mjolnir.tijori.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.security.LockState
import com.mjolnir.tijori.ui.lock.LockScreen
import com.mjolnir.tijori.ui.navigation.TijoriNavHost

/**
 * The gate. The real app is only composed while UNLOCKED. When the app locks, TijoriNavHost
 * leaves the composition, which clears its back stack and ViewModels (and so wipes decrypted
 * in-memory content). Unlocking always lands on Home.
 *
 * Unlocking cross-fades; LOCKING is instant on purpose, so document content never lingers
 * on screen while it fades out.
 */
@Composable
fun AppRoot(viewModel: AppViewModel = hiltViewModel()) {
    val lock by viewModel.lockState.collectAsStateWithLifecycle()

    AnimatedContent(
        targetState = lock == LockState.UNLOCKED,
        transitionSpec = {
            if (targetState) fadeIn() togetherWith fadeOut()
            else ContentTransform(EnterTransition.None, ExitTransition.None)
        },
        label = "lock-gate",
    ) { unlocked ->
        if (unlocked) {
            // Evaluated once per unlock (the remember is dropped whenever the app locks).
            val showIntro = remember { viewModel.shouldShowAuthIntro() }
            TijoriNavHost(showAuthIntro = showIntro)
        } else {
            LockScreen()
        }
    }
}
