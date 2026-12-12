package com.kursbul.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.session.SessionManager
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val RESEND_COOLDOWN_SECONDS = 60

data class VerifyUiState(
    val code: String = "",
    val busy: Boolean = false,
    val error: ErrorText? = null,
    val info: ErrorText? = null,
    /** Seconds until "send again" works. A code was just sent at sign-up or sign-in, so it starts at 60. */
    val countdown: Int = RESEND_COOLDOWN_SECONDS,
)

/** The 6-digit email code, with a resend button that waits 60 s between sends (the API's cooldown), like the web. */
class VerifyEmailViewModel(
    private val backend: AuthBackend,
    private val session: SessionManager,
    private val accountId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(VerifyUiState())
    val state: StateFlow<VerifyUiState> = _state.asStateFlow()

    private var ticker: Job? = null

    init {
        startCountdown(RESEND_COOLDOWN_SECONDS)
    }

    fun onCode(value: String) = _state.update { it.copy(code = value.filter(Char::isDigit).take(6)) }

    fun confirm() {
        val s = _state.value
        if (s.busy || s.code.length != 6) return
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                backend.confirmEmail(accountId, s.code)
                session.refreshAccount()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.toErrorText()) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun resend() {
        val s = _state.value
        if (s.busy || s.countdown > 0) return
        _state.update { it.copy(error = null, info = null) }
        viewModelScope.launch {
            try {
                backend.resendEmailCode(accountId)
                _state.update { it.copy(info = ErrorText.Plain(R.string.verify_resent)) }
                startCountdown(RESEND_COOLDOWN_SECONDS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.toErrorText()) }
                if (e is ApiError && e.code == "CODE_COOLDOWN") {
                    startCountdown((e.retryAfterSeconds ?: RESEND_COOLDOWN_SECONDS.toLong()).coerceIn(1, 3600).toInt())
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }

    /** The screen left the composition: forget the code and the timer, so a later visit starts clean. */
    fun reset() {
        ticker?.cancel()
        _state.value = VerifyUiState()
        startCountdown(RESEND_COOLDOWN_SECONDS)
    }

    private fun startCountdown(seconds: Int) {
        ticker?.cancel()
        _state.update { it.copy(countdown = seconds) }
        ticker = viewModelScope.launch {
            while (_state.value.countdown > 0) {
                delay(1000)
                _state.update { it.copy(countdown = (it.countdown - 1).coerceAtLeast(0)) }
            }
        }
    }
}
