package com.kursbul.app.feature.panel.students

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.EquipmentLoan
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.api.StudentAttendancePage
import com.kursbul.core.model.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One section: [data] null while it loads the first time. */
data class Section<T>(val data: T? = null, val failed: Boolean = false, val error: ErrorText? = null)

data class HeldEquipment(val held: Int, val open: List<EquipmentLoan>, val past: List<EquipmentLoan>, val page: Int, val hasMore: Boolean)

data class AttendanceFilter(val courseId: String? = null, val from: String = "", val to: String = "") {
    val active: Boolean get() = this != AttendanceFilter()
}

data class StudentHistoryState(
    val attendance: Section<StudentAttendancePage> = Section(),
    /** The dates as picked; [applied] is what the list shows. */
    val filter: AttendanceFilter = AttendanceFilter(),
    val applied: AttendanceFilter = AttendanceFilter(),
    @StringRes val rangeError: Int? = null,
    val dues: Section<Page<DuesRecord>> = Section(),
    val attendanceMore: MoreState = MoreState.IDLE,
    val duesMore: MoreState = MoreState.IDLE,
    val equipment: Section<HeldEquipment> = Section(),
    val moreBusy: Boolean = false,
)

/** The student's Yoklama, Aidat and Malzeme (web StudentAttendance, StudentDues, StudentEquipment): reads, open on every plan. */
class StudentHistoryViewModel(private val providerId: String, private val studentId: String, private val api: StudentAdmin) : ViewModel() {
    private val _state = MutableStateFlow(StudentHistoryState())
    val state: StateFlow<StudentHistoryState> = _state.asStateFlow()
    private var attendanceJob: Job? = null
    private var duesJob: Job? = null
    private var equipmentJob: Job? = null

    init {
        loadAttendance()
        loadDues()
        loadEquipment()
    }

    /** Runs [block]; a failure goes to [failed], a cancelled run changes nothing. */
    private fun read(failed: (ErrorText) -> Unit, block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            failed(e.toPanelErrorText())
        }
    }

    fun loadAttendance() {
        val f = _state.value.applied
        attendanceJob?.cancel()
        _state.update { it.copy(attendanceMore = MoreState.IDLE) }
        attendanceJob = read({ why -> _state.update { it.copy(attendance = it.attendance.copy(failed = true, error = why)) } }) {
            val res = readAttendance(f, 0)
            _state.update { it.copy(attendance = Section(res)) }
        }
    }

    private suspend fun readAttendance(f: AttendanceFilter, page: Int) =
        api.attendance(providerId, studentId, f.courseId, f.from.ifEmpty { null }, f.to.ifEmpty { null }, page)

    fun moreAttendance() {
        val shown = _state.value.attendance.data ?: return
        val f = _state.value.applied
        if (attendanceJob?.isActive == true || shown.page + 1 >= shown.totalPages) return
        _state.update { it.copy(attendanceMore = MoreState.LOADING) }
        attendanceJob = viewModelScope.readMore(
            read = { readAttendance(f, shown.page + 1) },
            failed = { _state.update { it.copy(attendanceMore = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(attendance = Section(next.copy(items = shown.items.withMore(next.items) { row -> row.sessionId })), attendanceMore = MoreState.IDLE) }
        }
    }

    /** The course and the dates apply at once; a start after the end is only marked. */
    fun filter(change: (AttendanceFilter) -> AttendanceFilter) {
        val f = change(_state.value.filter)
        if (f.from.isNotEmpty() && f.to.isNotEmpty() && f.from > f.to) {
            _state.update { it.copy(filter = f, rangeError = R.string.phis_range_order) }
            return
        }
        _state.update { it.copy(filter = f, applied = f, rangeError = null) }
        loadAttendance()
    }

    fun loadDues() {
        duesJob?.cancel()
        _state.update { it.copy(duesMore = MoreState.IDLE) }
        duesJob = read({ why -> _state.update { it.copy(dues = it.dues.copy(failed = true, error = why)) } }) {
            val res = api.dues(providerId, studentId, 0)
            _state.update { it.copy(dues = Section(res)) }
        }
    }

    fun moreDues() {
        val shown = _state.value.dues.data ?: return
        if (duesJob?.isActive == true || !shown.hasMore) return
        _state.update { it.copy(duesMore = MoreState.LOADING) }
        duesJob = viewModelScope.readMore(
            read = { api.dues(providerId, studentId, shown.page + 1) },
            failed = { _state.update { it.copy(duesMore = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(dues = Section(next.copy(items = shown.items.withMore(next.items) { row -> row.id })), duesMore = MoreState.IDLE) }
        }
    }

    fun loadEquipment() {
        equipmentJob?.cancel()
        equipmentJob = read({ why -> _state.update { it.copy(equipment = it.equipment.copy(failed = true, error = why), moreBusy = false) } }) {
            coroutineScope {
                val open = async { api.equipment(providerId, studentId, "OPEN", 0, OPEN_SIZE) }
                val past = async { api.equipment(providerId, studentId, "CLOSED", 0) }
                val o = open.await()
                val p = past.await().loans
                _state.update { it.copy(equipment = Section(HeldEquipment(o.heldNowQuantity, o.loans.items, p.items, 0, p.pages > 1)), moreBusy = false) }
            }
        }
    }

    fun moreEquipment() {
        val e = _state.value.equipment.data ?: return
        if (_state.value.moreBusy) return
        _state.update { it.copy(moreBusy = true) }
        equipmentJob = read({ why -> _state.update { it.copy(equipment = it.equipment.copy(failed = true, error = why), moreBusy = false) } }) {
            val next = e.page + 1
            val p = api.equipment(providerId, studentId, "CLOSED", next).loans
            _state.update { it.copy(equipment = Section(e.copy(past = e.past + p.items, page = next, hasMore = next + 1 < p.pages)), moreBusy = false) }
        }
    }

    private companion object {
        const val OPEN_SIZE = 100
    }
}
