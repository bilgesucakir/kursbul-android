package com.kursbul.app.feature.panel.duespage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.DuesOverview
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.DuesRecordSort
import com.kursbul.core.api.DuesStatusRow
import com.kursbul.core.api.DuesStatusSort
import com.kursbul.core.api.Providers
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.Page
import com.kursbul.core.model.PanelCourse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A row of one of the two lists. */
sealed interface DuesRow {
    val key: String

    data class Unpaid(val row: DuesStatusRow) : DuesRow {
        override val key: String get() = row.enrolmentId.ifEmpty { "${row.courseId}-${row.studentId}" }
    }

    data class Payment(val record: DuesRecord) : DuesRow {
        override val key: String get() = record.id
    }
}

data class DuesPageState(
    /** Ödemeler instead of Ödenmeyenler. */
    val payments: Boolean = false,
    val course: String? = null,
    val search: String = "",
    val q: String = "",
    /** The paid-on range of Ödemeler, both included; empty for no limit. */
    val from: String = "",
    val to: String = "",
    val unpaidSort: DuesStatusSort = DuesStatusSort.PAID_UNTIL_ASC,
    val paymentSort: DuesRecordSort = DuesRecordSort.PAID_ON_DESC,
    val rows: List<DuesRow> = emptyList(),
    val page: Int = 0,
    val pages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val loading: Boolean = true,
    val error: ErrorText? = null,
    /** Students or payments and their sum, over every match. */
    val count: Long = 0,
    val sum: Double = 0.0,
    /** The paid courses; null while they are read. */
    val courses: List<PanelCourse>? = null,
) {
    val narrowed: Boolean get() = course != null || q.isNotEmpty() || from.isNotEmpty() || to.isNotEmpty()

    /** Where a payment can be entered: an archived course only shows its old ones. */
    val enterable: List<PanelCourse> get() = courses.orEmpty().filter { it.status != "ARCHIVED" }

    /** A course paid per lesson has no fixed payment day, so its students are never in Ödenmeyenler. */
    val openEnded: Boolean get() = courses.orEmpty().any { it.billingPeriod == BillingPeriod.PER_SESSION && (course == null || course == it.id) }
}

/** Kurum › Aidat (web DuesView): who has not paid and every payment, over all courses. Only shows; payments are entered in the course. */
class DuesPageViewModel(private val providerId: String, private val api: DuesOverview, private val providers: Providers) : ViewModel() {
    private val _state = MutableStateFlow(DuesPageState())
    val state: StateFlow<DuesPageState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch {
            // An archived course stays in the filter: its old payments are still listed
            val paid = try {
                providers.courses(providerId).items.filter { !it.free && it.billingPeriod != null }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                emptyList() // the filter and "Aidat gir" are left out; the lists work without them
            }
            _state.update { it.copy(courses = paid) }
        }
    }

    /** The course and the name stay; the range and the order belong to one list. */
    fun show(payments: Boolean) {
        if (payments != _state.value.payments) change { it.copy(payments = payments, from = "", to = "", unpaidSort = DuesStatusSort.PAID_UNTIL_ASC, paymentSort = DuesRecordSort.PAID_ON_DESC) }
    }

    fun course(id: String?) = change { it.copy(course = id) }
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() = change { it.copy(q = it.search.trim()) }
    fun dates(from: String, to: String) = change { it.copy(from = from, to = to) }
    fun sortUnpaid(s: DuesStatusSort) = change { it.copy(unpaidSort = s) }
    fun sortPayments(s: DuesRecordSort) = change { it.copy(paymentSort = s) }
    fun clear() = change { it.copy(course = null, search = "", q = "", from = "", to = "") }
    fun retry() = load()

    /** Back from the course, where a payment may have been entered. */
    fun onResumed() {
        if (!_state.value.loading) load()
    }

    /** Another choice starts at the top of the list. */
    private fun change(how: (DuesPageState) -> DuesPageState) {
        _state.update { how(it).copy(rows = emptyList(), page = 0, pages = 0) }
        load()
    }

    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.page + 1 >= s.pages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { read(s, s.page + 1) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(rows = it.rows.withMore(next.items) { row -> row.key }, page = s.page + 1, pages = next.totalPages, more = MoreState.IDLE) }
        }
    }

    private suspend fun read(s: DuesPageState, page: Int): Page<DuesRow> =
        if (s.payments) {
            val res = api.records(providerId, s.course, s.q, s.from, s.to, s.paymentSort, page)
            _state.update { it.copy(count = res.totalElements, sum = res.totalAmount) }
            Page(res.items.map { DuesRow.Payment(it) }, res.page, res.size, res.totalElements, res.totalPages)
        } else {
            val res = api.unpaid(providerId, s.course, s.q, s.unpaidSort, page)
            _state.update { it.copy(count = res.overdueStudentCount.toLong(), sum = res.overdueAmount) }
            Page(res.items.map { DuesRow.Unpaid(it) }, res.page, res.size, res.totalElements, res.totalPages)
        }

    private fun load() {
        job?.cancel()
        val s = _state.value
        _state.update { it.copy(loading = it.rows.isEmpty(), error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val page = readPages(s.page + 1, { row -> row.key }) { n -> read(s, n) }
                _state.update { it.copy(loading = false, rows = page.items, page = page.page, pages = page.totalPages) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toPanelErrorText()) }
            }
        }
    }
}
