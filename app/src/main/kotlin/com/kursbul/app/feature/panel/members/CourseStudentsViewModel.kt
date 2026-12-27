package com.kursbul.app.feature.panel.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.api.StudentQuery
import com.kursbul.core.api.StudentSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CourseStudentsState(
    val query: StudentQuery,
    val search: String = "",
    val items: List<StudentSummary> = emptyList(),
    val totalPages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val loading: Boolean = true,
    val error: ErrorText? = null,
) {
    val narrowed: Boolean get() = query.q.isNotEmpty() || query.status != null || query.source != null
}

/** "Bu kursun öğrencileri" (web CourseStudentsSection): the students with an open enrolment in the course, with status, source, sort and search. */
class CourseStudentsViewModel(private val providerId: String, private val courseId: String, private val api: StudentAdmin) : ViewModel() {
    private val _state = MutableStateFlow(CourseStudentsState(StudentQuery(courseId = courseId)))
    val state: StateFlow<CourseStudentsState> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun refresh() = load()
    fun status(s: String?) = show { it.copy(status = s) }
    fun source(s: String?) = show { it.copy(source = s) }
    fun sort(s: String) = show { it.copy(sort = s) }
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() = show { it.copy(q = _state.value.search.trim()) }
    fun clear() {
        _state.update { it.copy(search = "") }
        show { StudentQuery(courseId = courseId, sort = it.sort) }
    }

    /** Another choice starts at the top of the list. */
    private fun show(change: (StudentQuery) -> StudentQuery) {
        _state.update { it.copy(query = change(it.query).copy(page = 0), items = emptyList()) }
        load()
    }

    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.query.page + 1 >= s.totalPages) return
        val next = s.query.copy(page = s.query.page + 1)
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { api.list(providerId, next) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { page ->
            _state.update { it.copy(items = it.items.withMore(page.items) { row -> row.id }, query = next, totalPages = page.totalPages, more = MoreState.IDLE) }
        }
    }

    private fun load() {
        job?.cancel()
        val q = _state.value.query
        _state.update { it.copy(loading = it.items.isEmpty(), error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val page = readPages(q.page + 1, { row -> row.id }) { n -> api.list(providerId, q.copy(page = n)) }
                _state.update { it.copy(loading = false, items = page.items, query = it.query.copy(page = page.page), totalPages = page.totalPages) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toPanelErrorText()) }
            }
        }
    }
}
