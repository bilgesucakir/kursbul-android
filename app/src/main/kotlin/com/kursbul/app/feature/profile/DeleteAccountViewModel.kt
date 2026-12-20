package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.DeleteAccountRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeleteAccountState(
    val dialogOpen: Boolean = false,
    val busy: Boolean = false,
    /** The emailed code was sent (an account without a password). */
    val codeSent: Boolean = false,
    /** What the dialog or the section says went wrong. */
    val error: ErrorText? = null,
)

/**
 * Hesabı sil (the web DeleteAccountSection): "Hesabı sil" opens a dialog that names what goes with the account and asks for the proof.
 * With a password the password is the proof; without one (Google or Apple only) a code is mailed first, when the button is pressed, and typed
 * in the dialog. After the 204 the app signs out ([onDeleted]). The proof is never kept and never logged.
 */
class DeleteAccountViewModel(
    private val accountId: String,
    val hasPassword: Boolean,
    private val backend: ProfileBackend,
    private val onDeleted: suspend () -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(DeleteAccountState())
    val state: StateFlow<DeleteAccountState> = _state.asStateFlow()

    fun open() {
        if (_state.value.busy) return
        if (hasPassword) {
            _state.update { it.copy(dialogOpen = true, error = null) }
        } else {
            sendCode(openAfter = true)
        }
    }

    fun resend() {
        if (!_state.value.busy) sendCode(openAfter = false)
    }

    fun dismiss() = _state.update { it.copy(dialogOpen = false, error = null) }

    private fun sendCode(openAfter: Boolean) {
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                backend.sendDeletionCode(accountId)
                _state.update { it.copy(busy = false, codeSent = true, dialogOpen = it.dialogOpen || openAfter) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, error = e.toErrorText()) }
            }
        }
    }

    /** [proof] is the password, or the 6-digit code. An empty one is not sent. */
    fun confirm(proof: String) {
        val value = proof.trim().ifEmpty { return }
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                backend.deleteAccount(accountId, if (hasPassword) DeleteAccountRequest(password = proof) else DeleteAccountRequest(code = value))
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // For example SOLE_PROVIDER_OWNER: the API's refusal, in our words, on the page; a wrong password stays in the dialog.
                val error = e.toErrorText()
                val wrongProof = e is ApiError && e.code in WRONG_PROOF_CODES
                _state.update { it.copy(busy = false, dialogOpen = wrongProof, error = error) }
            }
        }
    }
}

/** The proof was wrong or has expired: the dialog stays open so it can be typed again. */
private val WRONG_PROOF_CODES = setOf("REAUTHENTICATION_FAILED", "INVALID_OR_EXPIRED_CODE", "VALIDATION_FAILED")
