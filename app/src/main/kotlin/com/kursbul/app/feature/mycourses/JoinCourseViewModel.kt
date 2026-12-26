package com.kursbul.app.feature.mycourses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.MyCourses
import com.kursbul.core.applications.Apply
import com.kursbul.core.applications.ApplyErrors
import com.kursbul.core.applications.ApplyField
import com.kursbul.core.applications.ApplyForm
import com.kursbul.core.applications.ApplyLimits
import com.kursbul.core.applications.Join
import com.kursbul.core.model.Account
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.GuardianRelationship
import com.kursbul.core.model.JoinLookup
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.validation.NAME_MAX
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class JoinUiState(
    val codeInput: String = "",
    val codeError: ErrorText? = null,
    val looking: Boolean = false,
    /** The course of the code, once found; the form shows then. */
    val lookup: JoinLookup? = null,
    val code: String = "",
    val form: ApplyForm = ApplyForm(),
    val day: Int? = null,
    val month: Int? = null,
    val year: Int? = null,
    /** The checks, shown after the first "Gönder". */
    val shown: ApplyErrors = emptyMap(),
    /** An API error that belongs to one field, or the banner at the top. */
    val apiField: Pair<ApplyField, ErrorText>? = null,
    val banner: ErrorText? = null,
    val versions: LegalVersions? = null,
    val versionsFailed: Boolean = false,
    val busy: Boolean = false,
    /** Sent: the page goes back to Kurslarım. */
    val sent: Boolean = false,
) {
    val minor: Boolean get() = Apply.isUnder18(form.birthDate, Apply.today())
}

/**
 * "Davet kodu ile katıl" (web JoinCourseView, doc 31): the code first (only a code-shaped string is looked up), then the student's form with the
 * guardian block under 18 and the consents, then the request. The guardian starts as the account holder.
 */
class JoinCourseViewModel(
    private val account: Account,
    private val api: MyCourses,
    private val legal: suspend () -> LegalVersions,
) : ViewModel() {
    private val _state = MutableStateFlow(JoinUiState())
    val state: StateFlow<JoinUiState> = _state.asStateFlow()
    private var attempted = false

    init {
        loadVersions()
    }

    fun loadVersions() {
        _state.update { it.copy(versionsFailed = false) }
        viewModelScope.launch {
            try {
                val v = legal()
                _state.update { it.copy(versions = v) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(versionsFailed = true) }
            }
        }
    }

    fun setCode(v: String) = _state.update { it.copy(codeInput = v.take(MAX_CODE_INPUT), codeError = null) }

    fun find() {
        val s = _state.value
        if (s.looking) return
        if (!Join.looksLikeCode(s.codeInput)) {
            _state.update { it.copy(codeError = ErrorText.Plain(R.string.join_code_shape)) }
            return
        }
        val code = Join.normalizeCode(s.codeInput)
        _state.update { it.copy(looking = true, codeError = null) }
        viewModelScope.launch {
            try {
                val found = api.lookupJoin(account.id, code)
                _state.update {
                    it.copy(looking = false, lookup = found, code = code, form = Apply.fillGuardian(ApplyForm(), account))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val text = if ((e as? com.kursbul.core.api.ApiError)?.code == "JOIN_CODE_NOT_FOUND") ErrorText.Plain(R.string.join_code_not_found) else e.toErrorText()
                _state.update { it.copy(looking = false, codeError = text) }
            }
        }
    }

    /** Back to the code (another code). */
    fun changeCode() {
        attempted = false
        _state.update { JoinUiState(codeInput = it.code, versions = it.versions) }
    }

    private fun edit(change: (ApplyForm) -> ApplyForm) {
        _state.update { s ->
            val form = Apply.settle(change(s.form), s.lookup?.courseType ?: com.kursbul.core.model.CourseType.UNKNOWN, Apply.today())
            val lookup = s.lookup
            s.copy(form = form, shown = if (attempted && lookup != null) Join.validate(form, lookup, Apply.today()) else s.shown, apiField = null)
        }
    }

    fun setFirstName(v: String) = edit { it.copy(firstName = v.take(NAME_MAX)) }
    fun setLastName(v: String) = edit { it.copy(lastName = v.take(NAME_MAX)) }
    fun setBirthDate(day: Int?, month: Int?, year: Int?) {
        _state.update { it.copy(day = day, month = month, year = year) }
        val iso = if (day != null && month != null && year != null) "%04d-%02d-%02d".format(year, month, day) else ""
        edit { it.copy(birthDate = iso) }
    }
    fun setGender(v: ApplicantGender) = edit { it.copy(gender = v) }
    fun setGrade(v: Int) = edit { it.copy(grade = v) }
    fun setGuardianFirstName(v: String) = edit { it.copy(guardianFirstName = v.take(NAME_MAX)) }
    fun setGuardianLastName(v: String) = edit { it.copy(guardianLastName = v.take(NAME_MAX)) }
    fun setGuardianPhone(v: String) = edit { it.copy(guardianPhone = v.take(ApplyLimits.PHONE)) }
    fun setGuardianRelationship(v: GuardianRelationship) = edit { it.copy(guardianRelationship = v) }
    fun setPrivacyConsent(v: Boolean) = edit { it.copy(privacyConsent = v) }
    fun setGuardianConsent(v: Boolean) = edit { it.copy(guardianConsent = v) }

    fun send() {
        val s = _state.value
        val lookup = s.lookup ?: return
        if (s.busy) return
        attempted = true
        val today = Apply.today()
        val errors = Join.validate(s.form, lookup, today)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(shown = errors, banner = ErrorText.Plain(R.string.join_fix_fields)) }
            return
        }
        val versions = s.versions
        if (versions == null) {
            _state.update { it.copy(banner = ErrorText.Plain(R.string.apply_versions_failed)) }
            loadVersions()
            return
        }
        _state.update { it.copy(busy = true, banner = null, shown = emptyMap()) }
        viewModelScope.launch {
            try {
                api.createJoin(account.id, Join.buildRequest(s.code, s.form, lookup, versions, today))
                _state.update { it.copy(busy = false, sent = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val field = fieldFor((e as? com.kursbul.core.api.ApiError)?.code)
                _state.update {
                    if (field != null) it.copy(busy = false, apiField = field to e.toErrorText()) else it.copy(busy = false, banner = e.toErrorText())
                }
            }
        }
    }

    /** The field an API error belongs to (web fieldForJoinErrorCode); null = the banner. */
    private fun fieldFor(code: String?): ApplyField? = when (code) {
        "INVALID_BIRTH_DATE", "AGE_OUT_OF_RANGE" -> ApplyField.BIRTH_DATE
        "GENDER_REQUIRED", "GENDER_MISMATCH" -> ApplyField.GENDER
        "GRADE_REQUIRED", "GRADE_OUT_OF_RANGE", "GRADE_EDUCATION_ONLY" -> ApplyField.GRADE
        "GUARDIAN_REQUIRED" -> ApplyField.GUARDIAN_FIRST_NAME
        "GUARDIAN_CONSENT_REQUIRED" -> ApplyField.GUARDIAN_CONSENT
        "INVALID_PHONE" -> ApplyField.GUARDIAN_PHONE
        else -> null
    }

    private companion object {
        const val MAX_CODE_INPUT = 20
    }
}
