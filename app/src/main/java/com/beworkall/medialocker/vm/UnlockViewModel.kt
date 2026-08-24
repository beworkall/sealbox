package com.beworkall.medialocker.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.beworkall.medialocker.data.LockType
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.security.Tamper
import com.beworkall.medialocker.security.TamperGuard
import com.beworkall.medialocker.security.UnlockResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UnlockUiState(
    val lockType: LockType = LockType.PIN,
    val autoSubmit: Boolean = true,
    val biometricEnabled: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val error: Boolean = false,
    val lockedOutUntil: Long = 0,
    val blockedBy: Tamper? = null,
    val warnings: List<Tamper> = emptyList()
)

class UnlockViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Session.store()
    private val _state = MutableStateFlow(UnlockUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                lockType = store.lockType(),
                autoSubmit = store.autoSubmit.first(),
                // While the 24-hour blackout is running, the fingerprint route is
                // closed. A finger can be taken from someone; a password cannot.
                biometricEnabled = store.biometricEnabled.first() && !Session.duressActive(),
                lockedOutUntil = store.lockoutUntil(),
                blockedBy = TamperGuard.blocksUnlock(getApplication()),
                warnings = TamperGuard.scan(getApplication())
            )
        }
    }

    fun submit(secret: CharArray, onSuccess: () -> Unit, onGhost: () -> Unit) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, message = null, error = false)

        viewModelScope.launch {
            TamperGuard.blocksUnlock(getApplication())?.let { blocker ->
                _state.value = _state.value.copy(
                    busy = false, error = true, blockedBy = blocker,
                    message = blocker.detail
                )
                secret.fill('\u0000')
                return@launch
            }

            when (val result = Session.attemptUnlock(secret)) {
                is UnlockResult.Success -> {
                    _state.value = _state.value.copy(busy = false, message = null, error = false)
                    onSuccess()
                }

                is UnlockResult.Duress -> {
                    // Deliberately indistinguishable from a normal unlock.
                    _state.value = _state.value.copy(busy = false, message = null, error = false)
                    onGhost()
                }

                is UnlockResult.Wrong -> {
                    val left = result.attemptsLeft
                    _state.value = _state.value.copy(
                        busy = false,
                        error = true,
                        lockedOutUntil = Session.store().lockoutUntil(),
                        message = if (left != null) "That is not right. $left tries before the vault erases itself."
                        else "That is not right."
                    )
                }

                is UnlockResult.LockedOut -> {
                    _state.value = _state.value.copy(
                        busy = false,
                        error = true,
                        lockedOutUntil = result.untilEpochMillis,
                        message = "Too many attempts. Wait it out."
                    )
                }

                is UnlockResult.Wiped -> {
                    _state.value = _state.value.copy(
                        busy = false,
                        error = true,
                        message = "The vault erased itself after too many wrong attempts."
                    )
                }
            }
            secret.fill('\u0000')
        }
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null, error = false)
    }
}
