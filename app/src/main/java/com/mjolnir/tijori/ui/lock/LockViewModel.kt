package com.mjolnir.tijori.ui.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.security.AppLockManager
import com.mjolnir.tijori.security.LockState
import com.mjolnir.tijori.security.PinResult
import com.mjolnir.tijori.security.PinStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class LockMode { SETUP_NEW, SETUP_CONFIRM, ENTER }

data class LockUiState(
    val mode: LockMode = LockMode.ENTER,
    val enteredCount: Int = 0,
    val message: String? = null,
    val lockoutSeconds: Long = 0,
    val biometricAvailable: Boolean = false,
    val busy: Boolean = false,
    /** Incremented on every wrong PIN so the UI can shake + vibrate (a plain Boolean wouldn't re-trigger). */
    val errorTick: Int = 0,
)

@HiltViewModel
class LockViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pinStore: PinStore,
    private val appLock: AppLockManager,
) : ViewModel() {

    private val _state = MutableStateFlow(LockUiState())
    val state: StateFlow<LockUiState> = _state.asStateFlow()

    // The digits live only here, never in UI state, never logged.
    private val pin = StringBuilder()
    private var firstPin: String? = null
    private var lockoutJob: Job? = null

    init {
        reset()
        // This ViewModel outlives the lock screen, so when the app unlocks, reset it,
        // so the NEXT lock starts clean (empty dots, correct mode).
        viewModelScope.launch {
            appLock.state.collect { if (it == LockState.UNLOCKED) reset() }
        }
    }

    private fun reset() {
        pin.clear()
        firstPin = null
        lockoutJob?.cancel()
        _state.value = LockUiState(
            mode = if (pinStore.hasPin()) LockMode.ENTER else LockMode.SETUP_NEW,
            biometricAvailable = pinStore.hasPin() && pinStore.biometricEnabled && canUseBiometric(),
        )
        if (pinStore.lockoutRemainingMs() > 0) startLockoutTicker()
    }

    private fun canUseBiometric() =
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun onDigit(d: Int) {
        val s = _state.value
        if (s.busy || s.lockoutSeconds > 0 || pin.length >= PinStore.PIN_LENGTH) return
        pin.append(d)
        _state.update { it.copy(enteredCount = pin.length, message = null) }
        if (pin.length == PinStore.PIN_LENGTH) submit()
    }

    fun onBackspace() {
        if (_state.value.busy || pin.isEmpty()) return
        pin.deleteCharAt(pin.length - 1)
        _state.update { it.copy(enteredCount = pin.length) }
    }

    fun onBiometricSuccess() = appLock.unlock()

    private fun submit() {
        val entered = pin.toString()
        pin.clear()
        _state.update { it.copy(enteredCount = 0, busy = true) }

        viewModelScope.launch {
            when (_state.value.mode) {
                LockMode.ENTER -> {
                    // PBKDF2 takes ~100 ms: keep it off the main thread.
                    when (val r = withContext(Dispatchers.Default) { pinStore.verify(entered) }) {
                        PinResult.Success -> appLock.unlock()
                        is PinResult.Wrong -> {
                            val left = pinStore.attemptsLeftBeforeLockout()
                            _state.update { it.copy(busy = false, message = "Wrong PIN · $left attempt(s) left", errorTick = it.errorTick + 1) }
                        }
                        is PinResult.LockedOut -> {
                            _state.update { it.copy(busy = false) }
                            startLockoutTicker()
                        }
                    }
                }
                LockMode.SETUP_NEW -> {
                    val problem = PinStore.weakPinProblem(entered)
                    if (problem != null) {
                        _state.update { it.copy(busy = false, message = problem) }
                    } else {
                        firstPin = entered
                        _state.update { it.copy(busy = false, mode = LockMode.SETUP_CONFIRM) }
                    }
                }
                LockMode.SETUP_CONFIRM -> {
                    if (entered == firstPin) {
                        withContext(Dispatchers.Default) { pinStore.setPin(entered) }
                        appLock.unlock()
                    } else {
                        firstPin = null
                        _state.update {
                            it.copy(busy = false, mode = LockMode.SETUP_NEW, message = "PINs didn't match. Start again.")
                        }
                    }
                }
            }
        }
    }

    private fun startLockoutTicker() {
        lockoutJob?.cancel()
        lockoutJob = viewModelScope.launch {
            while (true) {
                val remaining = pinStore.lockoutRemainingMs()
                if (remaining <= 0) break
                _state.update { it.copy(lockoutSeconds = (remaining + 999) / 1000, message = null) }
                delay(500)
            }
            _state.update { it.copy(lockoutSeconds = 0) }
        }
    }
}
