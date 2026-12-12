package com.kursbul.app.feature.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.platform.GoogleResult
import com.kursbul.app.session.AppleReturnInbox
import com.kursbul.app.session.PendingSocialSignup
import com.kursbul.app.session.SessionManager
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.auth.AppleAuthorize
import com.kursbul.core.auth.AppleReturn
import com.kursbul.core.model.SignInOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.MessageDigest

data class SignInUiState(
    val email: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: ErrorText? = null,
    /** Google or Apple said SIGNUP_REQUIRED: the screen opens the social sign-up form once. */
    val goToSocialSignup: Boolean = false,
)

/**
 * Sign in with email + password, Google and Apple. A session ends the screen by itself (the root pops the auth screens
 * when the app state changes); SIGNUP_REQUIRED opens the social form; TWO_FACTOR_REQUIRED (admins) says admin sign-in is on
 * the website. Apple's raw nonce and state are kept here and in [SavedStateHandle], so they survive process death while
 * the person is in the browser. Nothing secret is logged.
 */
class SignInViewModel(
    private val backend: AuthBackend,
    private val session: SessionManager,
    private val pending: PendingSocialSignup,
    private val appleInbox: AppleReturnInbox,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    private var appleNonce: String? = saved[KEY_NONCE]
    private var appleState: String? = saved[KEY_STATE]

    init {
        viewModelScope.launch {
            appleInbox.pending.filterNotNull().collect { url ->
                appleInbox.clear()
                onAppleReturn(url)
            }
        }
    }

    fun onEmail(value: String) = _state.update { it.copy(email = value) }

    fun onPassword(value: String) = _state.update { it.copy(password = value) }

    fun submit() {
        val s = _state.value
        if (s.busy || s.email.isBlank() || s.password.isEmpty()) return
        call { backend.login(s.email.trim(), s.password) }
    }

    fun onSocialSignupOpened() = _state.update { it.copy(goToSocialSignup = false) }

    // Google

    fun onGoogleResult(result: GoogleResult) {
        when (result) {
            is GoogleResult.Token -> call { backend.signInWithGoogle(result.idToken) }
            // The person closed the sheet, or has no Google account on the phone: nothing to say.
            GoogleResult.Cancelled, GoogleResult.NoCredential -> Unit
            GoogleResult.Failed -> _state.update { it.copy(error = ErrorText.Plain(R.string.error_generic)) }
        }
    }

    // Apple

    /** Makes a fresh nonce and state and returns the Apple page to open in the browser. */
    fun beginApple(): String {
        val nonce = AppleAuthorize.randomToken()
        val state = AppleAuthorize.randomToken()
        appleNonce = nonce
        appleState = state
        saved[KEY_NONCE] = nonce
        saved[KEY_STATE] = state
        _state.update { it.copy(error = null) }
        return AppleAuthorize.authorizeUrl(nonce, state)
    }

    fun appleOpenFailed() {
        clearApple()
        _state.update { it.copy(error = ErrorText.Plain(R.string.login_browser_failed)) }
    }

    /** The App Link came back: `url` is `https://kursbul.app/auth/apple/android?handoff=...&state=...` or `?error=...&state=...`. */
    fun onAppleReturn(url: String) {
        val nonce = appleNonce
        val expected = appleState
        val result = AppleAuthorize.parseReturn(url)
        val returnedState = when (result) {
            is AppleReturn.Handoff -> result.state
            is AppleReturn.Cancelled -> result.state
            is AppleReturn.Failed -> result.state
            AppleReturn.Invalid -> null
        }
        // The state must be the one this app made; anything else is not our sign-in and is refused without a call.
        if (returnedState == null || expected == null || nonce == null || !sameSecret(returnedState, expected)) {
            _state.update { it.copy(error = ErrorText.Plain(R.string.error_invalid_apple_handoff)) }
            return
        }
        when (result) {
            is AppleReturn.Cancelled -> clearApple()
            is AppleReturn.Failed -> {
                clearApple()
                _state.update { it.copy(error = ErrorText.Plain(R.string.error_invalid_apple_handoff)) }
            }
            is AppleReturn.Handoff -> {
                // One use: the handoff code and the nonce are spent whatever the answer.
                clearApple()
                call { backend.signInWithAppleHandoff(result.handoff, nonce) }
            }
            AppleReturn.Invalid -> Unit
        }
    }

    private fun clearApple() {
        appleNonce = null
        appleState = null
        saved.remove<String>(KEY_NONCE)
        saved.remove<String>(KEY_STATE)
    }

    private fun sameSecret(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    // Shared

    private fun call(block: suspend () -> SignInOutcome) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                when (val rest = session.handle(block())) {
                    null -> Unit
                    is SignInOutcome.SignupRequired -> {
                        pending.set(rest)
                        _state.update { it.copy(goToSocialSignup = true) }
                    }
                    // An admin with two-factor on: admin sign-in is on the website, the challenge is dropped.
                    is SignInOutcome.TwoFactorRequired -> _state.update { it.copy(error = ErrorText.Plain(R.string.login_two_factor_web)) }
                    else -> _state.update { it.copy(error = ErrorText.Plain(R.string.error_generic)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.toErrorText()) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private companion object {
        const val KEY_NONCE = "apple_nonce"
        const val KEY_STATE = "apple_state"
    }
}
