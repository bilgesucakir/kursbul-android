package com.kursbul.app.feature.panel.students

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.EnrolRequest
import com.kursbul.core.api.Enrolment
import com.kursbul.core.api.Providers
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.api.StudentDetail
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.panel.DuesRules
import com.kursbul.core.panel.DuesRules.Result
import com.kursbul.core.panel.StudentFieldProblem
import com.kursbul.core.panel.StudentForms
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class StudentNotice(@StringRes val text: Int, val ok: Boolean)

/** One enrolment being edited: start date, first dues period and the personal amount (as typed). */
data class EnrolmentEdit(val id: String, val startDate: String, val firstDues: String, val amount: String, val field: EnrolmentField? = null, @StringRes val error: Int? = null)

enum class EnrolmentField { START, FIRST_DUES, AMOUNT }

data class StudentState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    val student: StudentDetail? = null,
    val form: StudentForms.Form = StudentForms.Form(),
    val saved: StudentForms.Form = StudentForms.Form(),
    val errors: Map<String, StudentFieldProblem> = emptyMap(),
    val apiField: String? = null,
    @StringRes val apiText: Int? = null,
    val saving: Boolean = false,
    val stale: Boolean = false,
    val notice: StudentNotice? = null,
    val working: Boolean = false,
    val courses: List<PanelCourse> = emptyList(),
    val addCourse: String? = null,
    val addStart: String = "",
    val addKeep: Boolean = false,
    @StringRes val addError: Int? = null,
    val ending: Enrolment? = null,
    val endDate: String = "",
    @StringRes val endError: Int? = null,
    val edit: EnrolmentEdit? = null,
    val askDelete: Boolean = false,
    val deleted: Boolean = false,
) {
    val dirty: Boolean get() = student != null && form != saved
}

/** Kurum › Öğrenciler › a student (web StudentView). Writes need STUDENT_MANAGEMENT; the API answers 403 otherwise. */
class StudentViewModel(
    private val providerId: String,
    private val studentId: String,
    private val api: StudentAdmin,
    private val providers: Providers,
    created: Boolean = false,
) : ViewModel() {
    private val _state = MutableStateFlow(StudentState())

    /** Set when something was saved, so the list reloads on the way back. */
    var changed: Boolean = false
        private set
    val state: StateFlow<StudentState> = _state.asStateFlow()

    init {
        load(if (created) StudentNotice(R.string.pstu_created, true) else null)
        if (created) changed = true
        viewModelScope.launch {
            runCatching { providers.courses(providerId).items.filter { it.status != "ARCHIVED" } }.getOrNull()?.let { c -> _state.update { it.copy(courses = c) } }
        }
    }

    fun retry() = load()

    private fun load(keepNotice: StudentNotice? = null) {
        _state.update { it.copy(loading = it.student == null, failed = false) }
        viewModelScope.launch {
            try {
                show(api.get(providerId, studentId), keepNotice)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val missing = (e as? ApiError)?.status == 404
                _state.update { it.copy(loading = false, notFound = missing, failed = !missing, loadError = e.toPanelErrorText()) }
            }
        }
    }

    private fun show(s: StudentDetail, notice: StudentNotice?) {
        val f = StudentForms.fromStudent(s)
        _state.update {
            it.copy(loading = false, student = s, form = f, saved = f, errors = emptyMap(), apiField = null, apiText = null, stale = false, notice = notice)
        }
    }

    /** After an enrolment change: the new student, but what is typed in the form stays. */
    private suspend fun refreshKeepingForm(notice: StudentNotice) {
        val s = api.get(providerId, studentId)
        _state.update {
            val fresh = StudentForms.fromStudent(s)
            it.copy(student = s, saved = fresh, form = if (it.dirty) it.form.copy(version = s.version) else fresh, notice = notice)
        }
    }

    fun change(f: StudentForms.Form) = _state.update { it.copy(form = f, errors = emptyMap(), apiField = null, apiText = null) }
    fun discard() = _state.update { it.copy(form = it.saved, errors = emptyMap()) }
    fun reloadStale() = load(StudentNotice(R.string.pstu_reloaded, true))

    fun save() {
        val s = _state.value
        if (s.saving) return
        val errors = StudentForms.validate(s.form, today())
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, notice = StudentNotice(R.string.validation_fix_fields, false)) }
            return
        }
        _state.update { it.copy(saving = true, notice = null) }
        viewModelScope.launch {
            try {
                show(api.update(providerId, studentId, StudentForms.updateRequest(s.form)), StudentNotice(R.string.pstu_saved, true))
                _state.update { it.copy(saving = false) }
                changed = true
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val code = (e as? ApiError)?.code
                if (code == "STALE_VERSION") _state.update { it.copy(saving = false, stale = true) }
                else _state.update { it.copy(saving = false, apiField = code?.let { c -> StudentForms.fieldForCode(c, s.form) }, apiText = studentErrorRes(e), notice = StudentNotice(studentErrorRes(e), false)) }
            }
        }
    }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    /** [atField] puts a refusal next to its field; when it returns null the refusal is said at the top of the page. */
    private fun act(done: StudentNotice, atField: (code: String?, text: Int) -> ((StudentState) -> StudentState)? = { _, _ -> null }, block: suspend () -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, notice = null) }
        viewModelScope.launch {
            try {
                block()
                refreshKeepingForm(done)
                changed = true
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val text = studentErrorRes(e)
                val put = atField((e as? ApiError)?.code, text)
                _state.update { put?.invoke(it) ?: it.copy(notice = StudentNotice(text, false), ending = null) }
            } finally {
                _state.update { if (it.notice?.ok == true) it.copy(working = false, ending = null, edit = null) else it.copy(working = false) }
            }
        }
    }

    fun toggleStatus() {
        val s = _state.value.student ?: return
        val to = if (s.status == "ACTIVE") "PASSIVE" else "ACTIVE"
        act(StudentNotice(if (to == "PASSIVE") R.string.pstu_made_passive else R.string.pstu_made_active, true)) { api.setStatus(providerId, studentId, to) }
    }

    fun pickCourse(id: String?) = _state.update { it.copy(addCourse = id, addKeep = false) }
    fun addKeep(on: Boolean) = _state.update { it.copy(addKeep = on) }
    fun addStart(v: String) = _state.update { it.copy(addStart = v, addError = null) }

    fun enrol() {
        val s = _state.value
        val course = s.addCourse ?: return
        if (!StudentForms.startDateOk(s.addStart, today())) {
            _state.update { it.copy(addError = R.string.pstu_err_start) }
            return
        }
        act(StudentNotice(R.string.pstu_added, true), atField = { code, text -> if (code == "INVALID_START_DATE") ({ it.copy(addError = text) }) else null }) {
            val keep = s.addKeep && s.courses.any { it.id == course && it.hasActiveDiscount }
            api.enrol(providerId, studentId, EnrolRequest(course, s.addStart.ifEmpty { null }, if (keep) true else null))
            _state.update { it.copy(addCourse = null, addStart = "", addKeep = false) }
        }
    }

    fun askEnd(e: Enrolment?) = _state.update { it.copy(ending = e, endDate = "", endError = null) }
    fun endDate(v: String) = _state.update { it.copy(endDate = v, endError = null) }
    fun confirmEnd() {
        val e = _state.value.ending ?: return
        val date = _state.value.endDate.ifEmpty { null }
        if (date != null && (date > today().toString() || date < e.startDate)) {
            _state.update { it.copy(endError = R.string.pstu_err_end) }
            return
        }
        act(StudentNotice(R.string.pstu_ended, true), atField = { code, text -> if (code == "INVALID_END_DATE") ({ it.copy(endError = text) }) else null }) { api.endEnrolment(providerId, studentId, e.id, date) }
    }

    fun openEdit(e: Enrolment?) = _state.update {
        it.copy(edit = e?.let { x -> EnrolmentEdit(x.id, x.startDate, x.firstDuesPeriodStart.orEmpty(), x.personalAmount?.let { a -> amountText(a) }.orEmpty()) })
    }
    fun edit(v: EnrolmentEdit) = _state.update { it.copy(edit = v.copy(field = null, error = null)) }

    /** "Kişisel ücreti kaldır": the course's own price is used again. */
    fun removeAmount() {
        _state.update { it.copy(edit = it.edit?.copy(amount = "")) }
        saveEdit(R.string.pstu_amount_removed)
    }

    fun saveEdit(@StringRes done: Int = R.string.pstu_enrolment_saved) {
        val ed = _state.value.edit ?: return
        val e = _state.value.student?.enrolments?.firstOrNull { it.id == ed.id } ?: return
        if (ed.startDate.isEmpty() || !StudentForms.startDateOk(ed.startDate, today())) {
            _state.update { it.copy(edit = ed.copy(field = EnrolmentField.START, error = R.string.pstu_err_start)) }
            return
        }
        val amount: Double? = if (ed.amount.isBlank()) null else when (val r = DuesRules.parseAmount(ed.amount)) {
            is Result.Ok -> r.value
            is Result.Bad -> {
                val text = if (r.problem == DuesRules.AmountProblem.RANGE) R.string.pdu_amount_range else R.string.pdu_amount_invalid
                _state.update { it.copy(edit = ed.copy(field = EnrolmentField.AMOUNT, error = text)) }
                return
            }
        }
        if (amount != null && e.courseFree) {
            _state.update { it.copy(edit = ed.copy(field = EnrolmentField.AMOUNT, error = R.string.pstu_err_amount_free)) }
            return
        }
        val body = JsonObject(mapOf(
            "startDate" to JsonPrimitive(ed.startDate),
            "firstDuesPeriodStart" to (ed.firstDues.ifEmpty { null }?.let { JsonPrimitive(it) } ?: JsonNull),
            "personalAmount" to (amount?.let { JsonPrimitive(it) } ?: JsonNull),
        ))
        act(StudentNotice(done, true), atField = { code, text ->
            val field = when (code) {
                "PERSONAL_AMOUNT_ON_FREE_COURSE", "VALIDATION_FAILED" -> EnrolmentField.AMOUNT
                "INVALID_START_DATE" -> EnrolmentField.START
                "INVALID_FIRST_DUES_PERIOD" -> EnrolmentField.FIRST_DUES
                else -> null
            }
            if (field != null) ({ it.copy(edit = it.edit?.copy(field = field, error = text)) }) else null
        }) { api.updateEnrolment(providerId, studentId, e.id, body) }
    }

    fun askDelete(open: Boolean) = _state.update { it.copy(askDelete = open) }
    fun confirmDelete() {
        if (_state.value.working) return
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                api.remove(providerId, studentId)
                changed = true
                _state.update { it.copy(working = false, askDelete = false, deleted = true) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(working = false, askDelete = false, notice = StudentNotice(studentErrorRes(e), false)) }
            }
        }
    }

    private fun amountText(a: Double): String =
        if (a % 1.0 == 0.0) a.toLong().toString() else String.format(java.util.Locale.ROOT, "%.2f", a).replace('.', ',')
}
