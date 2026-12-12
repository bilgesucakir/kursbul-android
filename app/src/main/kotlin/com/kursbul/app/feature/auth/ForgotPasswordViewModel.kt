package com.kursbul.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.validation.ValidationError
import com.kursbul.core.validation.checkEmail
import com.kursbul.core.validation.checkNewPassword
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ForgotStep { REQUEST, CONFIRM, DONE }

data class ForgotUiState(
    val step: ForgotStep = ForgotStep.REQUEST,
    val email: String = "",
    val code: String = "",
    val newPassword: String = "",
    val emailError: ValidationError? = null,
    val passwordError: ValidationError? = null,
    val busy: Boolean = false,
    val error: ErrorText? = null,
    val info: ErrorText? = null,
)

/**
 * The web flow (API doc 13): `POST /auth/password-reset/request {email}` answers 202 whether or not the account exists and
 * mails a 6-digit code; `POST /auth/password-reset/confirm {email, code, newPassword}` answers 204, ends every session of
 * the account and marks the email verified. Then the person signs in with the new password.
 */
class ForgotPasswordViewModel(private val backend: AuthBackend) : ViewModel() {
    private val _state = MutableStateFlow(ForgotUiState())
    val state: StateFlow<ForgotUiState> = _state.asStateFlow()

    fun onEmail(v: String) = _state.update { it.copy(email = v) }

    fun onCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6)) }

    fun onNewPassword(v: String) = _state.update { it.copy(newPassword = v) }

    /** The web's "Yeni şifre belirleyin" button: the person already has a code. */
    fun haveCode() = _state.update { it.copy(step = ForgotStep.CONFIRM, error = null, info = null) }

    fun request() {
        val s = _state.value
        if (s.busy) return
        val emailError = checkEmail(s.email)
        if (emailError != null) {
            _state.update { it.copy(emailError = emailError) }
            return
        }
        _state.update { it.copy(emailError = null, busy = true, error = null) }
        viewModelScope.launch {
            try {
                backend.requestPasswordReset(s.email.trim())
                // The same message whether or not the account exists.
                _state.update { it.copy(step = ForgotStep.CONFIRM, info = ErrorText.Plain(R.string.forgot_request_done)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.toErrorText()) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun confirm() {
        val s = _state.value
        if (s.busy) return
        val emailError = checkEmail(s.email)
        val passwordError = checkNewPassword(s.newPassword)
        if (emailError != null || passwordError != null) {
            _state.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        if (s.code.length != 6) {
            _state.update { it.copy(error = ErrorText.Plain(R.string.validation_code_six)) }
            return
        }
        _state.update { it.copy(emailError = null, passwordError = null, busy = true, error = null) }
        viewModelScope.launch {
            try {
                backend.confirmPasswordReset(s.email.trim(), s.code, s.newPassword)
                _state.update { it.copy(step = ForgotStep.DONE, info = null, newPassword = "", code = "") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.toErrorText()) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
