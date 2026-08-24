package com.beworkall.medialocker.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.beworkall.medialocker.data.LockType
import com.beworkall.medialocker.security.DuressResult
import com.beworkall.medialocker.security.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SetupViewModel(app: Application) : AndroidViewModel(app) {

    private val store = Session.store()

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _failure = MutableStateFlow<String?>(null)
    val failure = _failure.asStateFlow()

    fun clearFailure() {
        _failure.value = null
    }

    /**
     * Creating the vault is guarded against a second call.
     *
     * The confirm key is a plain tappable surface, and a double tap used to fire this
     * twice. Two overlapping setups race on the same key envelope and on the master
     * key field, which is exactly the kind of thing that ends as a crash on the user's
     * phone and a shrug on mine. One at a time.
     */
    fun createVault(secret: CharArray, type: LockType, then: () -> Unit) {
        if (_busy.value) {
            secret.fill('\u0000')
            return
        }
        _busy.value = true
        _failure.value = null
        viewModelScope.launch {
            try {
                Session.setupVault(secret, type)
                then()
            } catch (e: Exception) {
                _failure.value = e.message ?: "This device refused to create the vault key."
            } finally {
                _busy.value = false
            }
        }
    }

    fun setBiometric(enabled: Boolean) = viewModelScope.launch {
        store.setBiometricEnabled(enabled)
    }

    fun setAutoSubmit(enabled: Boolean) = viewModelScope.launch {
        store.setAutoSubmit(enabled)
    }

    fun saveDuress(secret: CharArray, then: () -> Unit) {
        if (_busy.value) {
            secret.fill('\u0000')
            return
        }
        _busy.value = true
        _failure.value = null
        viewModelScope.launch {
            try {
                when (Session.setDuressSecret(secret)) {
                    DuressResult.Saved -> then()
                    DuressResult.SameAsReal ->
                        _failure.value = "That is your real lock. The decoy has to be different."
                }
            } catch (e: Exception) {
                _failure.value = "Could not save that."
            } finally {
                _busy.value = false
            }
        }
    }

    /**
     * Saves the cover and the disguise together, because they are the same decision.
     * The launcher icon and the first screen have to agree or the disguise is worse
     * than useless.
     */
    fun saveCover(
        enabled: Boolean,
        disguiseIndex: Int,
        keyNote: String,
        then: () -> Unit
    ) = viewModelScope.launch {
        store.setDecoy(enabled)
        store.setDisguiseIndex(disguiseIndex)
        if (keyNote.isNotBlank()) store.setCoverKeyNote(keyNote.trim())
        // Deliberately NOT applied here — see DisguiseManager.apply. Swapping the
        // launcher alias mid-setup tears down the task and throws away the user's
        // progress. It is stored now and applied when the app next goes background.
        then()
    }

    fun markTutorialSeen() = viewModelScope.launch { store.setTutorialSeen(true) }

    fun finish(then: () -> Unit) = viewModelScope.launch {
        store.completeSetup()
        then()
    }
}
