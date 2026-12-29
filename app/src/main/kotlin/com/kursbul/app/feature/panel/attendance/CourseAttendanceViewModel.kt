package com.kursbul.app.feature.panel.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.withMore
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
import com.kursbul.core.panel.Lesson
import com.kursbul.core.panel.LessonRules
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AttendanceNotice { SAVED, DELETED, STALE, NOT_FOUND }

/** Yoklamas looked through for the one that already has a time; a course has only a few on one day. */
private const val SAME_DAY = 50

/** The yoklamas of one week, to know which lessons already have one. */
private const val ONE_WEEK = 100

/** "Hangi dersin yoklaması?": one week of the course's program at a time. */
data class LessonPick(
    val weeks: List<LocalDate>,
    val week: LocalDate,
    val lessons: List<Lesson>,
    /** The yoklamas of the week by lesson ([Lesson.key]). */
    val taken: Map<String, AttendanceSummary> = emptyMap(),
    /** "Programda olmayan ders": only its day is asked. */
    val extra: Boolean = false,
)

/** The open yoklama form: a new one ([session] null) or an existing one. */
data class AttendanceForm(
    val session: AttendanceSession? = null,
    val date: String = "",
    val time: String = "",
    val rows: List<AttendanceRules.Row> = emptyList(),
    val loading: Boolean = true,
    val rosterError: ErrorText? = null,
    val timeProblem: AttendanceRules.TimeProblem? = null,
    val timeTaken: Boolean = false,
    /** The yoklama that already has this time, so it can be opened from the message. */
    val existing: AttendanceSummary? = null,
    val notesTooLong: Set<String> = emptySet(),
    val askDelete: Boolean = false,
    /** Open for a new yoklama, and for an existing one while its lesson is changed. */
    val picker: LessonPick? = null,
)

data class CourseAttendanceState(
    val items: List<AttendanceSummary> = emptyList(),
    /** The last page on screen, from 0. */
    val page: Int = 0,
    val totalPages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    /** The chosen dates, both included; empty for no limit. */
    val from: String = "",
    val to: String = "",
    val students: List<StudentSummary> = emptyList(),
    val student: String? = null,
    val summary: AttendanceCounts? = null,
    val form: AttendanceForm? = null,
    val busy: Boolean = false,
    val notice: AttendanceNotice? = null,
    val error: ErrorText? = null,
) {
    val filtered: Boolean get() = student != null || from.isNotEmpty() || to.isNotEmpty()

    /** No yoklama at all: nothing to download. */
    val none: Boolean get() = !loading && !failed && !filtered && items.isEmpty()
}

/** Course › Yoklama (web CourseAttendanceTab + CourseAttendanceFormTab): the yoklamas, newest first, and the form to take or fix one. */
class CourseAttendanceViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: Attendance,
    private val members: CourseMembers,
    private val slots: List<ScheduleSlot>,
    /** The first and last day of the course; no lesson is offered outside them. */
    start: LocalDate?,
    end: LocalDate?,
    /** Off for an archived course. The tab is hidden on plans without Yoklama. */
    val canWrite: Boolean,
    /** Opened from a row of the student page: that yoklama opens once. */
    openSession: String? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(CourseAttendanceState())
    val state: StateFlow<CourseAttendanceState> = _state.asStateFlow()
    private var listJob: Job? = null
    private var rosterJob: Job? = null
    private var takenJob: Job? = null
    private val lessons = LessonRules(slots, start, end)
    val hasProgram: Boolean get() = slots.isNotEmpty()

    init {
        load(0)
        openSession?.let { open(it) }
        viewModelScope.launch {
            val s = runCatching { members.students(providerId, courseId).items }.getOrDefault(emptyList())
            _state.update { it.copy(students = s) }
        }
    }

    fun retry() = load(_state.value.page)

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (listJob?.isActive == true || s.page + 1 >= s.totalPages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        listJob = viewModelScope.readMore(
            read = { api.list(providerId, courseId, s.student, s.page + 1, from = s.from.ifEmpty { null }, to = s.to.ifEmpty { null }) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(items = it.items.withMore(next.items) { row -> row.id }, page = s.page + 1, totalPages = next.totalPages, more = MoreState.IDLE) }
        }
    }

    fun onResumed() { if (_state.value.form == null && !_state.value.loading) load(_state.value.page, quiet = true) }

    fun pickStudent(id: String?) {
        _state.update { it.copy(student = id, summary = null) }
        load(0)
    }

    fun pickDates(from: String, to: String) {
        _state.update { it.copy(from = from, to = to, summary = null) }
        load(0)
    }
    fun clearFilters() {
        _state.update { it.copy(student = null, from = "", to = "", summary = null) }
        load(0)
    }
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearError() = _state.update { it.copy(error = null) }

    private fun load(page: Int, quiet: Boolean = false) {
        listJob?.cancel()
        _state.update { if (quiet) it.copy(more = MoreState.IDLE) else it.copy(loading = true, failed = false, more = MoreState.IDLE) }
        val student = _state.value.student
        val from = _state.value.from.ifEmpty { null }
        val to = _state.value.to.ifEmpty { null }
        listJob = viewModelScope.launch {
            try {
                val res = readPages(page + 1, { row -> row.id }) { n -> api.list(providerId, courseId, student, n, from = from, to = to) }
                _state.update { it.copy(items = res.items, page = res.page, totalPages = res.totalPages, loading = false, failed = false) }
                val sum = student?.let { runCatching { api.summary(providerId, courseId, it, from, to) }.getOrNull() }
                _state.update { it.copy(summary = sum) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = !quiet, loadError = e.toPanelErrorText()) }
            }
        }
    }

    // ---- the form ----

    fun newYoklama() {
        val week = lessons.latest()?.let { LessonRules.monday(LocalDate.parse(it.date)) } ?: lessons.weeks().first()
        _state.update { it.copy(form = AttendanceForm(loading = false, picker = pickerFor(week)), notice = null, error = null) }
        if (hasProgram) loadTaken(choose = true) else pickDay(AttendanceRules.now().first)
    }

    private fun pickerFor(week: LocalDate) =
        LessonPick(weeks = (lessons.weeks() + week).distinct().sortedDescending(), week = week, lessons = lessons.ofWeek(week), extra = !hasProgram)

    private fun editPicker(change: (LessonPick) -> LessonPick) = _state.update { s -> s.copy(form = s.form?.let { it.copy(picker = it.picker?.let(change)) }) }

    fun showWeek(week: LocalDate) {
        editPicker { it.copy(week = week, lessons = lessons.ofWeek(week), taken = emptyMap()) }
        loadTaken(choose = false)
    }

    /** Which lessons of the week have a yoklama; then, for a new one, the last lesson that started and has none is chosen. */
    private fun loadTaken(choose: Boolean) {
        val f = _state.value.form ?: return
        val week = f.picker?.week ?: return
        takenJob?.cancel()
        takenJob = viewModelScope.launch {
            val there = try {
                api.list(providerId, courseId, null, 0, size = ONE_WEEK, from = week.toString(), to = week.plusDays(6).toString()).items
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                emptyList() // only a hint: a second yoklama for a lesson is refused on save, which names the first
            }
            val taken = there.filter { it.id != f.session?.id }.associateBy { Lesson.key(it.heldDate, AttendanceRules.shortTime(it.heldTime)) }
            editPicker { if (it.week == week) it.copy(taken = taken) else it }
            val now = _state.value.form
            if (choose && now != null && now.date.isEmpty()) now.picker?.lessons?.lastOrNull { it.started && it.key !in taken }?.let(::pickLesson)
        }
    }

    fun pickLesson(l: Lesson) {
        editPicker { it.copy(extra = false) }
        setWhen(l.date, l.time)
    }

    fun toggleExtra() {
        val open = _state.value.form?.picker?.extra != true
        editPicker { it.copy(extra = open) }
        if (open) pickDay(AttendanceRules.now().first)
    }

    /** A lesson outside the program: its time is the moment of taking. */
    fun pickDay(date: String) {
        if (date.isNotEmpty()) setWhen(date, AttendanceRules.now().second)
    }

    /** "Dersi değiştir" on an open yoklama; pressed again it closes. */
    fun changeLesson() {
        val f = _state.value.form ?: return
        if (f.picker != null) { _state.update { it.copy(form = f.copy(picker = null)) }; return }
        val week = runCatching { LessonRules.monday(LocalDate.parse(f.date)) }.getOrNull() ?: return
        _state.update { it.copy(form = f.copy(picker = pickerFor(week))) }
        loadTaken(choose = false)
    }

    fun open(item: AttendanceSummary) = open(item.id, item.heldDate, AttendanceRules.shortTime(item.heldTime))

    private fun open(id: String, date: String = "", time: String = "") {
        _state.update { it.copy(form = AttendanceForm(date = date, time = time), notice = null, error = null) }
        viewModelScope.launch {
            try {
                val s = api.get(providerId, courseId, id)
                setSession(s)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val nf = e is ApiError && e.status == 404
                _state.update { it.copy(form = null, notice = if (nf) AttendanceNotice.NOT_FOUND else null, error = if (nf) null else e.toPanelErrorText()) }
                if (nf) load(_state.value.page, quiet = true)
            }
        }
    }

    private fun setSession(s: AttendanceSession) = _state.update {
        it.copy(form = AttendanceForm(session = s, date = s.heldDate, time = AttendanceRules.shortTime(s.heldTime), rows = AttendanceRules.fromEntries(s.entries), loading = false))
    }

    fun close() = _state.update { it.copy(form = null, error = null) }

    private fun setWhen(date: String, time: String) {
        val f = _state.value.form ?: return
        val dayChanged = date != f.date
        _state.update { it.copy(form = f.copy(date = date, time = time, timeProblem = AttendanceRules.check(date, time), timeTaken = false, existing = null)) }
        // a new yoklama follows the roster of the chosen day; an existing one keeps its own list
        if (f.session == null && dayChanged && AttendanceRules.heldAt(date, time.ifBlank { "12:00" }) != null) loadRoster(keep = true)
    }

    fun retryRoster() = loadRoster(keep = true)

    private fun loadRoster(keep: Boolean) {
        val f = _state.value.form ?: return
        val at = AttendanceRules.heldAt(f.date, f.time.ifBlank { "12:00" }) ?: return
        rosterJob?.cancel()
        _state.update { s -> s.copy(form = s.form?.copy(loading = true, rosterError = null)) }
        rosterJob = viewModelScope.launch {
            try {
                val r = api.roster(providerId, courseId, at)
                _state.update { s -> s.copy(form = s.form?.let { it.copy(rows = if (keep) AttendanceRules.merge(it.rows, r.students) else AttendanceRules.fromRoster(r.students), loading = false) }) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { s -> s.copy(form = s.form?.copy(loading = false, rosterError = e.toPanelErrorText())) }
            }
        }
    }

    fun toggle(studentId: String, present: Boolean) = editRows { rows -> rows.map { if (it.studentId == studentId) it.copy(present = present) else it } }
    fun setAll(present: Boolean) = editRows { rows -> rows.map { it.copy(present = present) } }
    fun editNote(studentId: String, note: String) {
        editRows { rows -> rows.map { if (it.studentId == studentId) it.copy(note = note.take(AttendanceRules.NOTE_MAX)) else it } }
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
        _state.update { it.copy(busy = true, notice = null, error = null) }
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
                    code == "ATTENDANCE_ALREADY_EXISTS" -> {
                        _state.update { st -> st.copy(busy = false, form = st.form?.copy(timeTaken = true)) }
                        val there = runCatching { api.list(providerId, courseId, null, 0, size = SAME_DAY, from = f.date, to = f.date).items }.getOrNull()
                            ?.firstOrNull { AttendanceRules.shortTime(it.heldTime) == f.time && it.id != f.session?.id }
                        _state.update { st -> st.copy(form = st.form?.copy(existing = there)) }
                    }
                    code == "ATTENDANCE_TIME_INVALID" -> _state.update { st -> st.copy(busy = false, form = st.form?.copy(timeProblem = AttendanceRules.TimeProblem.INVALID)) }
                    (e as? ApiError)?.status == 409 && f.session != null -> {
                        _state.update { it.copy(busy = false, notice = AttendanceNotice.STALE) }
                        runCatching { api.get(providerId, courseId, f.session.id) }.getOrNull()?.let { setSession(it) }
                    }
                    else -> _state.update { it.copy(busy = false, error = e.toPanelErrorText()) }
                }
            }
        }
    }

    fun askDelete() = _state.update { s -> s.copy(form = s.form?.copy(askDelete = true)) }
    fun cancelDelete() = _state.update { s -> s.copy(form = s.form?.copy(askDelete = false)) }
    fun confirmDelete() {
        val s = _state.value.form?.session ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null, error = null) }
        viewModelScope.launch {
            try {
                api.delete(providerId, courseId, s.id)
                _state.update { it.copy(busy = false, form = null, notice = AttendanceNotice.DELETED) }
                load(_state.value.page, quiet = true)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { st -> st.copy(busy = false, form = st.form?.copy(askDelete = false), error = e.toPanelErrorText()) }
            }
        }
    }
}
