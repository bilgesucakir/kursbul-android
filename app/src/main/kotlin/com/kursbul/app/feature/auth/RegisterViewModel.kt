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
import com.kursbul.core.model.RegisterRequest
import com.kursbul.core.model.SignUpAccountType
import com.kursbul.core.validation.EMAIL_MAX
import com.kursbul.core.validation.NAME_MAX
import com.kursbul.core.validation.PASSWORD_MAX
import com.kursbul.core.validation.ValidationError
import com.kursbul.core.validation.birthDateIso
import com.kursbul.core.validation.checkBirthDate
import com.kursbul.core.validation.checkEmail
import com.kursbul.core.validation.checkName
import com.kursbul.core.validation.checkNewPassword
import com.kursbul.core.validation.normalizeName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Problems under the fields (the same rules as the web and the API, from `core`). */
data class SignUpFieldErrors(
    val firstName: ValidationError? = null,
    val lastName: ValidationError? = null,
    val email: ValidationError? = null,
    val password: ValidationError? = null,
    val birthDate: ValidationError? = null,
) {
    val any: Boolean get() = firstName != null || lastName != null || email != null || password != null || birthDate != null
}

data class RegisterUiState(
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val password: String = "",
    val day: Int? = null,
    val month: Int? = null,
    val year: Int? = null,
    val accountType: SignUpAccountType = SignUpAccountType.USER,
    val terms: Boolean = false,
    val privacy: Boolean = false,
    val errors: SignUpFieldErrors = SignUpFieldErrors(),
    val legal: LegalLoad = LegalLoad.Loading,
    val busy: Boolean = false,
    val error: ErrorText? = null,
)

/**
 * Sign-up as on the web: names, email, password, birth date, account type, both consents (the versions come from
 * `GET /legal/versions`). The API answers 202 whether or not the email existed, so the next step is a sign-in with the same
 * values; an unverified account may sign in, and the app then shows the verify-email screen.
 */
class RegisterViewModel(
    private val backend: AuthBackend,
    private val session: SessionManager,
) : ViewModel() {
    private val _state = MutableStateFlow(RegisterUiState())
    val state: StateFlow<RegisterUiState> = _state.asStateFlow()

    init {
        loadLegalVersions()
    }

    fun loadLegalVersions() {
        _state.update { it.copy(legal = LegalLoad.Loading) }
        viewModelScope.launch {
            val result = loadLegal(backend)
            _state.update { it.copy(legal = result) }
        }
    }

    fun onFirstName(v: String) = _state.update { it.copy(firstName = v.take(NAME_MAX)) }

    fun onLastName(v: String) = _state.update { it.copy(lastName = v.take(NAME_MAX)) }

    fun onEmail(v: String) = _state.update { it.copy(email = v.take(EMAIL_MAX)) }

    fun onPassword(v: String) = _state.update { it.copy(password = v.take(PASSWORD_MAX)) }

    fun onDay(v: Int?) = _state.update { it.copy(day = v) }

    fun onMonth(v: Int?) = _state.update { it.copy(month = v) }

    fun onYear(v: Int?) = _state.update { it.copy(year = v) }

    fun onAccountType(v: SignUpAccountType) = _state.update { it.copy(accountType = v) }

    fun onTerms(v: Boolean) = _state.update { it.copy(terms = v) }

    fun onPrivacy(v: Boolean) = _state.update { it.copy(privacy = v) }

    fun submit() {
        val s = _state.value
        if (s.busy) return
        if (!s.terms || !s.privacy) {
            _state.update { it.copy(error = ErrorText.Plain(R.string.validation_consent_required)) }
            return
        }
        val versions = (s.legal as? LegalLoad.Ready)?.versions
        if (versions == null) {
            _state.update { it.copy(error = ErrorText.Plain(R.string.legal_load_error)) }
            return
        }
        val birth = birthDateIso(s.day, s.month, s.year)
        val errors = SignUpFieldErrors(
            firstName = checkName(s.firstName),
            lastName = checkName(s.lastName),
            email = checkEmail(s.email),
            password = checkNewPassword(s.password),
            birthDate = checkBirthDate(birth),
        )
        if (errors.any) {
            _state.update { it.copy(errors = errors, error = ErrorText.Plain(R.string.validation_fix_fields)) }
            return
        }
        _state.update { it.copy(errors = errors, busy = true, error = null) }
        val mail = s.email.trim()
        viewModelScope.launch {
            try {
                // 202 always: the API does not say whether the email already existed.
                backend.register(
                    RegisterRequest(
                        email = mail,
                        password = s.password,
                        firstName = normalizeName(s.firstName),
                        lastName = normalizeName(s.lastName),
                        birthDate = LocalDate.parse(birth),
                        accountType = s.accountType,
                        acceptedTermsVersion = versions.terms.version,
                        acceptedPrivacyVersion = versions.privacy.version,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val outdated = e is ApiError && e.code == "LEGAL_VERSION_OUTDATED"
                _state.update { it.copy(busy = false, error = e.toErrorText(), terms = it.terms && !outdated, privacy = it.privacy && !outdated) }
                if (outdated) loadLegalVersions()
                return@launch
            }
            try {
                val rest = session.handle(backend.login(mail, s.password))
                if (rest != null) _state.update { it.copy(error = ErrorText.Plain(R.string.register_login_after_failed)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(error = ErrorText.Plain(R.string.register_login_after_failed)) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
