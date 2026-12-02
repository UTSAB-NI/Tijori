package com.mjolnir.tijori.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.security.PinResult
import com.mjolnir.tijori.security.PinStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class ChangePinStep { CURRENT, NEW, CONFIRM }

data class ChangePinUiState(
    val step: ChangePinStep = ChangePinStep.CURRENT,
    val enteredCount: Int = 0,
    val message: String? = null,
    val lockoutSeconds: Long = 0,
    val busy: Boolean = false,
    val done: Boolean = false,
    val errorTick: Int = 0,
)

@HiltViewModel
class ChangePinViewModel @Inject constructor(
    private val pinStore: PinStore,
) : ViewModel() {

    private val _state = MutableStateFlow(ChangePinUiState())
    val state: StateFlow<ChangePinUiState> = _state.asStateFlow()

    private val pin = StringBuilder()
    private var newPin: String? = null

    init {
        if (pinStore.lockoutRemainingMs() > 0) startLockoutTicker()
    }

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

    private fun submit() {
        val entered = pin.toString()
        pin.clear()
        _state.update { it.copy(enteredCount = 0, busy = true) }

        viewModelScope.launch {
            when (_state.value.step) {
                // You must prove you know the CURRENT pin (same throttling and lockout as unlocking).
                ChangePinStep.CURRENT -> when (withContext(Dispatchers.Default) { pinStore.verify(entered) }) {
                    PinResult.Success -> _state.update { it.copy(busy = false, step = ChangePinStep.NEW) }
                    is PinResult.Wrong -> _state.update {
                        it.copy(
                            busy = false,
                            message = "Wrong PIN · ${pinStore.attemptsLeftBeforeLockout()} attempt(s) left",
                            errorTick = it.errorTick + 1,
                        )
                    }
                    is PinResult.LockedOut -> {
                        _state.update { it.copy(busy = false) }
                        startLockoutTicker()
                    }
                }
                ChangePinStep.NEW -> {
                    val problem = PinStore.weakPinProblem(entered)
                    if (problem != null) {
                        _state.update { it.copy(busy = false, message = problem) }
                    } else {
                        newPin = entered
                        _state.update { it.copy(busy = false, step = ChangePinStep.CONFIRM) }
                    }
                }
                ChangePinStep.CONFIRM -> if (entered == newPin) {
                    withContext(Dispatchers.Default) { pinStore.setPin(entered) }
                    _state.update { it.copy(busy = false, done = true) }
                } else {
                    newPin = null
                    _state.update { it.copy(busy = false, step = ChangePinStep.NEW, message = "PINs didn't match. Start again.") }
                }
            }
        }
    }

    private fun startLockoutTicker() {
        viewModelScope.launch {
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
