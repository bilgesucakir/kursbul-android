package com.kursbul.app.feature.applications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.search.LoadState
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Applications
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.api.UserActions
import com.kursbul.core.applications.Apply
import com.kursbul.core.applications.ApplyErrors
import com.kursbul.core.applications.ApplyField
import com.kursbul.core.applications.ApplyForm
import com.kursbul.core.applications.ApplyLimits
import com.kursbul.core.applications.ApplyStep
import com.kursbul.core.applications.CourseRules
import com.kursbul.core.applications.rules
import com.kursbul.core.model.Account
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.GuardianRelationship
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.validation.NAME_MAX
import com.kursbul.core.validation.birthDateIso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The current versions of the legal texts, read when the form opens (API doc 26); sending needs them. */
sealed interface VersionsLoad {
    data object Loading : VersionsLoad

    data class Ready(val versions: LegalVersions) : VersionsLoad

    data object Failed : VersionsLoad
}

/** The words an API answer put under one field. */
data class ApiFieldError(val field: ApplyField, val text: ErrorText)

data class ApplyUiState(
    val course: LoadState<PublicCourse> = LoadState.Loading,
    /** The kurum closed the applications (known when the form opens, or from the answer of sending). */
    val closed: Boolean = false,
    val step: ApplyStep = ApplyStep.WHO,
    val form: ApplyForm = ApplyForm(),
    /** The three birth date pickers. They only exist while someone else applies; "Kendim" shows the account's date as text. */
    val day: Int? = null,
    val month: Int? = null,
    val year: Int? = null,
    /** Devam (or Başvur) was pressed on this step: every wrong field of it says so. */
    val attempted: Boolean = false,
    val errors: ApplyErrors = emptyMap(),
    val apiField: ApiFieldError? = null,
    val banner: ErrorText? = null,
    val duplicate: Boolean = false,
    val versions: VersionsLoad = VersionsLoad.Loading,
    val busy: Boolean = false,
    /** The id of the application that was just sent: the screen leaves for it. */
    val sentId: String? = null,
    /** The day of applying on the Turkish clock: the API counts the age and the 18th birthday on it. */
    val today: LocalDate = LocalDate.of(2000, 1, 1),
) {
    val rules: CourseRules? get() = (course as? LoadState.Ready)?.value?.rules()

    val steps: List<ApplyStep> get() = Apply.steps(form, today)

    /** Where the current step stands in [steps], counted from 0. */
    val index: Int get() = steps.indexOf(step).coerceAtLeast(0)

    val isLast: Boolean get() = index == steps.lastIndex

    val age: Int? get() = Apply.ageOn(form.birthDate, today)

    val minor: Boolean get() = age?.let { it < 18 } == true

    val locked: Boolean get() = form.relationship == ApplicationRelationship.SELF

    val hasHealth: Boolean get() = rules?.let { Apply.hasHealthData(form, it.type) } == true

    /** What is said at once at a field the person has already filled (age, grade, gender), before any Devam. */
    val live: ApplyErrors
        get() {
            val r = rules ?: return emptyMap()
            val all = Apply.validate(form, r, today)
            return buildMap {
                if (form.birthDate.isNotEmpty()) all[ApplyField.BIRTH_DATE]?.let { put(ApplyField.BIRTH_DATE, it) }
                if (form.grade != null) all[ApplyField.GRADE]?.let { put(ApplyField.GRADE, it) }
                if (form.gender != null) all[ApplyField.GENDER]?.let { put(ApplyField.GENDER, it) }
            }
        }

    /** What the screen puts under the fields: the live checks, and after Devam the checks of the whole step. */
    val shown: ApplyErrors get() = if (attempted) live + errors else live

}

/**
 * Başvur (web ApplyView, API doc 19 "Submitting"): a signed-in USER applies in steps: Kim için, Kursiyer, Veli (only under 18), Sağlık, Onay.
 * Devam checks only the fields of the step on screen; the last step sends. What the course checks (age, grade, gender) is said at the field;
 * every API error code is said in words at its field (on the step that holds it). Nothing typed is saved anywhere (no draft, no storage, no log):
 * it lives in this ViewModel until the application is sent, so going back and rotating keep it.
 * The `apply-start` beacon is sent once, when the form really opens for a course that takes applications.
 */
class ApplyViewModel(
    private val courseId: String,
    private val account: Account,
    private val catalog: PublicCatalog,
    private val applications: Applications,
    private val legal: suspend () -> LegalVersions,
    private val actions: UserActions,
    today: () -> LocalDate = { Apply.today() },
) : ViewModel() {
    private val _state = MutableStateFlow(ApplyUiState(today = today()))
    val state: StateFlow<ApplyUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.update { it.copy(course = LoadState.Loading) }
        viewModelScope.launch {
            try {
                val course = catalog.course(courseId)
                _state.update {
                    it.copy(
                        course = LoadState.Ready(course),
                        closed = !course.card.acceptingApplications,
                        form = Apply.fillGuardian(it.form, account),
                    )
                }
                if (course.card.acceptingApplications) {
                    // "Başvuruya başladı" in the kurum stats: counted when the form really opens. Anonymous, never waited for, never shown.
                    launch { actions.beaconApplyStart(courseId) }
                    loadVersions()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.update { it.copy(course = if (e.status == 404) LoadState.NotFound else LoadState.Failed(e.toErrorText())) }
            } catch (e: ApiException) {
                _state.update { it.copy(course = LoadState.Failed(e.toErrorText())) }
            }
        }
    }

    fun loadVersions() {
        _state.update { it.copy(versions = VersionsLoad.Loading) }
        viewModelScope.launch { fetchVersions() }
    }

    private suspend fun fetchVersions() {
        try {
            val v = legal()
            _state.update { it.copy(versions = VersionsLoad.Ready(v)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _state.update { it.copy(versions = VersionsLoad.Failed) }
        }
    }

    // ---- the answers ----

    /** Changes the form; blocks that went away take their consent with them, and after Devam the step's checks run again. */
    private fun edit(change: (ApplyForm) -> ApplyForm) {
        _state.update { s ->
            val rules = s.rules ?: return@update s
            val form = Apply.settle(change(s.form), rules.type, s.today)
            val errors = if (s.attempted) Apply.validateStep(form, rules, s.today, s.step) else s.errors
            s.copy(form = form, errors = errors, apiField = null, duplicate = false)
        }
    }

    /** Kendim fills from the account and locks; the others start empty (no saved applicant profiles exist). */
    fun setRelationship(value: ApplicationRelationship) {
        val before = _state.value.form.relationship
        if (value == before) return
        edit { f ->
            val changed = f.copy(relationship = value)
            when {
                value == ApplicationRelationship.SELF -> Apply.fillSelf(changed, account)
                before == ApplicationRelationship.SELF -> Apply.clearApplicant(changed)
                else -> changed
            }
        }
        _state.update { s ->
            val birth = account.birthDate.takeIf { value == ApplicationRelationship.SELF }
            s.copy(day = birth?.dayOfMonth, month = birth?.monthValue, year = birth?.year)
        }
    }

    fun setFirstName(v: String) = edit { it.copy(firstName = v.take(NAME_MAX)) }

    fun setLastName(v: String) = edit { it.copy(lastName = v.take(NAME_MAX)) }

    fun setBirthDate(day: Int?, month: Int?, year: Int?) {
        _state.update { it.copy(day = day, month = month, year = year) }
        edit { it.copy(birthDate = birthDateIso(day, month, year)) }
    }

    fun setGender(v: ApplicantGender) = edit { it.copy(gender = v) }

    fun setGrade(v: Int) = edit { it.copy(grade = v) }

    fun setPhone(v: String) = edit { it.copy(phone = v.take(ApplyLimits.PHONE)) }

    fun setGuardianFirstName(v: String) = edit { it.copy(guardianFirstName = v.take(NAME_MAX)) }

    fun setGuardianLastName(v: String) = edit { it.copy(guardianLastName = v.take(NAME_MAX)) }

    fun setGuardianPhone(v: String) = edit { it.copy(guardianPhone = v.take(ApplyLimits.PHONE)) }

    fun setGuardianRelationship(v: GuardianRelationship) = edit { it.copy(guardianRelationship = v) }

    fun setNotes(v: String) = edit { it.copy(notes = v.take(ApplyLimits.NOTES)) }

    fun setHeight(v: String) = edit { it.copy(height = v.take(HEIGHT_CHARS)) }

    fun setWeight(v: String) = edit { it.copy(weight = v.take(WEIGHT_CHARS)) }

    fun setSupportNeeds(v: Boolean) = edit { it.copy(hasSupportNeeds = v) }

    fun setSupportText(v: String) = edit { it.copy(supportNeedsText = v.take(ApplyLimits.SUPPORT_TEXT)) }

    fun setPrivacyConsent(v: Boolean) = edit { it.copy(privacyConsent = v) }

    fun setGuardianConsent(v: Boolean) = edit { it.copy(guardianConsent = v) }

    fun setHealthConsent(v: Boolean) = edit { it.copy(healthConsent = v) }

    fun setWarningsAck(v: Boolean) = edit { it.copy(warningsAck = v) }

    // ---- the steps ----

    /** Goes to a step; the messages of the step before are cleared. */
    fun go(step: ApplyStep) {
        _state.update { s ->
            if (step !in s.steps) s else s.copy(step = step, attempted = false, errors = emptyMap(), apiField = null, banner = null, duplicate = false)
        }
    }

    fun back() {
        val s = _state.value
        s.steps.getOrNull(s.index - 1)?.let { go(it) }
    }

    /** Devam checks only the fields of the step on screen; the last step sends. */
    fun next() {
        val s = _state.value
        val rules = s.rules ?: return
        if (s.busy) return
        if (s.isLast) {
            submit()
            return
        }
        val errors = Apply.validateStep(s.form, rules, s.today, s.step)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(attempted = true, errors = errors, apiField = null, banner = null, duplicate = false) }
            return
        }
        s.steps.getOrNull(s.index + 1)?.let { go(it) }
    }

    fun dismissBanner() = _state.update { it.copy(banner = null) }

    private fun submit() {
        val s = _state.value
        val rules = s.rules ?: return
        if (s.busy) return
        val all = Apply.validate(s.form, rules, s.today)
        if (all.isNotEmpty()) {
            // The first step (in order) that still has a wrong field: normally this one; an earlier one when a change made after it broke a rule
            val bad = s.steps.firstOrNull { step -> Apply.fieldsOf(step).any { it in all } } ?: s.step
            _state.update { it.copy(step = bad, attempted = true, errors = all.filterKeys { f -> f in Apply.fieldsOf(bad) }, apiField = null, banner = null, duplicate = false) }
            return
        }
        _state.update { it.copy(busy = true, banner = null, duplicate = false, apiField = null) }
        viewModelScope.launch {
            try {
                if (_state.value.versions !is VersionsLoad.Ready) fetchVersions()
                val versions = (_state.value.versions as? VersionsLoad.Ready)?.versions
                if (versions == null) {
                    _state.update { it.copy(busy = false, banner = ErrorText.Plain(R.string.apply_versions_failed)) }
                    return@launch
                }
                val created = applications.submit(account.id, Apply.buildRequest(s.form, rules, versions, s.today))
                _state.update { it.copy(busy = false, sentId = created.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { fail(it.copy(busy = false), e) }
                // A text changed while the form was open: take the new versions so the person can tick the boxes again
                if ((e as? ApiError)?.code == "LEGAL_VERSION_OUTDATED") fetchVersions()
            }
        }
    }

    /** Puts the answer of the API where it belongs: a changed legal text, a duplicate, a closed course, a field, or the top of the step. */
    private fun fail(s: ApplyUiState, e: ApiException): ApplyUiState {
        val code = (e as? ApiError)?.code.orEmpty()
        return when (code) {
            "LEGAL_VERSION_OUTDATED" -> s.copy(
                form = s.form.copy(privacyConsent = false, guardianConsent = false, healthConsent = false),
                banner = ErrorText.Plain(R.string.apply_outdated),
            )
            "DUPLICATE_APPLICATION" -> s.copy(duplicate = true)
            "COURSE_NOT_ACCEPTING_APPLICATIONS" -> s.copy(closed = true)
            "COURSE_NOT_FOUND" -> s.copy(course = LoadState.NotFound)
            else -> {
                val field = Apply.fieldForErrorCode(code, s.form, s.minor)
                if (field == null) {
                    s.copy(banner = e.toErrorText())
                } else {
                    // The words sit at the field, so the form goes to the step that holds it
                    val owner = Apply.stepOf(field)
                    s.copy(step = if (owner in s.steps) owner else s.step, attempted = true, errors = emptyMap(), apiField = ApiFieldError(field, e.toErrorText()))
                }
            }
        }
    }
}

/** "250" cm and "120,5" kg: no more characters fit, as on the web. */
private const val HEIGHT_CHARS = 3
private const val WEIGHT_CHARS = 5
