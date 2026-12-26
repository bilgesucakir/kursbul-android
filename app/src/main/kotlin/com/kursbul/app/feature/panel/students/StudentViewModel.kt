package com.kursbul.app.feature.panel.students

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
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
data class EnrolmentEdit(val id: String, val startDate: String, val firstDues: String, val amount: String, @StringRes val error: Int? = null)

data class StudentState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val failed: Boolean = false,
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
    val ending: Enrolment? = null,
    val endDate: String = "",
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
                _state.update { it.copy(loading = false, notFound = missing, failed = !missing) }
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

    private fun act(done: StudentNotice, block: suspend () -> Unit) {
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
                _state.update { it.copy(notice = StudentNotice(studentErrorRes(e), false)) }
            } finally {
                _state.update { it.copy(working = false, ending = null, edit = if (it.notice?.ok == true) null else it.edit) }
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
    fun addStart(v: String) = _state.update { it.copy(addStart = v) }

    fun enrol() {
        val s = _state.value
        val course = s.addCourse ?: return
        if (!StudentForms.startDateOk(s.addStart, today())) {
            _state.update { it.copy(notice = StudentNotice(R.string.pstu_err_start, false)) }
            return
        }
        act(StudentNotice(R.string.pstu_added, true)) {
            val keep = s.addKeep && s.courses.any { it.id == course && it.hasActiveDiscount }
            api.enrol(providerId, studentId, EnrolRequest(course, s.addStart.ifEmpty { null }, if (keep) true else null))
            _state.update { it.copy(addCourse = null, addStart = "", addKeep = false) }
        }
    }

    fun askEnd(e: Enrolment?) = _state.update { it.copy(ending = e, endDate = "") }
    fun endDate(v: String) = _state.update { it.copy(endDate = v) }
    fun confirmEnd() {
        val e = _state.value.ending ?: return
        val date = _state.value.endDate.ifEmpty { null }
        act(StudentNotice(R.string.pstu_ended, true)) { api.endEnrolment(providerId, studentId, e.id, date) }
    }

    fun openEdit(e: Enrolment?) = _state.update {
        it.copy(edit = e?.let { x -> EnrolmentEdit(x.id, x.startDate, x.firstDuesPeriodStart.orEmpty(), x.personalAmount?.let { a -> amountText(a) }.orEmpty()) })
    }
    fun edit(v: EnrolmentEdit) = _state.update { it.copy(edit = v.copy(error = null)) }

    fun saveEdit() {
        val ed = _state.value.edit ?: return
        val e = _state.value.student?.enrolments?.firstOrNull { it.id == ed.id } ?: return
        if (ed.startDate.isEmpty() || !StudentForms.startDateOk(ed.startDate, today())) {
            _state.update { it.copy(edit = ed.copy(error = R.string.pstu_err_start)) }
            return
        }
        val amount: Double? = if (ed.amount.isBlank()) null else when (val r = DuesRules.parseAmount(ed.amount)) {
            is Result.Ok -> r.value
            is Result.Bad -> { _state.update { it.copy(edit = ed.copy(error = R.string.pstu_err_amount)) }; return }
        }
        if (amount != null && e.courseFree) {
            _state.update { it.copy(edit = ed.copy(error = R.string.pstu_err_amount_free)) }
            return
        }
        val body = JsonObject(mapOf(
            "startDate" to JsonPrimitive(ed.startDate),
            "firstDuesPeriodStart" to (ed.firstDues.ifEmpty { null }?.let { JsonPrimitive(it) } ?: JsonNull),
            "personalAmount" to (amount?.let { JsonPrimitive(it) } ?: JsonNull),
        ))
        act(StudentNotice(R.string.pstu_enrolment_saved, true)) { api.updateEnrolment(providerId, studentId, e.id, body) }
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
