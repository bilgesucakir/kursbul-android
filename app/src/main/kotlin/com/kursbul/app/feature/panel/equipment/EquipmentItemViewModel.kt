package com.kursbul.app.feature.panel.equipment

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.EquipmentAdjust
import com.kursbul.core.api.EquipmentAdmin
import com.kursbul.core.api.EquipmentGive
import com.kursbul.core.api.EquipmentGiveCourse
import com.kursbul.core.api.EquipmentGiveStudent
import com.kursbul.core.api.EquipmentIncrease
import com.kursbul.core.api.EquipmentHistoryEntry
import com.kursbul.core.api.EquipmentItem
import com.kursbul.core.api.EquipmentLoan
import com.kursbul.core.api.EquipmentReturn
import com.kursbul.core.api.EquipmentUpdate
import com.kursbul.core.api.Providers
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.api.StudentQuery
import com.kursbul.core.api.StudentSummary
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.panel.DuesRules
import com.kursbul.core.panel.DuesRules.Result
import com.kursbul.core.panel.EquipmentRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EquipmentNotice(@StringRes val text: Int, val ok: Boolean)

/** Adet artır, Sayımı düzelt or nothing. */
enum class StockDialog { INCREASE, ADJUST }

/** A student chosen in Ver, with the quantity as typed. */
data class GiveRow(val student: StudentSummary, val quantity: String = "1")

data class GiveForm(
    val returnable: Boolean = true,
    val toCourse: Boolean = false,
    val search: String = "",
    val searching: Boolean = false,
    val results: List<StudentSummary>? = null,
    val rows: List<GiveRow> = emptyList(),
    val courseId: String? = null,
    val courseQuantity: String = "1",
    val givenOn: String = DuesRules.today().toString(),
    val expectedBackOn: String = "",
    val note: String = "",
)

data class EquipmentItemState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val item: EquipmentItem? = null,
    val loans: List<EquipmentLoan> = emptyList(),
    val name: String = "",
    val note: String = "",
    val notice: EquipmentNotice? = null,
    val working: Boolean = false,
    val dialog: StockDialog? = null,
    val amount: String = "",
    val reason: String = "LOST",
    @StringRes val dialogError: Int? = null,
    val giving: GiveForm? = null,
    @StringRes val giveError: Int? = null,
    val courses: List<PanelCourse> = emptyList(),
    val returning: EquipmentLoan? = null,
    val returnQuantity: String = "",
    val condition: String = "SAGLAM",
    val returnedOn: String = DuesRules.today().toString(),
    val history: List<EquipmentHistoryEntry> = emptyList(),
    val historyPage: Int = 0,
    val historyPages: Int = 0,
    /** Null while it loads the first time, then whether the last read failed. */
    val historyFailed: Boolean? = null,
    val askDelete: Boolean = false,
    val deleted: Boolean = false,
) {
    val dirty: Boolean get() = item != null && (name.trim() != item.name || note.trim() != item.note.orEmpty())
}

/** One equipment item (web EquipmentItemView, EquipmentGiveView, EquipmentReturnView, EquipmentIncreaseView, EquipmentAdjustView). */
class EquipmentItemViewModel(
    private val providerId: String,
    private val itemId: String,
    private val api: EquipmentAdmin,
    private val students: StudentAdmin,
    private val providers: Providers,
    /** Opened from "Geri al" on the student page: that loan's dialog opens once. */
    private var returnLoan: String? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(EquipmentItemState())
    val state: StateFlow<EquipmentItemState> = _state.asStateFlow()

    /** Set when something was saved, so the list reloads on the way back. */
    var changed: Boolean = false
        private set

    init {
        load()
        viewModelScope.launch {
            runCatching { providers.courses(providerId).items.filter { it.status != "ARCHIVED" } }.getOrNull()?.let { c -> _state.update { it.copy(courses = c) } }
        }
    }

    fun retry() = load()

    private fun load(notice: EquipmentNotice? = null) {
        _state.update { it.copy(loading = it.item == null, failed = false) }
        viewModelScope.launch {
            try {
                val item = api.get(providerId, itemId)
                val loans = runCatching { api.openLoans(providerId, itemId).items }.getOrDefault(emptyList())
                _state.update { it.copy(loading = false, item = item, loans = loans, name = item.name, note = item.note.orEmpty(), notice = notice ?: it.notice) }
                loans.firstOrNull { it.id == returnLoan && it.returnable }?.let(::openReturn)
                returnLoan = null
                history(0)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val missing = (e as? ApiError)?.status == 404
                _state.update { it.copy(loading = false, notFound = missing, failed = !missing) }
            }
        }
    }

    private var historyJob: Job? = null

    fun history(page: Int) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            try {
                val h = api.history(providerId, itemId, page)
                _state.update { it.copy(history = h.items, historyPage = page, historyPages = h.pages, historyFailed = false) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { it.copy(historyFailed = true) }
            }
        }
    }

    /** Runs a write; on success the item and its loans load again and [done] shows. */
    private fun act(done: EquipmentNotice, onFail: (Int) -> Unit = { m -> _state.update { it.copy(notice = EquipmentNotice(m, false)) } }, block: suspend () -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, notice = null) }
        viewModelScope.launch {
            try {
                block()
                changed = true
                _state.update { it.copy(working = false, dialog = null, giving = null, returning = null) }
                load(done)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(working = false) }
                if ((e as? ApiError)?.code == "STALE_VERSION") load(EquipmentNotice(R.string.peq_stale, false)) else onFail(equipmentErrorRes(e))
            }
        }
    }

    fun name(v: String) = _state.update { it.copy(name = v.take(EquipmentRules.NAME_MAX)) }
    fun note(v: String) = _state.update { it.copy(note = v.take(EquipmentRules.NOTE_MAX)) }

    fun save() {
        val s = _state.value
        val item = s.item ?: return
        if (s.name.isBlank()) {
            _state.update { it.copy(notice = EquipmentNotice(R.string.peq_v_name_required, false)) }
            return
        }
        act(EquipmentNotice(R.string.pstu_saved, true)) { api.update(providerId, itemId, EquipmentUpdate(item.version, s.name.trim(), s.note.trim().ifEmpty { null })) }
    }

    fun openDialog(d: StockDialog?) = _state.update { it.copy(dialog = d, amount = "", reason = "LOST", dialogError = null) }
    fun amount(v: String) = _state.update { it.copy(amount = v.take(12), dialogError = null) }
    fun reason(v: String) = _state.update { it.copy(reason = v, amount = "", dialogError = null) }

    fun confirmDialog() {
        val s = _state.value
        val item = s.item ?: return
        val dialogFail: (Int) -> Unit = { m -> _state.update { it.copy(dialogError = m) } }
        when (s.dialog) {
            StockDialog.INCREASE -> {
                val q = EquipmentRules.quantity(s.amount)
                if (q is Result.Bad) return _state.update { it.copy(dialogError = q.problem.textRes()) }
                act(EquipmentNotice(R.string.peq_increased, true), dialogFail) { api.increase(providerId, itemId, EquipmentIncrease((q as Result.Ok).value)) }
            }
            StockDialog.ADJUST -> {
                val correction = s.reason == "COUNT_CORRECTION"
                val q = EquipmentRules.quantity(s.amount, min = if (correction) 0 else 1)
                if (q is Result.Bad) return _state.update { it.copy(dialogError = q.problem.textRes()) }
                val n = (q as Result.Ok).value
                val delta = EquipmentRules.delta(s.reason, n, item.totalQuantity)
                val newTotal = item.totalQuantity + delta
                when {
                    delta == 0 -> return _state.update { it.copy(dialogError = R.string.peq_adjust_same) }
                    newTotal < 0 -> return _state.update { it.copy(dialogError = R.string.peq_adjust_below_zero) }
                    newTotal < item.outQuantity -> return _state.update { it.copy(dialogError = R.string.peq_err_below_out) }
                }
                act(EquipmentNotice(R.string.peq_adjusted, true), dialogFail) { api.adjust(providerId, itemId, EquipmentAdjust(delta, s.reason)) }
            }
            null -> Unit
        }
    }

    // ---- Ver ----

    fun openGive(open: Boolean) = _state.update { it.copy(giving = if (open) GiveForm() else null, giveError = null) }
    private fun give(f: (GiveForm) -> GiveForm) = _state.update { s -> s.copy(giving = s.giving?.let(f), giveError = null) }
    fun returnable(v: Boolean) = give { it.copy(returnable = v, expectedBackOn = if (v) it.expectedBackOn else "") }
    fun toCourse(v: Boolean) = give { it.copy(toCourse = v) }
    fun giveSearch(v: String) = give { it.copy(search = v.take(100)) }
    fun giveCourse(id: String?) = give { it.copy(courseId = id) }
    fun courseQuantity(v: String) = give { it.copy(courseQuantity = v.take(12)) }
    fun givenOn(v: String) = give { it.copy(givenOn = v) }
    fun expectedBackOn(v: String) = give { it.copy(expectedBackOn = v) }
    fun giveNote(v: String) = give { it.copy(note = v.take(EquipmentRules.NOTE_MAX)) }
    fun addStudent(s: StudentSummary) = give { f -> if (f.rows.any { it.student.id == s.id } || f.rows.size >= 200) f else f.copy(rows = f.rows + GiveRow(s)) }
    fun removeStudent(id: String) = give { f -> f.copy(rows = f.rows.filterNot { it.student.id == id }) }
    fun rowQuantity(id: String, v: String) = give { f -> f.copy(rows = f.rows.map { if (it.student.id == id) it.copy(quantity = v.take(12)) else it }) }

    fun findStudents() {
        val q = _state.value.giving?.search?.trim().orEmpty()
        if (q.isEmpty()) return
        give { it.copy(searching = true) }
        viewModelScope.launch {
            val found = runCatching { students.list(providerId, StudentQuery(q = q, status = "ACTIVE")).items }.getOrDefault(emptyList())
            give { it.copy(searching = false, results = found) }
        }
    }

    fun confirmGive() {
        val s = _state.value
        val f = s.giving ?: return
        val item = s.item ?: return
        val today = DuesRules.today().toString()
        val fail: (Int) -> Unit = { m -> _state.update { it.copy(giveError = m) } }
        if (f.givenOn.isEmpty()) return fail(R.string.peq_v_date_required)
        if (f.givenOn > today) return fail(R.string.peq_given_future)
        if (f.expectedBackOn.isNotEmpty() && f.expectedBackOn < f.givenOn) return fail(R.string.peq_expected_before)
        val note = f.note.trim().ifEmpty { null }
        val expected = f.expectedBackOn.ifEmpty { null }.takeIf { f.returnable }
        if (f.toCourse) {
            val course = f.courseId ?: return fail(R.string.peq_need_course)
            val q = EquipmentRules.quantity(f.courseQuantity)
            if (q is Result.Bad) return fail(q.problem.textRes())
            act(EquipmentNotice(R.string.peq_given, true), fail) {
                api.giveCourse(providerId, itemId, EquipmentGiveCourse(course, (q as Result.Ok).value, f.returnable, f.givenOn, expected, note))
            }
        } else {
            if (f.rows.isEmpty()) return fail(R.string.peq_need_student)
            val parsed = f.rows.map { it.student.id to EquipmentRules.quantity(it.quantity) }
            parsed.firstOrNull { it.second is Result.Bad }?.let { return fail((it.second as Result.Bad).problem.textRes()) }
            val list = parsed.map { EquipmentGiveStudent(it.first, (it.second as Result.Ok).value) }
            if (list.sumOf { it.quantity } > item.availableQuantity) return fail(R.string.peq_err_not_available)
            act(EquipmentNotice(R.string.peq_given, true), fail) { api.give(providerId, itemId, EquipmentGive(f.returnable, f.givenOn, expected, note, list)) }
        }
    }

    // ---- Geri al ----

    fun openReturn(l: EquipmentLoan?) = _state.update {
        it.copy(returning = l, returnQuantity = l?.outstandingQuantity?.toString().orEmpty(), condition = "SAGLAM", returnedOn = DuesRules.today().toString(), dialogError = null)
    }
    fun returnQuantity(v: String) = _state.update { it.copy(returnQuantity = v.take(12), dialogError = null) }
    fun condition(v: String) = _state.update { it.copy(condition = v) }
    fun returnedOn(v: String) = _state.update { it.copy(returnedOn = v, dialogError = null) }

    fun confirmReturn() {
        val s = _state.value
        val l = s.returning ?: return
        val q = EquipmentRules.quantity(s.returnQuantity, max = l.outstandingQuantity)
        if (q is Result.Bad) return _state.update { it.copy(dialogError = q.problem.textRes()) }
        if (s.returnedOn.isEmpty()) return _state.update { it.copy(dialogError = R.string.peq_v_date_required) }
        if (s.returnedOn > DuesRules.today().toString()) return _state.update { it.copy(dialogError = R.string.peq_returned_future) }
        act(EquipmentNotice(R.string.peq_returned, true), { m -> _state.update { it.copy(dialogError = m) } }) {
            api.returnLoan(providerId, itemId, l.id, EquipmentReturn((q as Result.Ok).value, s.condition, s.returnedOn))
        }
    }

    fun askDelete(v: Boolean) = _state.update { it.copy(askDelete = v) }
    fun confirmDelete() {
        if (_state.value.working) return
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                api.remove(providerId, itemId)
                changed = true
                _state.update { it.copy(working = false, askDelete = false, deleted = true) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(working = false, askDelete = false, notice = EquipmentNotice(equipmentErrorRes(e), false)) }
            }
        }
    }
}
