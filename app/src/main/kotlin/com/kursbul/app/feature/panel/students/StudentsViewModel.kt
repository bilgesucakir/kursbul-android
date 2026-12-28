package com.kursbul.app.feature.panel.students

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.Providers
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.api.StudentCounts
import com.kursbul.core.api.StudentQuery
import com.kursbul.core.api.StudentSummary
import com.kursbul.core.model.PanelCourse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudentsState(
    val query: StudentQuery = StudentQuery(status = "ACTIVE"),
    val search: String = "",
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    /** Join requests that wait for an answer, over every course. */
    val pendingJoins: Int = 0,
    val items: List<StudentSummary> = emptyList(),
    val totalPages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val counts: StudentCounts? = null,
    val courses: List<PanelCourse> = emptyList(),
) {
    /** Anything but the first view, which is the active students. */
    val narrowed: Boolean get() = query.status != "ACTIVE" || query.q.isNotBlank() || query.courseId != null || query.source != null

    /** No student at all, not even a passive one: nothing to filter. */
    val none: Boolean get() = !loading && !narrowed && items.isEmpty() && counts?.total == 0
}

/** Kurum › Öğrenciler (web StudentsView): status tabs with counts, course and source filters, name search, sort; the list grows as the person scrolls. */
class StudentsViewModel(private val providerId: String, private val api: StudentAdmin, private val panel: Providers) : ViewModel() {
    private val _state = MutableStateFlow(StudentsState())
    val state: StateFlow<StudentsState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch {
            runCatching { panel.courses(providerId).items }.getOrNull()?.let { all -> _state.update { it.copy(courses = all.filter { c -> c.status != "ARCHIVED" }, pendingJoins = all.sumOf { c -> c.pendingJoinCount }) } }
        }
    }

    fun retry() = load()

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.query.page + 1 >= s.totalPages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { api.list(providerId, s.query.copy(page = s.query.page + 1)) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(items = it.items.withMore(next.items) { row -> row.id }, query = s.query.copy(page = s.query.page + 1), totalPages = next.totalPages, more = MoreState.IDLE) }
        }
    }

    fun refresh() = load()

    private fun set(q: StudentQuery) {
        _state.update { it.copy(query = q) }
        load()
    }

    fun status(s: String?) = set(_state.value.query.copy(status = s, page = 0))
    fun course(id: String?) = set(_state.value.query.copy(courseId = id, page = 0))
    fun source(s: String?) = set(_state.value.query.copy(source = s, page = 0))
    fun sort(s: String) = set(_state.value.query.copy(sort = s, page = 0))
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() = set(_state.value.query.copy(q = _state.value.search.trim(), page = 0))
    fun clear() {
        _state.update { it.copy(search = "") }
        set(StudentQuery(status = "ACTIVE", sort = _state.value.query.sort))
    }

    private fun load() {
        job?.cancel()
        val q = _state.value.query
        _state.update { it.copy(loading = it.items.isEmpty(), failed = false, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                // a scope of its own: a failed part lands in the catch below instead of ending the app
                coroutineScope {
                    val page = async { readPages(q.page + 1, { row -> row.id }) { n -> api.list(providerId, q.copy(page = n)) } }
                    val counts = async { runCatching { api.counts(providerId, q) }.getOrNull() }
                    val p = page.await()
                    _state.update { it.copy(loading = false, items = p.items, query = it.query.copy(page = p.page), totalPages = p.totalPages, counts = counts.await() ?: it.counts) }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }
}
