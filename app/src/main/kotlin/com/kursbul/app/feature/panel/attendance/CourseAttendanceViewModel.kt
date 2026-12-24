package com.kursbul.app.feature.panel.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.Attendance
import com.kursbul.core.api.AttendanceCounts
import com.kursbul.core.api.AttendanceCreateRequest
import com.kursbul.core.api.AttendanceSession
import com.kursbul.core.api.AttendanceSummary
import com.kursbul.core.api.AttendanceUpdateRequest
import com.kursbul.core.api.CourseMembers
import com.kursbul.core.api.StudentSummary
import com.kursbul.core.model.ScheduleSlot
import com.kursbul.core.panel.AttendanceRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AttendanceNotice { SAVED, DELETED, FAILED, STALE, EXISTS, PLAN, NOT_FOUND }

/** The open yoklama form: a new one ([session] null) or an existing one. */
data class AttendanceForm(
    val session: AttendanceSession? = null,
    val date: String = "",
    val time: String = "",
    val rows: List<AttendanceRules.Row> = emptyList(),
    val loading: Boolean = true,
    val rosterFailed: Boolean = false,
    val timeProblem: AttendanceRules.TimeProblem? = null,
    val timeTaken: Boolean = false,
    val notesTooLong: Set<String> = emptySet(),
    val askDelete: Boolean = false,
)

data class CourseAttendanceState(
    val items: List<AttendanceSummary> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val students: List<StudentSummary> = emptyList(),
    val student: String? = null,
    val summary: AttendanceCounts? = null,
    val form: AttendanceForm? = null,
    val busy: Boolean = false,
    val notice: AttendanceNotice? = null,
)

/** Course › Yoklama (web CourseAttendanceTab + CourseAttendanceFormTab): the yoklamas, newest first, and the form to take or fix one. */
class CourseAttendanceViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: Attendance,
    private val members: CourseMembers,
    val slots: List<ScheduleSlot>,
    /** Off for an archived course. The tab is hidden on plans without Yoklama. */
    val canWrite: Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(CourseAttendanceState())
    val state: StateFlow<CourseAttendanceState> = _state.asStateFlow()
    private var listJob: Job? = null
    private var rosterJob: Job? = null

    init {
        load(0)
        viewModelScope.launch {
            val s = runCatching { members.students(providerId, courseId).items }.getOrDefault(emptyList())
            _state.update { it.copy(students = s) }
        }
    }

    fun retry() = load(_state.value.page)
    fun goTo(page: Int) = load(page)
    fun onResumed() { if (_state.value.form == null && !_state.value.loading) load(_state.value.page, quiet = true) }

    fun pickStudent(id: String?) {
        _state.update { it.copy(student = id, summary = null) }
        load(0)
    }

    private fun load(page: Int, quiet: Boolean = false) {
        listJob?.cancel()
        if (!quiet) _state.update { it.copy(loading = true, failed = false) }
        val student = _state.value.student
        listJob = viewModelScope.launch {
            try {
                val res = api.list(providerId, courseId, student, page)
                _state.update { it.copy(items = res.items, page = res.page, totalPages = res.totalPages, loading = false, failed = false) }
                val sum = student?.let { runCatching { api.summary(providerId, courseId, it) }.getOrNull() }
                _state.update { it.copy(summary = sum) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, failed = !quiet) }
            }
        }
    }

    // ---- the form ----

    fun newYoklama() {
        val s = AttendanceRules.suggestions(slots).firstOrNull()
        val (d, t) = s?.let { it.date to it.time } ?: AttendanceRules.now()
        _state.update { it.copy(form = AttendanceForm(date = d, time = t), notice = null) }
        loadRoster(keep = false)
    }

    fun open(item: AttendanceSummary) {
        _state.update { it.copy(form = AttendanceForm(date = item.heldDate, time = AttendanceRules.shortTime(item.heldTime)), notice = null) }
        viewModelScope.launch {
            try {
                val s = api.get(providerId, courseId, item.id)
                setSession(s)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val nf = e is ApiError && e.status == 404
                _state.update { it.copy(form = null, notice = if (nf) AttendanceNotice.NOT_FOUND else AttendanceNotice.FAILED) }
                if (nf) load(_state.value.page, quiet = true)
            }
        }
    }

    private fun setSession(s: AttendanceSession) = _state.update {
        it.copy(form = AttendanceForm(session = s, date = s.heldDate, time = AttendanceRules.shortTime(s.heldTime), rows = AttendanceRules.fromEntries(s.entries), loading = false))
    }

    fun close() = _state.update { it.copy(form = null) }

    fun pickSuggestion(s: AttendanceRules.Suggestion) = setWhen(s.date, s.time)
    fun editDate(v: String) = setWhen(v, _state.value.form?.time.orEmpty())
    fun editTime(v: String) = setWhen(_state.value.form?.date.orEmpty(), v)

    private fun setWhen(date: String, time: String) {
        val f = _state.value.form ?: return
        val dayChanged = date != f.date
        _state.update { it.copy(form = f.copy(date = date, time = time, timeProblem = null, timeTaken = false)) }
        // a new yoklama follows the roster of the chosen day; an existing one keeps its own list
        if (f.session == null && dayChanged && AttendanceRules.heldAt(date, time.ifBlank { "12:00" }) != null) loadRoster(keep = true)
    }

    fun retryRoster() = loadRoster(keep = true)

    private fun loadRoster(keep: Boolean) {
        val f = _state.value.form ?: return
        val at = AttendanceRules.heldAt(f.date, f.time.ifBlank { "12:00" }) ?: return
        rosterJob?.cancel()
        _state.update { s -> s.copy(form = s.form?.copy(loading = true, rosterFailed = false)) }
        rosterJob = viewModelScope.launch {
            try {
                val r = api.roster(providerId, courseId, at)
                _state.update { s -> s.copy(form = s.form?.let { it.copy(rows = if (keep) AttendanceRules.merge(it.rows, r.students) else AttendanceRules.fromRoster(r.students), loading = false) }) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { s -> s.copy(form = s.form?.copy(loading = false, rosterFailed = true)) }
            }
        }
    }

    fun toggle(studentId: String, present: Boolean) = editRows { rows -> rows.map { if (it.studentId == studentId) it.copy(present = present) else it } }
    fun setAll(present: Boolean) = editRows { rows -> rows.map { it.copy(present = present) } }
    fun editNote(studentId: String, note: String) {
        editRows { rows -> rows.map { if (it.studentId == studentId) it.copy(note = note.take(AttendanceRules.NOTE_MAX + 50)) else it } }
        _state.update { s -> s.copy(form = s.form?.copy(notesTooLong = s.form.notesTooLong - studentId)) }
    }

    private fun editRows(change: (List<AttendanceRules.Row>) -> List<AttendanceRules.Row>) =
        _state.update { s -> s.copy(form = s.form?.let { it.copy(rows = change(it.rows)) }) }

    fun save() {
        val f = _state.value.form ?: return
        if (_state.value.busy || f.loading) return
        val problem = AttendanceRules.check(f.date, f.time)
        val long = f.rows.filter { AttendanceRules.noteTooLong(it.note) }.map { it.studentId }.toSet()
        if (problem != null || long.isNotEmpty()) {
            _state.update { it.copy(form = f.copy(timeProblem = problem, notesTooLong = long)) }
            return
        }
        val at = AttendanceRules.heldAt(f.date, f.time)!!
        val entries = AttendanceRules.toEntries(f.rows)
        _state.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                val s = f.session
                if (s == null) api.create(providerId, courseId, AttendanceCreateRequest(at, entries))
                else api.update(providerId, courseId, s.id, AttendanceUpdateRequest(at, entries, s.version))
                _state.update { it.copy(busy = false, form = null, notice = AttendanceNotice.SAVED) }
                load(if (s == null) 0 else _state.value.page, quiet = true)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val code = (e as? ApiError)?.code
                when {
                    code == "ATTENDANCE_ALREADY_EXISTS" -> _state.update { st -> st.copy(busy = false, form = st.form?.copy(timeTaken = true)) }
                    code == "ATTENDANCE_TIME_INVALID" -> _state.update { st -> st.copy(busy = false, form = st.form?.copy(timeProblem = AttendanceRules.TimeProblem.INVALID)) }
                    (e as? ApiError)?.status == 409 && f.session != null -> {
                        _state.update { it.copy(busy = false, notice = AttendanceNotice.STALE) }
                        runCatching { api.get(providerId, courseId, f.session.id) }.getOrNull()?.let { setSession(it) }
                    }
                    code == "PLAN_FEATURE_NOT_INCLUDED" -> _state.update { it.copy(busy = false, notice = AttendanceNotice.PLAN) }
                    else -> _state.update { it.copy(busy = false, notice = AttendanceNotice.FAILED) }
                }
            }
        }
    }

    fun askDelete() = _state.update { s -> s.copy(form = s.form?.copy(askDelete = true)) }
    fun cancelDelete() = _state.update { s -> s.copy(form = s.form?.copy(askDelete = false)) }
    fun confirmDelete() {
        val s = _state.value.form?.session ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                api.delete(providerId, courseId, s.id)
                _state.update { it.copy(busy = false, form = null, notice = AttendanceNotice.DELETED) }
                load(_state.value.page, quiet = true)
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { st -> st.copy(busy = false, form = st.form?.copy(askDelete = false), notice = AttendanceNotice.FAILED) }
            }
        }
    }
}
