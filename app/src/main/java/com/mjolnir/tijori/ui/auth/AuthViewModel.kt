package com.mjolnir.tijori.ui.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.data.remote.auth.AuthManager
import com.mjolnir.tijori.data.remote.auth.SignInResult
import com.mjolnir.tijori.data.repository.BackupRepository
import com.mjolnir.tijori.domain.model.UserAccount
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authManager: AuthManager,
    private val backupRepository: BackupRepository,
) : ViewModel() {

    val account: StateFlow<UserAccount?> = authManager.account
    val isConfigured: Boolean = authManager.isConfigured

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        // The first-run prompt is shown once ever, whatever the user decides.
        authManager.introSeen = true
    }

    fun signIn(activityContext: Context) {
        if (_state.value.isLoading) return
        _state.update { AuthUiState(isLoading = true) }
        viewModelScope.launch {
            when (val r = authManager.signIn(activityContext)) {
                is SignInResult.Success -> _state.update { AuthUiState() }
                SignInResult.Cancelled -> _state.update {
                    AuthUiState(
                        error = "Sign-in was cancelled or closed without choosing an account. " +
                            "If you did not cancel, the app's Google setup may be incomplete.",
                    )
                }
                is SignInResult.Failure -> _state.update { AuthUiState(error = r.message) }
            }
        }
    }

    fun signOut(activityContext: Context) {
        viewModelScope.launch {
            // Backup belongs to the Google account: forget its key and Drive links on this device.
            backupRepository.disconnect()
            authManager.signOut(activityContext)
        }
    }
}
