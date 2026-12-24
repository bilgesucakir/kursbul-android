package com.kursbul.app.feature.panel.dues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.DuesBulkRequest
import com.kursbul.core.api.DuesCancelRequest
import com.kursbul.core.api.DuesCorrectRequest
import com.kursbul.core.api.DuesCourseView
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

enum class DuesNotice { RECORDED, BULK_DONE, BULK_NONE, CORRECTED, CANCELLED, REMINDER_SAVED, REMINDER_REMOVED, FAILED, ALREADY, NOT_ENROLLED, STALE, PLAN }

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
    val view: DuesCourseView? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val busy: Boolean = false,
    val notice: DuesNotice? = null,
    val bulkCount: Int = 0,
    val skipped: List<DuesSkipped> = emptyList(),
    val selected: Set<String> = emptySet(),
    val bulkPaidOn: String = "",
    val quick: QuickRecord? = null,
    val open: OpenRecord? = null,
    val reminderStart: Int = 1,
    val reminderEnd: Int = 10,
    val reminderOrder: Boolean = false,
)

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
) : ViewModel() {
    val today = DuesRules.today()
    private val _state = MutableStateFlow(CourseDuesState(period = DuesRules.normalize(billing, today), bulkPaidOn = today.toString()))
    val state: StateFlow<CourseDuesState> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun retry() = load()
    fun onResumed() { if (!_state.value.loading && !_state.value.busy && _state.value.quick == null && _state.value.open == null) load(quiet = true) }

    private fun load(quiet: Boolean = false) {
        job?.cancel()
        if (!quiet) _state.update { it.copy(loading = true, failed = false) }
        val period = _state.value.period
        job = viewModelScope.launch {
            try {
                val v = api.course(providerId, courseId, period)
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
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, failed = !quiet) }
            }
        }
    }

    // ---- the period ----

    fun step(dir: Int) {
        val p = _state.value.period ?: return
        val next = DuesRules.step(billing, p, dir) ?: return
        if (!DuesRules.allowed(billing, next, today)) return
        _state.update { it.copy(period = next, selected = emptySet(), notice = null, skipped = emptyList()) }
        load()
    }

    fun pickDay(day: String) {
        val d = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return
        val key = DuesRules.normalize(billing, d) ?: return
        if (!DuesRules.allowed(billing, key, today)) return
        _state.update { it.copy(period = key, selected = emptySet(), notice = null, skipped = emptyList()) }
        load()
    }

    fun canStep(dir: Int): Boolean {
        val p = _state.value.period ?: return false
        val next = DuesRules.step(billing, p, dir) ?: return false
        return DuesRules.allowed(billing, next, today)
    }

    // ---- "Ödendi" for one ----

    fun startQuick(row: DuesNotRecorded) {
        val amount = DuesRules.quickAmount(row.prefillAmount, row.personalAmount, coursePrice)
        _state.update { it.copy(quick = QuickRecord(row, DuesFields(amount = DuesRules.amountText(amount), paidOn = today.toString()), amount), notice = null) }
    }
    fun cancelQuick() = _state.update { it.copy(quick = null) }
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
                DuesRecordRequest(q.student.studentId, _state.value.period, amount = amount, paidOn = f.paidOn, note = f.note.trim().ifEmpty { null }),
            )
            _state.update { it.copy(quick = null) }
            load(quiet = true)
        }
    }

    // ---- bulk ----

    fun toggle(studentId: String) = _state.update { s -> s.copy(selected = if (studentId in s.selected) s.selected - studentId else s.selected + studentId) }
    fun selectAll(on: Boolean) = _state.update { s -> s.copy(selected = if (on) s.view?.notRecorded?.map { it.studentId }?.toSet().orEmpty() else emptySet()) }
    fun editBulkPaidOn(v: String) = _state.update { it.copy(bulkPaidOn = v) }
    fun dismissSkipped() = _state.update { it.copy(skipped = emptyList()) }

    fun saveBulk() {
        val s = _state.value
        if (s.selected.isEmpty() || DuesRules.checkPaidOn(s.bulkPaidOn, today) != null) return
        run(null, onFail = { it }) {
            val res = api.bulk(providerId, courseId, DuesBulkRequest(s.selected.toList(), s.period, paidOn = s.bulkPaidOn))
            _state.update {
                it.copy(
                    selected = emptySet(), skipped = res.skipped, bulkCount = res.records.size,
                    notice = if (res.records.isEmpty()) DuesNotice.BULK_NONE else DuesNotice.BULK_DONE,
                )
            }
            load(quiet = true)
        }
    }

    // ---- one record ----

    fun openRecord(r: DuesRecord) = _state.update { it.copy(open = OpenRecord(r), notice = null) }
    fun closeRecord() = _state.update { it.copy(open = null) }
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

    fun startCancel() = _state.update { s -> s.copy(open = s.open?.copy(cancelling = true, correcting = null, reason = "", reasonMissing = false)) }
    fun editReason(v: String) = _state.update { s -> s.copy(open = s.open?.copy(reason = v.take(DuesRules.REASON_MAX), reasonMissing = false)) }
    fun stopEditing() = _state.update { s -> s.copy(open = s.open?.copy(cancelling = false, correcting = null)) }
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
    fun saveReminder() {
        val s = _state.value
        if (s.reminderStart > s.reminderEnd) { _state.update { it.copy(reminderOrder = true) }; return }
        run(DuesNotice.REMINDER_SAVED, onFail = { it }) {
            val r = api.saveReminder(providerId, courseId, DuesReminderRequest(s.reminderStart, s.reminderEnd))
            _state.update { st -> st.copy(view = st.view?.copy(reminder = r)) }
        }
    }
    fun removeReminder() = run(DuesNotice.REMINDER_REMOVED, onFail = { it }) {
        api.removeReminder(providerId, courseId)
        _state.update { st -> st.copy(view = st.view?.copy(reminder = com.kursbul.core.model.DuesReminder(false))) }
    }

    private fun run(done: DuesNotice?, onFail: (CourseDuesState) -> CourseDuesState, call: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                call()
                _state.update { it.copy(busy = false, notice = done ?: it.notice) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val code = (e as? ApiError)?.code
                val notice = when {
                    code == "DUES_ALREADY_RECORDED" -> DuesNotice.ALREADY
                    code == "STUDENT_NOT_ENROLLED" -> DuesNotice.NOT_ENROLLED
                    code == "PLAN_FEATURE_NOT_INCLUDED" -> DuesNotice.PLAN
                    (e as? ApiError)?.status == 409 -> DuesNotice.STALE
                    else -> DuesNotice.FAILED
                }
                _state.update { onFail(it).copy(busy = false, notice = notice) }
                if (notice == DuesNotice.STALE || notice == DuesNotice.ALREADY) {
                    _state.update { it.copy(open = null, quick = null) }
                    load(quiet = true)
                }
            }
        }
    }
}
