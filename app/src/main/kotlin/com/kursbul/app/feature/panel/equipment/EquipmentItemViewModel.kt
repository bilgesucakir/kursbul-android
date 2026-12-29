package com.kursbul.app.feature.panel.equipment

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.withMore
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
    /** Null until chosen: "Geri alınacak mı?" has no answer beforehand, so a wrong one cannot be saved by accident. */
    val returnable: Boolean? = null,
    val toCourse: Boolean = false,
    val search: String = "",
    val searching: Boolean = false,
    val searchError: ErrorText? = null,
    val results: List<StudentSummary>? = null,
    val rows: List<GiveRow> = emptyList(),
    val courseId: String? = null,
    val courseQuantity: String = "1",
    val givenOn: String = DuesRules.today().toString(),
    val expectedBackOn: String = "",
    val note: String = "",
) {
    /** How many pieces the form gives, as far as the typed numbers can be read. A whole course is not known here. */
    val sum: Int get() = rows.sumOf { (EquipmentRules.quantity(it.quantity) as? Result.Ok)?.value ?: 0 }
}

/** What an item page does right after opening, from the buttons of the list (web links to `/give`, `/increase` and `#open`). */
enum class ItemAction { GIVE, INCREASE }

data class EquipmentItemState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val item: EquipmentItem? = null,
    val loadError: ErrorText? = null,
    val loans: List<EquipmentLoan> = emptyList(),
    /** The list of who has it could not be read: said on the page, never shown as "nobody has it". */
    val loansError: ErrorText? = null,
    val loansTotal: Long = 0,
    val name: String = "",
    val note: String = "",
    val notice: EquipmentNotice? = null,
    val working: Boolean = false,
    val dialog: StockDialog? = null,
    val amount: String = "",
    val reason: String? = null,
    val stockNote: String = "",
    /** Problems of the open form by field name; [GENERAL] is the one under the whole form. */
    val errors: Map<String, Int> = emptyMap(),
    val giving: GiveForm? = null,
    val courses: List<PanelCourse> = emptyList(),
    val returning: EquipmentLoan? = null,
    val returnQuantity: String = "",
    val condition: String? = null,
    val returnedOn: String = DuesRules.today().toString(),
    val history: List<EquipmentHistoryEntry> = emptyList(),
    val historyPage: Int = 0,
    val historyPages: Int = 0,
    val historyMore: MoreState = MoreState.IDLE,
    /** Null while it loads the first time, then whether the last read failed. */
    val historyFailed: Boolean? = null,
    val historyError: ErrorText? = null,
    /** The server said that this item has been given out before. */
    val hasLoans: Boolean = false,
    val askDelete: Boolean = false,
    val deleted: Boolean = false,
) {
    /** An item that was ever given to a student can never be deleted. */
    val everGiven: Boolean get() = hasLoans || (item?.outQuantity ?: 0) > 0 || history.any { !it.isAdjustment }
    val dirty: Boolean get() = item != null && (name.trim() != item.name || note.trim() != item.note.orEmpty())
}

/** The names of the form fields in [EquipmentItemState.errors]; a student's row uses the student's id. */
internal const val GENERAL = ""
internal const val QUANTITY = "quantity"
internal const val REASON = "reason"
internal const val KIND = "kind"
internal const val STUDENTS = "students"
internal const val COURSE = "course"
internal const val GIVEN = "given"
internal const val EXPECTED = "expected"

/** One equipment item (web EquipmentItemView, EquipmentGiveView, EquipmentReturnView, EquipmentIncreaseView, EquipmentAdjustView). */
class EquipmentItemViewModel(
    private val providerId: String,
    private val itemId: String,
    private val api: EquipmentAdmin,
    private val students: StudentAdmin,
    private val providers: Providers,
    /** Opened from "Geri al" on the student page: that loan's dialog opens once. */
    private var returnLoan: String? = null,
    private var action: ItemAction? = null,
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
        _state.update { it.copy(loading = it.item == null, failed = false, loadError = null) }
        viewModelScope.launch {
            try {
                val item = api.get(providerId, itemId)
                val loans = readLoans()
                _state.update { it.copy(loading = false, item = item, name = item.name, note = item.note.orEmpty(), notice = notice ?: it.notice) }
                loans.firstOrNull { it.id == returnLoan && it.returnable }?.let(::openReturn)
                returnLoan = null
                when (action) {
                    ItemAction.GIVE -> openGive(item.availableQuantity > 0)
                    ItemAction.INCREASE -> openDialog(StockDialog.INCREASE)
                    null -> Unit
                }
                action = null
                history()
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val missing = (e as? ApiError)?.status == 404
                _state.update { it.copy(loading = false, notFound = missing, failed = !missing, loadError = e.toPanelErrorText()) }
            }
        }
    }

    private suspend fun readLoans(): List<EquipmentLoan> = try {
        val page = api.openLoans(providerId, itemId)
        _state.update { it.copy(loans = page.items, loansTotal = page.totalElements, loansError = null) }
        page.items
    } catch (c: CancellationException) {
        throw c
    } catch (e: Exception) {
        _state.update { it.copy(loans = emptyList(), loansTotal = 0, loansError = e.toPanelErrorText()) }
        emptyList()
    }

    fun retryLoans() {
        viewModelScope.launch { readLoans() }
    }

    private var historyJob: Job? = null

    fun history() {
        historyJob?.cancel()
        _state.update { it.copy(historyMore = MoreState.IDLE) }
        historyJob = viewModelScope.launch {
            try {
                val h = api.history(providerId, itemId, 0)
                _state.update { it.copy(history = h.items, historyPage = 0, historyPages = h.pages, historyFailed = false) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(historyFailed = true, historyError = e.toPanelErrorText()) }
            }
        }
    }

    /** The next lines under the ones on screen. */
    fun moreHistory() {
        val s = _state.value
        if (historyJob?.isActive == true || s.historyPage + 1 >= s.historyPages) return
        _state.update { it.copy(historyMore = MoreState.LOADING) }
        historyJob = viewModelScope.readMore(
            read = { api.history(providerId, itemId, s.historyPage + 1) },
            failed = { _state.update { it.copy(historyMore = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(history = it.history.withMore(next.items) { row -> row.type to row.id }, historyPage = s.historyPage + 1, historyPages = next.pages, historyMore = MoreState.IDLE) }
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

    fun clearNotice() = _state.update { it.copy(notice = null) }

    fun openDialog(d: StockDialog?) = _state.update { it.copy(dialog = d, amount = "", reason = null, stockNote = "", errors = emptyMap()) }
    fun amount(v: String) = _state.update { it.copy(amount = v.take(12), errors = it.errors - QUANTITY) }
    fun reason(v: String) = _state.update { it.copy(reason = v, amount = "", errors = emptyMap()) }
    fun stockNote(v: String) = _state.update { it.copy(stockNote = v.take(EquipmentRules.NOTE_MAX)) }
    private fun problem(field: String, @StringRes text: Int) = _state.update { it.copy(errors = mapOf(field to text)) }

    fun confirmDialog() {
        val s = _state.value
        val item = s.item ?: return
        val dialogFail: (Int) -> Unit = { m -> problem(GENERAL, m) }
        val note = s.stockNote.trim().ifEmpty { null }
        when (s.dialog) {
            StockDialog.INCREASE -> {
                val q = EquipmentRules.quantity(s.amount)
                if (q is Result.Bad) return problem(QUANTITY, q.problem.textRes())
                act(EquipmentNotice(R.string.peq_increased, true), dialogFail) { api.increase(providerId, itemId, EquipmentIncrease((q as Result.Ok).value, note)) }
            }
            StockDialog.ADJUST -> {
                val reason = s.reason ?: return problem(REASON, R.string.peq_reason_required)
                val correction = reason == "COUNT_CORRECTION"
                val q = EquipmentRules.quantity(s.amount, min = if (correction) 0 else 1)
                if (q is Result.Bad) return problem(QUANTITY, q.problem.textRes())
                val n = (q as Result.Ok).value
                val delta = EquipmentRules.delta(reason, n, item.totalQuantity)
                val newTotal = item.totalQuantity + delta
                when {
                    delta == 0 -> return problem(QUANTITY, R.string.peq_adjust_same)
                    newTotal < 0 -> return problem(QUANTITY, R.string.peq_adjust_below_zero)
                    newTotal < item.outQuantity -> return problem(QUANTITY, R.string.peq_err_below_out)
                }
                act(EquipmentNotice(R.string.peq_adjusted, true), dialogFail) { api.adjust(providerId, itemId, EquipmentAdjust(delta, reason, note)) }
            }
            null -> Unit
        }
    }

    // ---- Ver ----

    fun openGive(open: Boolean) {
        _state.update { it.copy(giving = if (open) GiveForm() else null, errors = emptyMap()) }
        if (open) findStudents()
    }
    private fun give(f: (GiveForm) -> GiveForm) = _state.update { s -> s.copy(giving = s.giving?.let(f), errors = emptyMap()) }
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
        val q = _state.value.giving?.search?.trim() ?: return
        give { it.copy(searching = true, searchError = null) }
        viewModelScope.launch {
            try {
                // An empty box lists the first active students
                val found = students.list(providerId, StudentQuery(q = q, status = "ACTIVE")).items
                give { it.copy(searching = false, results = found) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                give { it.copy(searching = false, results = null, searchError = e.toPanelErrorText()) }
            }
        }
    }

    fun confirmGive() {
        val s = _state.value
        val f = s.giving ?: return
        val item = s.item ?: return
        val today = DuesRules.today().toString()
        val fail: (Int) -> Unit = { m -> problem(GENERAL, m) }
        val course = f.courseId
        val courseQuantity = EquipmentRules.quantity(f.courseQuantity)
        val parsed = f.rows.map { it.student.id to EquipmentRules.quantity(it.quantity) }
        // Every problem at once, each at its own field
        val problems = buildMap {
            if (f.returnable == null) put(KIND, R.string.peq_kind_required)
            if (f.givenOn.isEmpty()) put(GIVEN, R.string.peq_v_date_required) else if (f.givenOn > today) put(GIVEN, R.string.peq_given_future)
            if (f.expectedBackOn.isNotEmpty() && f.expectedBackOn < f.givenOn) put(EXPECTED, R.string.peq_expected_before)
            if (f.toCourse) {
                if (course == null) put(COURSE, R.string.peq_need_course)
                (courseQuantity as? Result.Bad)?.let { put(QUANTITY, it.problem.textRes()) }
            } else {
                if (f.rows.isEmpty()) put(STUDENTS, R.string.peq_need_student)
                for ((id, q) in parsed) (q as? Result.Bad)?.let { put(id, it.problem.textRes()) }
            }
        }
        if (problems.isNotEmpty()) { _state.update { it.copy(errors = problems) }; return }
        val returnable = f.returnable ?: return
        val note = f.note.trim().ifEmpty { null }
        val expected = f.expectedBackOn.ifEmpty { null }.takeIf { returnable }
        if (f.toCourse) {
            if (course == null) return
            act(EquipmentNotice(R.string.peq_given, true), fail) {
                api.giveCourse(providerId, itemId, EquipmentGiveCourse(course, (courseQuantity as Result.Ok).value, returnable, f.givenOn, expected, note))
            }
        } else {
            val list = parsed.map { EquipmentGiveStudent(it.first, (it.second as Result.Ok).value) }
            if (list.sumOf { it.quantity } > item.availableQuantity) return fail(R.string.peq_err_not_available)
            act(EquipmentNotice(R.string.peq_given, true), fail) { api.give(providerId, itemId, EquipmentGive(returnable, f.givenOn, expected, note, list)) }
        }
    }

    // ---- Geri al ----

    fun openReturn(l: EquipmentLoan?) = _state.update {
        it.copy(returning = l, returnQuantity = l?.outstandingQuantity?.toString().orEmpty(), condition = null, returnedOn = DuesRules.today().toString(), errors = emptyMap())
    }
    fun returnQuantity(v: String) = _state.update { it.copy(returnQuantity = v.take(12), errors = it.errors - QUANTITY) }
    fun condition(v: String) = _state.update { it.copy(condition = v, errors = it.errors - REASON) }
    fun returnedOn(v: String) = _state.update { it.copy(returnedOn = v, errors = it.errors - GIVEN) }

    fun confirmReturn() {
        val s = _state.value
        val l = s.returning ?: return
        val q = EquipmentRules.quantity(s.returnQuantity, max = l.outstandingQuantity)
        val condition = s.condition
        val problems = buildMap {
            (q as? Result.Bad)?.let { put(QUANTITY, if (it.problem == EquipmentRules.QuantityProblem.TOO_LARGE) R.string.peq_v_return_large else it.problem.textRes()) }
            if (condition == null) put(REASON, R.string.peq_condition_required)
            if (s.returnedOn.isEmpty()) put(GIVEN, R.string.peq_v_date_required)
            else if (s.returnedOn > DuesRules.today().toString()) put(GIVEN, R.string.peq_returned_future)
        }
        if (problems.isNotEmpty() || condition == null) { _state.update { it.copy(errors = problems) }; return }
        act(EquipmentNotice(R.string.peq_returned, true), { m -> problem(GENERAL, m) }) {
            api.returnLoan(providerId, itemId, l.id, EquipmentReturn((q as Result.Ok).value, condition, s.returnedOn))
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
                _state.update { it.copy(working = false, askDelete = false, hasLoans = it.hasLoans || (e as? ApiError)?.code == "EQUIPMENT_HAS_LOANS", notice = EquipmentNotice(equipmentErrorRes(e), false)) }
            }
        }
    }
}
