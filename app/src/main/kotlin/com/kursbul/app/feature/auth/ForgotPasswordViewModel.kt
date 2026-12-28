package com.kursbul.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.validation.EMAIL_MAX
import com.kursbul.core.validation.PASSWORD_MAX
import com.kursbul.core.validation.ValidationError
import com.kursbul.core.validation.checkEmail
import com.kursbul.core.validation.checkNewPassword
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    /** The code is not six digits yet. */
    val codeError: ErrorText? = null,
    val busy: Boolean = false,
    val error: ErrorText? = null,
    val info: ErrorText? = null,
    /** Seconds until "Kodu tekrar gönder" works again (the API's cooldown is 60 s). */
    val countdown: Int = 0,
)

/**
 * The web flow (API doc 13): `POST /auth/password-reset/request {email}` answers 202 whether or not the account exists and
 * mails a 6-digit code; `POST /auth/password-reset/confirm {email, code, newPassword}` answers 204, ends every session of
 * the account and marks the email verified. Then the person signs in with the new password.
 */
class ForgotPasswordViewModel(private val backend: AuthBackend) : ViewModel() {
    private val _state = MutableStateFlow(ForgotUiState())
    val state: StateFlow<ForgotUiState> = _state.asStateFlow()

    private var ticker: Job? = null

    fun onEmail(v: String) = _state.update { it.copy(email = v.take(EMAIL_MAX)) }

    fun onCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6), codeError = null) }

    fun onNewPassword(v: String) = _state.update { it.copy(newPassword = v.take(PASSWORD_MAX)) }

    /** The web's "Yeni şifre belirleyin" button: the person already has a code. */
    fun haveCode() = _state.update { it.copy(step = ForgotStep.CONFIRM, error = null, info = null) }

    /** Sends the code, and sends it again from the code step once the wait is over. */
    fun request() {
        val s = _state.value
        if (s.busy || s.countdown > 0) return
        val emailError = checkEmail(s.email)
        if (emailError != null) {
            _state.update { it.copy(emailError = emailError) }
            return
        }
        _state.update { it.copy(emailError = null, busy = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                backend.requestPasswordReset(s.email.trim())
                // The same message whether or not the account exists.
                _state.update { it.copy(step = ForgotStep.CONFIRM, info = ErrorText.Plain(R.string.forgot_request_done)) }
                startCountdown()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.toErrorText()) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun startCountdown() {
        ticker?.cancel()
        _state.update { it.copy(countdown = RESEND_COOLDOWN_SECONDS) }
        ticker = viewModelScope.launch {
            while (_state.value.countdown > 0) {
                delay(1000)
                _state.update { it.copy(countdown = (it.countdown - 1).coerceAtLeast(0)) }
            }
        }
    }

    fun confirm() {
        val s = _state.value
        if (s.busy) return
        val emailError = checkEmail(s.email)
        val passwordError = checkNewPassword(s.newPassword)
        val codeError = if (s.code.length == 6) null else ErrorText.Plain(R.string.validation_code_six)
        if (emailError != null || passwordError != null || codeError != null) {
            _state.update { it.copy(emailError = emailError, passwordError = passwordError, codeError = codeError) }
            return
        }
        _state.update { it.copy(emailError = null, passwordError = null, codeError = null, busy = true, error = null) }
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
