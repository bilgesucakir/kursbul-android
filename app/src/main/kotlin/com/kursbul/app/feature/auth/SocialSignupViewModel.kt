package com.kursbul.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.session.PendingSocialSignup
import com.kursbul.app.session.SessionManager
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.SignInOutcome
import com.kursbul.core.model.SignUpAccountType
import com.kursbul.core.model.SocialCompleteRequest
import com.kursbul.core.validation.NAME_MAX
import com.kursbul.core.validation.ValidationError
import com.kursbul.core.validation.birthDateIso
import com.kursbul.core.validation.checkBirthDate
import com.kursbul.core.validation.checkName
import com.kursbul.core.validation.normalizeName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SocialSignupUiState(
    /** Shown only: the API takes the email from the signup token. */
    val email: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val day: Int? = null,
    val month: Int? = null,
    val year: Int? = null,
    val accountType: SignUpAccountType = SignUpAccountType.USER,
    val terms: Boolean = false,
    val privacy: Boolean = false,
    val firstNameError: ValidationError? = null,
    val lastNameError: ValidationError? = null,
    val birthDateError: ValidationError? = null,
    val legal: LegalLoad = LegalLoad.Loading,
    val busy: Boolean = false,
    val error: ErrorText? = null,
    /** No (or an outdated) signup token: the form cannot be sent; the person goes back to sign in. */
    val expired: Boolean = false,
)

/**
 * The form after Google or Apple said SIGNUP_REQUIRED, prefilled with what the provider told us; then
 * `POST /auth/social/complete`. The signup token lives in [PendingSocialSignup] (memory only) and is dropped when the
 * form ends, whatever the outcome.
 */
class SocialSignupViewModel(
    private val backend: AuthBackend,
    private val session: SessionManager,
    private val pending: PendingSocialSignup,
) : ViewModel() {
    private var finished = false
    private val _state = MutableStateFlow(
        pending.current.let { p ->
            if (p == null) {
                SocialSignupUiState(expired = true)
            } else {
                SocialSignupUiState(email = p.email, firstName = p.firstName.orEmpty(), lastName = p.lastName.orEmpty())
            }
        },
    )
    val state: StateFlow<SocialSignupUiState> = _state.asStateFlow()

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

    fun onDay(v: Int?) = _state.update { it.copy(day = v) }

    fun onMonth(v: Int?) = _state.update { it.copy(month = v) }

    fun onYear(v: Int?) = _state.update { it.copy(year = v) }

    fun onAccountType(v: SignUpAccountType) = _state.update { it.copy(accountType = v) }

    fun onTerms(v: Boolean) = _state.update { it.copy(terms = v) }

    fun onPrivacy(v: Boolean) = _state.update { it.copy(privacy = v) }

    fun submit() {
        val s = _state.value
        val token = pending.current?.signupToken
        if (s.busy) return
        if (token == null) {
            _state.update { it.copy(expired = true) }
            return
        }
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
        val first = checkName(s.firstName)
        val last = checkName(s.lastName)
        val birthError = checkBirthDate(birth)
        if (first != null || last != null || birthError != null) {
            _state.update {
                it.copy(
                    firstNameError = first,
                    lastNameError = last,
                    birthDateError = birthError,
                    error = ErrorText.Plain(R.string.validation_fix_fields),
                )
            }
            return
        }
        _state.update { it.copy(firstNameError = null, lastNameError = null, birthDateError = null, busy = true, error = null) }
        viewModelScope.launch {
            try {
                val outcome = backend.completeSocialSignUp(
                    SocialCompleteRequest(
                        signupToken = token,
                        birthDate = LocalDate.parse(birth),
                        accountType = s.accountType,
                        acceptedTermsVersion = versions.terms.version,
                        acceptedPrivacyVersion = versions.privacy.version,
                        firstName = normalizeName(s.firstName),
                        lastName = normalizeName(s.lastName),
                    ),
                )
                if (outcome !is SignInOutcome.Session) {
                    _state.update { it.copy(error = ErrorText.Plain(R.string.error_generic)) }
                } else {
                    finished = true
                    pending.clear()
                    session.handle(outcome)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val tokenDead = e is ApiError && (e.code == "INVALID_SIGNUP_TOKEN" || e.code == "IDENTITY_IN_USE" || e.code == "ACCOUNT_EXISTS")
                val outdated = e is ApiError && e.code == "LEGAL_VERSION_OUTDATED"
                if (tokenDead) {
                    pending.clear()
                    finished = true
                }
                _state.update {
                    it.copy(
                        error = e.toErrorText(),
                        expired = it.expired || tokenDead,
                        terms = it.terms && !outdated,
                        privacy = it.privacy && !outdated,
                    )
                }
                if (outdated) loadLegalVersions()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    override fun onCleared() {
        if (!finished) pending.clear()
    }
}
