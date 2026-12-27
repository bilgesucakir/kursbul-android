package com.kursbul.app.feature.panel.dues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.DuesBulkRequest
import com.kursbul.core.api.DuesCancelRequest
import com.kursbul.core.api.DuesCorrectRequest
import com.kursbul.core.api.DuesCourseView
import com.kursbul.core.api.DuesMultiPeriodRequest
import com.kursbul.core.api.DuesNotRecorded
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.DuesRecordRequest
import com.kursbul.core.api.DuesReminderRequest
import com.kursbul.core.api.DuesSkipped
import com.kursbul.core.api.DuesStaff
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.panel.DuesRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DuesNotice { RECORDED, BULK_DONE, BULK_NONE, CORRECTED, CANCELLED, REMINDER_SAVED, REMINDER_REMOVED, SEVERAL_DONE }

/** The amount, paid-on day and note of a new record ("Ödendi") or of a correction. */
data class DuesFields(
    val amount: String = "",
    val paidOn: String = "",
    val note: String = "",
    val amountProblem: DuesRules.AmountProblem? = null,
    val paidOnProblem: DuesRules.PaidOnProblem? = null,
    val noteTooLong: Boolean = false,
)

/** "Ödendi" for one student. */
data class QuickRecord(val student: DuesNotRecorded, val fields: DuesFields, val prefill: Double?)

/** "Birkaç dönem" for one student: the chosen [periods], and for a course paid by term their last days ([ends]). */
data class SeveralRecord(
    val student: DuesNotRecorded,
    val fields: DuesFields,
    val prefill: Double?,
    val first: String,
    /** The last day of the term being chosen. */
    val end: String = "",
    val count: String = "3",
    val day: String = "",
    val periods: List<String> = emptyList(),
    val ends: Map<String, String> = emptyMap(),
    val problem: SeveralProblem? = null,
)
enum class SeveralProblem { FULL, NOT_ALLOWED, NEED_ONE }

/** One open record: read, corrected ([correcting]) or cancelled ([cancelling], with a required reason). */
data class OpenRecord(
    val record: DuesRecord,
    val correcting: DuesFields? = null,
    val cancelling: Boolean = false,
    val reason: String = "",
    val reasonMissing: Boolean = false,
)

data class CourseDuesState(
    val period: String? = null,
    /** The last day of the term (PER_TERM only). */
    val periodEnd: String? = null,
    val view: DuesCourseView? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val busy: Boolean = false,
    val notice: DuesNotice? = null,
    /** Why the last action failed: over the page, or inside the open window when there is one. */
    val error: ErrorText? = null,
    val loadError: ErrorText? = null,
    /** The chosen day or month is out of the allowed range. */
    val periodProblem: Boolean = false,
    val onlyMissing: Boolean = false,
    val bulkCount: Int = 0,
    val skipped: List<DuesSkipped> = emptyList(),
    val selected: Set<String> = emptySet(),
    val bulkPaidOn: String = "",
    val bulkPaidOnProblem: DuesRules.PaidOnProblem? = null,
    val quick: QuickRecord? = null,
    val several: SeveralRecord? = null,
    val open: OpenRecord? = null,
    val reminderStart: Int = 1,
    val reminderEnd: Int = DEFAULT_REMINDER_END,
    val reminderOrder: Boolean = false,
    /** The reminder is being switched on: its days are open, nothing is saved yet. */
    val reminderOpen: Boolean = false,
)

private const val DEFAULT_REMINDER_END = 5

/**
 * Course › Aidat (web CourseDuesTab and CourseDuesRecordTab): the period of the course's billing period, the records of that period
 * and the students with no record, "Ödendi" for one, the bulk record, a record's correction and cancel, and the monthly payment
 * reminder. Kursbul only records: nothing is charged.
 */
class CourseDuesViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: DuesStaff,
    val billing: BillingPeriod?,
    private val coursePrice: Double?,
    /** Off for an archived course; the tab is hidden on plans without Aidat. */
    val canWrite: Boolean,
    /** The record to open at once (a row of the student page). */
    openRecord: String? = null,
) : ViewModel() {
    val today = DuesRules.today()
    private val byTerm = billing == BillingPeriod.PER_TERM
    private val _state = MutableStateFlow(
        CourseDuesState(
            period = if (byTerm) today.withDayOfMonth(1).toString() else DuesRules.normalize(billing, today),
            periodEnd = if (byTerm) DuesRules.endOfMonth(today.toString()) else null,
            bulkPaidOn = today.toString(),
        ),
    )
    val state: StateFlow<CourseDuesState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        if (openRecord != null) viewModelScope.launch {
            try {
                openRecord(api.get(providerId, courseId, openRecord))
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toPanelErrorText()) }
            }
        }
    }

    fun retry() = load()
    fun onResumed() { if (!_state.value.loading && !_state.value.busy && _state.value.quick == null && _state.value.several == null && _state.value.open == null) load(quiet = true) }

    private fun load(quiet: Boolean = false) {
        job?.cancel()
        if (!quiet) _state.update { it.copy(loading = true, failed = false, loadError = null) }
        val period = _state.value.period
        val periodEnd = _state.value.periodEnd
        job = viewModelScope.launch {
            try {
                val v = api.course(providerId, courseId, period, periodEnd)
                _state.update { s ->
                    val r = v.reminder
                    s.copy(
                        view = v, loading = false, failed = false,
                        selected = s.selected intersect v.notRecorded.map { it.studentId }.toSet(),
                        reminderStart = r?.startDay ?: s.reminderStart, reminderEnd = r?.endDay ?: s.reminderEnd,
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = !quiet, loadError = e.toPanelErrorText()) }
            }
        }
    }

    // ---- the period ----

    fun step(dir: Int) {
        val p = _state.value.period ?: return
        val next = DuesRules.step(billing, p, dir) ?: return
        goTo(next)
    }

    fun pickDay(day: String) {
        val d = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return
        val key = DuesRules.normalize(billing, d) ?: return
        goTo(key)
    }

    private fun goTo(key: String) {
        if (!DuesRules.allowed(billing, key, today)) { _state.update { it.copy(periodProblem = true) }; return }
        _state.update { it.copy(period = key, periodProblem = false, selected = emptySet(), notice = null, error = null, skipped = emptyList()) }
        load()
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
        _state.update { it.copy(period = start, periodEnd = end, periodProblem = false, selected = emptySet(), notice = null, error = null, skipped = emptyList()) }
        load()
    }

    fun showOnlyMissing(on: Boolean) = _state.update { it.copy(onlyMissing = on) }
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearError() = _state.update { it.copy(error = null) }

    fun canStep(dir: Int): Boolean {
        val p = _state.value.period ?: return false
        val next = DuesRules.step(billing, p, dir) ?: return false
        return DuesRules.allowed(billing, next, today)
    }

    // ---- "Ödendi" for one ----

    fun startQuick(row: DuesNotRecorded) {
        val amount = priceOf(row)
        _state.update { it.copy(quick = QuickRecord(row, newFields(amount), amount), notice = null, error = null) }
    }

    /** What "Ödendi" fills in: the row's own price, else the course's. The row shows the same amount. */
    fun priceOf(row: DuesNotRecorded): Double? = DuesRules.quickAmount(row.prefillAmount, row.personalAmount, _state.value.view?.priceAmount ?: coursePrice)
    private fun newFields(amount: Double?) = DuesFields(amount = DuesRules.amountText(amount), paidOn = today.toString())
    fun cancelQuick() = _state.update { it.copy(quick = null, error = null) }
    fun editQuick(change: (DuesFields) -> DuesFields) = _state.update { s -> s.copy(quick = s.quick?.let { it.copy(fields = change(it.fields)) }) }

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

    fun saveQuick() {
        val q = _state.value.quick ?: return
        val (f, amount) = checked(q.fields)
        if (amount == null) { _state.update { it.copy(quick = q.copy(fields = f)) }; return }
        run(DuesNotice.RECORDED, onFail = { st -> st }) {
            api.record(
                providerId, courseId,
                DuesRecordRequest(
                    q.student.studentId, DuesRules.periodFor(billing, q.student.periodStart, _state.value.period),
                    periodEnd = _state.value.periodEnd, amount = amount, paidOn = f.paidOn, note = f.note.trim().ifEmpty { null },
                ),
            )
            _state.update { it.copy(quick = null) }
            load(quiet = true)
        }
    }

    // ---- "Birkaç dönem" for one ----

    fun startSeveral(row: DuesNotRecorded) {
        val amount = priceOf(row)
        val first = row.periodStart ?: _state.value.period ?: today.toString()
        _state.update { it.copy(several = SeveralRecord(row, newFields(amount), amount, first = first, end = it.periodEnd.orEmpty()), notice = null, error = null) }
    }
    fun cancelSeveral() = _state.update { it.copy(several = null, error = null) }
    fun editSeveral(change: (SeveralRecord) -> SeveralRecord) = _state.update { s -> s.copy(several = s.several?.let(change)) }
    fun editSeveralFields(change: (DuesFields) -> DuesFields) = editSeveral { it.copy(fields = change(it.fields)) }

    /** "Art arda ekle": the periods after [SeveralRecord.first], as many as asked, without the ones out of range. */
    fun addRun() = editSeveral { m ->
        val wanted = DuesRules.run(billing, m.first, m.count.toIntOrNull() ?: 0).filter { DuesRules.allowed(billing, it, today) }
        val (list, full) = DuesRules.merge(m.periods, wanted)
        m.copy(periods = list, problem = if (full) SeveralProblem.FULL else null)
    }

    fun addOne() = editSeveral { m ->
        val day = runCatching { java.time.LocalDate.parse(if (DuesRules.canStep(billing)) m.first else m.day) }.getOrNull()
        val key = day?.let { DuesRules.normalize(billing, it) }
        when {
            key == null -> m
            !DuesRules.allowed(billing, key, today) -> m.copy(problem = SeveralProblem.NOT_ALLOWED)
            else -> DuesRules.merge(m.periods, listOf(key)).let { (list, full) -> m.copy(periods = list, problem = if (full) SeveralProblem.FULL else null) }
        }
    }

    fun pickSeveralStart(start: String) = editSeveral { it.copy(first = start, end = DuesRules.movedEnd(it.first, it.end, start), problem = null) }
    fun pickSeveralEnd(month: String) = editSeveral { it.copy(end = DuesRules.endOfMonth(month) ?: it.end, problem = null) }

    /** Adds the chosen term; one that shares a day with a term in the list is refused. */
    fun addTerm() = editSeveral { m ->
        val free = m.periods.none { DuesRules.overlap(m.first, m.end, it, m.ends[it] ?: it) }
        if (!free || !DuesRules.termAllowed(m.first, m.end, today)) return@editSeveral m.copy(problem = SeveralProblem.NOT_ALLOWED)
        val (list, full) = DuesRules.merge(m.periods, listOf(m.first))
        m.copy(periods = list, ends = m.ends + (m.first to m.end), problem = if (full) SeveralProblem.FULL else null)
    }
    fun removePeriod(p: String) = editSeveral { it.copy(periods = it.periods - p, ends = it.ends - p, problem = null) }

    fun saveSeveral() {
        val m = _state.value.several ?: return
        val (f, amount) = checked(m.fields)
        if (amount == null || m.periods.isEmpty()) {
            editSeveral { it.copy(fields = f, problem = if (m.periods.isEmpty()) SeveralProblem.NEED_ONE else null) }
            return
        }
        val ends = if (byTerm) m.periods.map { m.ends[it] ?: it } else null
        run(DuesNotice.SEVERAL_DONE, onFail = { it }) {
            val made = api.multiPeriod(providerId, courseId, DuesMultiPeriodRequest(m.student.studentId, m.periods, ends, amount, f.paidOn, f.note.trim().ifEmpty { null }))
            _state.update { it.copy(several = null, bulkCount = made.size) }
            load(quiet = true)
        }
    }

    // ---- bulk ----

    fun toggle(studentId: String) = _state.update { s -> s.copy(selected = if (studentId in s.selected) s.selected - studentId else s.selected + studentId) }
    fun selectAll(on: Boolean) = _state.update { s -> s.copy(selected = if (on) s.view?.notRecorded?.map { it.studentId }?.toSet().orEmpty() else emptySet()) }
    fun editBulkPaidOn(v: String) = _state.update { it.copy(bulkPaidOn = v, bulkPaidOnProblem = null) }
    fun dismissSkipped() = _state.update { it.copy(skipped = emptyList()) }

    fun saveBulk() {
        val s = _state.value
        if (s.selected.isEmpty()) return
        val problem = DuesRules.checkPaidOn(s.bulkPaidOn, today)
        if (problem != null) { _state.update { it.copy(bulkPaidOnProblem = problem) }; return }
        // A yearly course has its own twelve months for every student, so the students go in groups with the same period.
        val groups = s.view?.notRecorded.orEmpty().filter { it.studentId in s.selected }.groupBy({ DuesRules.periodFor(billing, it.periodStart, s.period) }, { it.studentId })
        run(null, onFail = { it }) {
            var added = 0
            val skipped = mutableListOf<DuesSkipped>()
            try {
                for ((period, ids) in groups) {
                    val res = api.bulk(providerId, courseId, DuesBulkRequest(ids, period, s.periodEnd, s.bulkPaidOn))
                    added += res.records.size
                    skipped += res.skipped
                }
                _state.update { it.copy(selected = emptySet(), notice = if (added == 0) DuesNotice.BULK_NONE else DuesNotice.BULK_DONE) }
            } finally {
                // A later group can fail after an earlier one was saved: say what was saved either way
                _state.update { it.copy(skipped = skipped, bulkCount = added, notice = it.notice ?: DuesNotice.BULK_DONE.takeIf { added > 0 }) }
            }
            load(quiet = true)
        }
    }

    // ---- one record ----

    fun openRecord(r: DuesRecord) = _state.update { it.copy(open = OpenRecord(r), notice = null, error = null) }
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
        run(DuesNotice.CORRECTED, onFail = { it }) {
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
        run(DuesNotice.CANCELLED, onFail = { it }) {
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
        _state.value.view?.reminder?.enabled == true -> removeReminder()
        else -> _state.update { it.copy(reminderOpen = false, reminderOrder = false) }
    }
    fun saveReminder() {
        val s = _state.value
        if (s.reminderStart > s.reminderEnd) { _state.update { it.copy(reminderOrder = true) }; return }
        run(DuesNotice.REMINDER_SAVED, onFail = { it }) {
            val r = api.saveReminder(providerId, courseId, DuesReminderRequest(s.reminderStart, s.reminderEnd))
            _state.update { st -> st.copy(reminderOpen = false, view = st.view?.copy(reminder = r)) }
        }
    }
    private fun removeReminder() = run(DuesNotice.REMINDER_REMOVED, onFail = { it }) {
        api.removeReminder(providerId, courseId)
        _state.update { st -> st.copy(reminderOpen = false, view = st.view?.copy(reminder = com.kursbul.core.model.DuesReminder(false))) }
    }

    private fun run(done: DuesNotice?, onFail: (CourseDuesState) -> CourseDuesState, call: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null, error = null) }
        viewModelScope.launch {
            try {
                call()
                _state.update { it.copy(busy = false, notice = done ?: it.notice) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val api = e as? ApiError
                val error = when (api?.code) {
                    "DUES_ALREADY_RECORDED" -> ErrorText.Plain(R.string.pdu_already)
                    "STUDENT_NOT_ENROLLED" -> ErrorText.Plain(R.string.pdu_not_enrolled)
                    "STALE_VERSION" -> ErrorText.Plain(R.string.pdu_stale)
                    else -> e.toPanelErrorText()
                }
                _state.update { onFail(it).copy(busy = false, error = error) }
                // Somebody else was faster: the window closes and the page shows what is there now
                if (api?.status == 409) {
                    _state.update { it.copy(open = null, quick = null, several = null) }
                    load(quiet = true)
                }
            }
        }
    }
}
