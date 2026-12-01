package com.mjolnir.tijori.ui

import androidx.lifecycle.ViewModel
import com.mjolnir.tijori.data.remote.auth.AuthManager
import com.mjolnir.tijori.security.AppLockManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    appLock: AppLockManager,
    private val authManager: AuthManager,
) : ViewModel() {
    val lockState = appLock.state

    /** True only until the sign-in intro has been shown once. */
    fun shouldShowAuthIntro(): Boolean = !authManager.introSeen
}
