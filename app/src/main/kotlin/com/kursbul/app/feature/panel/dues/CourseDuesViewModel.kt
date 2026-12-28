package com.kursbul.app.feature.panel.dues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.DuesCancelRequest
import com.kursbul.core.api.DuesCorrectRequest
import com.kursbul.core.api.DuesMultiPeriodRequest
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.DuesRecordRequest
import com.kursbul.core.api.DuesReminderRequest
import com.kursbul.core.api.DuesStaff
import com.kursbul.core.api.DuesStudent
import com.kursbul.core.api.DuesStudentsView
import com.kursbul.core.api.DuesWindow
import com.kursbul.core.api.DuesWindowRequest
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.DuesReminder
import com.kursbul.core.panel.DuesEntry
import com.kursbul.core.panel.DuesRules
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DuesNotice { SAVED, CORRECTED, CANCELLED, REMINDER_SAVED, REMINDER_REMOVED, WINDOW_SAVED, WINDOW_REMOVED }

/** The amount, paid-on day and note of a new payment or of a correction. */
data class DuesFields(
    val amount: String = "",
    val paidOn: String = "",
    val note: String = "",
    val amountProblem: DuesRules.AmountProblem? = null,
    val paidOnProblem: DuesRules.PaidOnProblem? = null,
    val noteTooLong: Boolean = false,
)

/** What is ticked and typed for one student and not saved yet; the fields hold for each of the [periods] (keys, oldest first). */
data class DuesDraft(
    val periods: List<String>,
    val fields: DuesFields,
    val tooMany: Boolean = false,
    /** Why the last save of this student was refused. */
    val error: ErrorText? = null,
)

/** One open payment: read, corrected ([correcting]) or cancelled ([cancelling], with a required reason). */
data class OpenRecord(
    val record: DuesRecord,
    val correcting: DuesFields? = null,
    val cancelling: Boolean = false,
    val reason: String = "",
    val reasonMissing: Boolean = false,
)

data class CourseDuesState(
    val billing: BillingPeriod? = null,
    /** The chosen term or lesson day; null for a course with its own calendar. */
    val period: String? = null,
    /** The last day of the term (PER_TERM only). */
    val periodEnd: String? = null,
    val view: DuesStudentsView? = null,
    /** The old payments of a course that became free. */
    val old: List<DuesRecord> = emptyList(),
    val today: String = "",
    val loading: Boolean = true,
    val failed: Boolean = false,
    val busy: Boolean = false,
    val notice: DuesNotice? = null,
    val savedStudents: Int = 0,
    val savedPeriods: Int = 0,
    /** How many students the last save could not take; the reason stands under each. */
    val refused: Int = 0,
    val fixFirst: Boolean = false,
    /** Why the last action failed: over the page, or inside the open window when there is one. */
    val error: ErrorText? = null,
    val loadError: ErrorText? = null,
    /** The chosen day or month is out of the allowed range. */
    val periodProblem: Boolean = false,
    /** Somebody chose another day or other months. */
    val periodPicked: Boolean = false,
    val onlyUnpaid: Boolean = false,
    val search: String = "",
    val nameDesc: Boolean = false,
    /** The group of periods chosen with the arrows; null = the one with today. */
    val moved: Int? = null,
    /** How many students stand on screen; the list grows while scrolling. */
    val shown: Int = StudentAdmin.LIST_SIZE,
    val drafts: Map<String, DuesDraft> = emptyMap(),
    /** The student somebody came for ("Aidat gir" on the Aidat page): first in the list. */
    val wanted: String? = null,
    val open: OpenRecord? = null,
    val reminderStart: Int = 1,
    val reminderEnd: Int = DEFAULT_REMINDER_END,
    val reminderOrder: Boolean = false,
    /** The reminder is being switched on: its days are open, nothing is saved yet. */
    val reminderOpen: Boolean = false,
    val windowStart: String = "",
    val windowEnd: String = "",
    val windowOpen: Boolean = false,
    val windowMissing: Boolean = false,
) {
    val students: List<DuesStudent> get() = view?.students.orEmpty()
    val groups: List<List<String>> by lazy { DuesEntry.groups(billing, students) }
    val group: Int by lazy { (moved ?: DuesEntry.currentGroup(billing, groups, today)).coerceIn(0, maxOf(0, groups.size - 1)) }
    val columns: List<String> get() = groups.getOrNull(group).orEmpty()

    /** Every student that fits the filter and the search, the [wanted] one first. */
    val matching: List<DuesStudent> by lazy {
        val word = search.trim().lowercase(TR)
        val names = Collator.getInstance(TR)
        val list = students
            .filter { s -> !onlyUnpaid || s.studentId in drafts || DuesEntry.hasUnpaid(billing, s, columns, today) }
            .filter { it.name.lowercase(TR).contains(word) }
            .sortedWith { a, b -> names.compare(a.name, b.name) * if (nameDesc) -1 else 1 }
        list.sortedByDescending { it.studentId == wanted }
    }
    val rows: List<DuesStudent> get() = matching.take(shown)

    /** Paid and unpaid for the period of today (or the chosen one), over all students. */
    val status: Pair<Int, Int> by lazy {
        val now = students.mapNotNull { DuesEntry.current(it, today, period) }
        now.count { it.paid != null }.let { it to now.size - it }
    }
    val earlierUnpaid: Int by lazy { DuesEntry.earlierUnpaid(billing, students, groups, group, today) }
    val narrowed: Boolean get() = onlyUnpaid || search.isNotBlank()

    /** What "Hepsini seç" ticks: only what is on screen. */
    val selectable: List<Pair<String, String>> get() = rows.flatMap { s -> DuesEntry.selectable(billing, s, columns, today).map { s.studentId to it } }
    val allPicked: Boolean get() = selectable.let { l -> l.isNotEmpty() && l.all { (id, key) -> key in drafts[id]?.periods.orEmpty() } }

    val draftPeriods: Int get() = drafts.values.sumOf { it.periods.size }

    /** An amount that cannot be read counts as 0 (it is refused on save). */
    val draftTotal: Double get() = drafts.values.sumOf { d -> ((DuesRules.parseAmount(d.fields.amount) as? DuesRules.Result.Ok)?.value ?: 0.0) * d.periods.size }
}

private val TR = Locale.forLanguageTag("tr")
private const val DEFAULT_REMINDER_END = 5

/**
 * Course › Aidat (web CourseDuesTab): the one place where payments are entered. Every student has their own periods; the paid ones are
 * ticked, the amount, day and note are typed per student, and one Kaydet saves them all. A payment opens to be corrected or cancelled.
 * Also the monthly payment reminder and the payment dates of a one-time price. Kursbul only keeps the list: nothing is charged.
 */
class CourseDuesViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: DuesStaff,
    val billing: BillingPeriod?,
    /** Off for an archived course; the tab is hidden on plans without Aidat. */
    val canWrite: Boolean,
    /** The payment to open at once (a row of the student page or of the Aidat page). */
    openRecord: String? = null,
    wanted: String? = null,
) : ViewModel() {
    val today = DuesRules.today()
    private val byTerm = billing == BillingPeriod.PER_TERM
    private val picksDay = DuesRules.picker(billing) == DuesRules.Picker.DATE

    /** Nobody chose months yet: the term that is running opens by itself when payments were entered for it. */
    private var termChosen = false
    private val _state = MutableStateFlow(
        CourseDuesState(
            billing = billing,
            period = if (byTerm) today.withDayOfMonth(1).toString() else today.toString().takeIf { picksDay },
            periodEnd = if (byTerm) DuesRules.endOfMonth(today.toString()) else null,
            today = today.toString(),
            wanted = wanted,
        ),
    )
    val state: StateFlow<CourseDuesState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        if (openRecord != null) openPayment(openRecord)
    }

    fun retry() = load()
    fun onResumed() {
        val s = _state.value
        if (!s.loading && !s.busy && s.drafts.isEmpty() && s.open == null) load(quiet = true)
    }

    private fun load(quiet: Boolean = false) {
        job?.cancel()
        if (!quiet) _state.update { it.copy(loading = true, failed = false, loadError = null) }
        job = viewModelScope.launch {
            try {
                var v = api.students(providerId, courseId, _state.value.period, _state.value.periodEnd)
                val day = v.today ?: today.toString()
                if (byTerm && !termChosen) {
                    val running = v.students.flatMap { it.periods }.find { p -> p.paid != null && p.start.orEmpty() < p.end.orEmpty() && p.start.orEmpty() <= day && p.end.orEmpty() >= day }
                    if (running != null && (running.start != _state.value.period || running.end != _state.value.periodEnd)) {
                        _state.update { it.copy(period = running.start, periodEnd = running.end) }
                        v = api.students(providerId, courseId, running.start, running.end)
                    }
                    termChosen = true
                }
                val old = if (v.courseFree) api.course(providerId, courseId).records else emptyList()
                _state.update { s -> s.copy(view = v, old = old, today = day, loading = false, failed = false, drafts = pruned(s.drafts, v.students)).withSavedDays(v) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = !quiet, loadError = e.toPanelErrorText()) }
            }
        }
    }

    private fun CourseDuesState.withSavedDays(v: DuesStudentsView) = copy(
        reminderStart = v.reminder?.startDay ?: reminderStart, reminderEnd = v.reminder?.endDay ?: reminderEnd,
        windowStart = v.paymentWindow?.startDate ?: windowStart, windowEnd = v.paymentWindow?.endDate ?: windowEnd,
    )

    /** What was paid meanwhile (or is gone) is no longer ticked. */
    private fun pruned(drafts: Map<String, DuesDraft>, students: List<DuesStudent>): Map<String, DuesDraft> {
        val open = students.associate { s -> s.studentId to s.periods.filter { it.paid == null }.map(DuesEntry::key).toSet() }
        return drafts.mapValues { (id, d) -> d.copy(periods = d.periods.filter { it in open[id].orEmpty() }) }.filterValues { it.periods.isNotEmpty() }
    }

    // ---- the period ----

    /** The day of a lesson. */
    fun pickDay(day: String) {
        if (!DuesRules.allowed(billing, day, today)) { _state.update { it.copy(periodProblem = true) }; return }
        goTo(day, null)
    }

    fun pickTermStart(start: String) {
        val s = _state.value
        goToTerm(start, DuesRules.movedEnd(s.period ?: return, s.periodEnd ?: return, start))
    }

    fun pickTermEnd(month: String) {
        goToTerm(_state.value.period ?: return, DuesRules.endOfMonth(month) ?: return)
    }

    private fun goToTerm(start: String, end: String) {
        if (!DuesRules.termAllowed(start, end, today)) { _state.update { it.copy(periodProblem = true) }; return }
        termChosen = true
        goTo(start, end)
    }

    /** Another date starts with nothing ticked. */
    private fun goTo(period: String, end: String?) {
        _state.update { it.copy(period = period, periodEnd = end, periodProblem = false, periodPicked = true, drafts = emptyMap(), moved = null).quieted() }
        load()
    }

    private fun CourseDuesState.quieted() = copy(notice = null, refused = 0, fixFirst = false, error = null)

    // ---- the list ----

    fun showOnlyUnpaid(on: Boolean) = _state.update { it.copy(onlyUnpaid = on, shown = StudentAdmin.LIST_SIZE) }
    fun search(v: String) = _state.update { it.copy(search = v.take(100), shown = StudentAdmin.LIST_SIZE) }
    fun sort(desc: Boolean) = _state.update { it.copy(nameDesc = desc, shown = StudentAdmin.LIST_SIZE) }
    fun clearFilters() = _state.update { it.copy(onlyUnpaid = false, search = "", shown = StudentAdmin.LIST_SIZE) }
    fun moveGroup(dir: Int) = _state.update { it.copy(moved = (it.group + dir).coerceIn(0, maxOf(0, it.groups.size - 1))) }
    fun showMore() = _state.update { it.copy(shown = it.shown + StudentAdmin.LIST_SIZE) }
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearError() = _state.update { it.copy(error = null, refused = 0, fixFirst = false) }

    // ---- ticking ----

    fun toggle(student: DuesStudent, key: String) = _state.update { s ->
        s.copy(drafts = s.drafts.ticked(student, key, on = key !in s.drafts[student.studentId]?.periods.orEmpty()))
    }

    fun selectAll(on: Boolean) = _state.update { s ->
        val byId = s.students.associateBy { it.studentId }
        s.copy(drafts = s.selectable.fold(s.drafts) { d, (id, key) -> d.ticked(byId.getValue(id), key, on) })
    }

    private fun Map<String, DuesDraft>.ticked(student: DuesStudent, key: String, on: Boolean): Map<String, DuesDraft> {
        val old = this[student.studentId]
        val periods = old?.periods.orEmpty().let { if (on) (it + key).distinct().sorted() else it - key }
        if (periods.isEmpty()) return this - student.studentId
        val fields = old?.fields ?: DuesFields(amount = DuesRules.amountText(student.amount), paidOn = today.toString())
        return this + (student.studentId to DuesDraft(periods, fields))
    }

    fun editDraft(studentId: String, change: (DuesFields) -> DuesFields) = _state.update { s ->
        val d = s.drafts[studentId] ?: return@update s
        s.copy(drafts = s.drafts + (studentId to d.copy(fields = change(d.fields))))
    }

    fun dropDrafts() = _state.update { it.copy(drafts = emptyMap()).quieted() }

    private fun checked(f: DuesFields): Pair<DuesFields, Double?> {
        val a = DuesRules.parseAmount(f.amount)
        val out = f.copy(
            amountProblem = (a as? DuesRules.Result.Bad)?.problem,
            paidOnProblem = DuesRules.checkPaidOn(f.paidOn, today),
            noteTooLong = DuesRules.noteTooLong(f.note),
        )
        val ok = out.amountProblem == null && out.paidOnProblem == null && !out.noteTooLong
        return out to if (ok) (a as DuesRules.Result.Ok).value else null
    }

    /** The one Kaydet: a request per student, all or nothing for that student. A refused student stays ticked with the reason. */
    fun save() {
        val s = _state.value
        if (s.busy || !canWrite || s.drafts.isEmpty()) return
        val checks = s.drafts.mapValues { (_, d) -> checked(d.fields) }
        val next = s.drafts.mapValues { (id, d) -> d.copy(fields = checks.getValue(id).first, tooMany = d.periods.size > DuesRules.MAX_PERIODS, error = null) }
        if (checks.values.any { it.second == null } || next.values.any { it.tooMany }) {
            _state.update { it.quieted().copy(drafts = next, fixFirst = true) }
            return
        }
        _state.update { it.quieted().copy(drafts = next, busy = true) }
        viewModelScope.launch {
            var students = 0
            var periods = 0
            var refused = 0
            var stop: ErrorText? = null
            for (student in s.students) {
                val d = next[student.studentId] ?: continue
                try {
                    send(student, d, checks.getValue(student.studentId).second, s.periodEnd)
                    students++
                    periods += d.periods.size
                    _state.update { it.copy(drafts = it.drafts - student.studentId) }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    // Not about this student: the next ones would fail the same way
                    if (e !is ApiError || e.status in STOPS || e.status >= 500) { stop = e.duesText(); break }
                    refused++
                    _state.update { it.copy(drafts = it.drafts + (student.studentId to d.copy(error = e.duesText()))) }
                }
            }
            _state.update {
                it.copy(busy = false, notice = DuesNotice.SAVED.takeIf { students > 0 }, savedStudents = students, savedPeriods = periods, refused = refused, error = stop)
            }
            load(quiet = true)
        }
    }

    private suspend fun send(student: DuesStudent, d: DuesDraft, typed: Double?, periodEnd: String?) {
        // The student's own price is left to the API; only another amount is sent
        val amount = typed.takeIf { it != student.amount }
        val note = d.fields.note.trim().ifEmpty { null }
        if (billing == BillingPeriod.ONE_TIME) {
            api.record(providerId, courseId, DuesRecordRequest(student.studentId, amount, d.fields.paidOn, note))
        } else {
            api.multiPeriod(providerId, courseId, DuesMultiPeriodRequest(student.studentId, d.periods, periodEnd?.let { end -> d.periods.map { end } }, amount, d.fields.paidOn, note))
        }
    }

    // ---- one payment ----

    fun openPayment(id: String) {
        _state.update { it.quieted() }
        viewModelScope.launch {
            try {
                val r = api.get(providerId, courseId, id)
                _state.update { it.copy(open = OpenRecord(r)) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toPanelErrorText()) }
            }
        }
    }

    fun closeRecord() = _state.update { it.copy(open = null, error = null) }
    fun startCorrect() = _state.update { s ->
        s.copy(open = s.open?.let { o -> o.copy(correcting = DuesFields(DuesRules.amountText(o.record.amount), o.record.paidOn, o.record.note.orEmpty()), cancelling = false) })
    }
    fun editCorrect(change: (DuesFields) -> DuesFields) = _state.update { s -> s.copy(open = s.open?.let { o -> o.copy(correcting = o.correcting?.let(change)) }) }
    fun saveCorrect() {
        val o = _state.value.open ?: return
        val c = o.correcting ?: return
        val (f, amount) = checked(c)
        if (amount == null) { _state.update { it.copy(open = o.copy(correcting = f)) }; return }
        run(DuesNotice.CORRECTED) {
            val r = api.correct(providerId, courseId, o.record.id, DuesCorrectRequest(o.record.version, amount, f.paidOn, f.note.trim().ifEmpty { null }))
            _state.update { it.copy(open = OpenRecord(r)) }
            load(quiet = true)
        }
    }

    fun startCancel() = _state.update { s -> s.copy(error = null, open = s.open?.copy(cancelling = true, correcting = null, reason = "", reasonMissing = false)) }
    fun editReason(v: String) = _state.update { s -> s.copy(open = s.open?.copy(reason = v.take(DuesRules.REASON_MAX), reasonMissing = false)) }
    fun stopEditing() = _state.update { s -> s.copy(error = null, open = s.open?.copy(cancelling = false, correcting = null)) }
    fun confirmCancel() {
        val o = _state.value.open ?: return
        val reason = o.reason.trim()
        if (reason.isEmpty()) { _state.update { it.copy(open = o.copy(reasonMissing = true)) }; return }
        run(DuesNotice.CANCELLED) {
            val r = api.cancel(providerId, courseId, o.record.id, DuesCancelRequest(o.record.version, reason))
            _state.update { it.copy(open = OpenRecord(r)) }
            load(quiet = true)
        }
    }

    // ---- reminder (monthly courses) ----

    fun editReminder(start: Int? = null, end: Int? = null) = _state.update { it.copy(reminderStart = start ?: it.reminderStart, reminderEnd = end ?: it.reminderEnd, reminderOrder = false) }
    /** The switch: on opens the days (nothing is sent), off takes a saved reminder away or closes the days. */
    fun toggleReminder(on: Boolean) = when {
        on -> _state.update { it.copy(reminderOpen = true, reminderStart = 1, reminderEnd = DEFAULT_REMINDER_END, reminderOrder = false) }
        _state.value.view?.reminder?.enabled == true -> run(DuesNotice.REMINDER_REMOVED) {
            api.removeReminder(providerId, courseId)
            _state.update { st -> st.copy(reminderOpen = false, view = st.view?.copy(reminder = DuesReminder(false))) }
        }
        else -> _state.update { it.copy(reminderOpen = false, reminderOrder = false) }
    }
    fun saveReminder() {
        val s = _state.value
        if (s.reminderStart > s.reminderEnd) { _state.update { it.copy(reminderOrder = true) }; return }
        run(DuesNotice.REMINDER_SAVED) {
            val r = api.saveReminder(providerId, courseId, DuesReminderRequest(s.reminderStart, s.reminderEnd))
            _state.update { st -> st.copy(reminderOpen = false, view = st.view?.copy(reminder = r)) }
        }
    }

    // ---- payment dates (a one-time price) ----

    fun editWindow(start: String? = null, end: String? = null) = _state.update { it.copy(windowStart = start ?: it.windowStart, windowEnd = end ?: it.windowEnd, windowMissing = false) }
    fun toggleWindow(on: Boolean) = when {
        on -> _state.update { it.copy(windowOpen = true) }
        _state.value.view?.paymentWindow?.enabled == true -> run(DuesNotice.WINDOW_REMOVED) {
            api.removeWindow(providerId, courseId)
            _state.update { st -> st.copy(windowOpen = false, windowStart = "", windowEnd = "", view = st.view?.copy(paymentWindow = DuesWindow())) }
            load(quiet = true)
        }
        else -> _state.update { it.copy(windowOpen = false, windowStart = "", windowEnd = "", windowMissing = false) }
    }
    fun saveWindow() {
        val s = _state.value
        if (s.windowStart.isEmpty() || s.windowEnd.isEmpty() || s.windowStart > s.windowEnd) { _state.update { it.copy(windowMissing = true) }; return }
        run(DuesNotice.WINDOW_SAVED) {
            val w = api.saveWindow(providerId, courseId, DuesWindowRequest(s.windowStart, s.windowEnd))
            _state.update { st -> st.copy(windowOpen = false, view = st.view?.copy(paymentWindow = w)) }
            load(quiet = true)
        }
    }

    private fun Exception.duesText(): ErrorText = when ((this as? ApiError)?.code) {
        "DUES_ALREADY_RECORDED" -> ErrorText.Plain(R.string.pdu_already)
        "STUDENT_NOT_ENROLLED" -> ErrorText.Plain(R.string.pdu_not_enrolled)
        "STALE_VERSION" -> ErrorText.Plain(R.string.pdu_stale)
        else -> toPanelErrorText()
    }

    private fun run(done: DuesNotice, call: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.quieted().copy(busy = true) }
        viewModelScope.launch {
            try {
                call()
                _state.update { it.copy(busy = false, notice = done) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.duesText()) }
                // Somebody else was faster: the window closes and the page shows what is there now
                if ((e as? ApiError)?.status == 409) {
                    _state.update { it.copy(open = null) }
                    load(quiet = true)
                }
            }
        }
    }

    private companion object {
        val STOPS = setOf(401, 403, 429)
    }
}
