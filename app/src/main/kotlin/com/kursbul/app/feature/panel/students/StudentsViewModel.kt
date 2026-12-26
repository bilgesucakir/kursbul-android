package com.kursbul.app.feature.panel.students

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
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
    val counts: StudentCounts? = null,
    val courses: List<PanelCourse> = emptyList(),
) {
    /** A filter other than the default status narrows the list. */
    val narrowed: Boolean get() = query.q.isNotBlank() || query.courseId != null || query.source != null
}

/** Kurum › Öğrenciler (web StudentsView): status tabs with counts, course and source filters, name search, sort and pages of 10. */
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
    fun refresh() = load()

    private fun set(q: StudentQuery) {
        _state.update { it.copy(query = q) }
        load()
    }

    fun status(s: String?) = set(_state.value.query.copy(status = s, page = 0))
    fun course(id: String?) = set(_state.value.query.copy(courseId = id, page = 0))
    fun source(s: String?) = set(_state.value.query.copy(source = s, page = 0))
    fun sort(s: String) = set(_state.value.query.copy(sort = s, page = 0))
    fun goTo(page: Int) = set(_state.value.query.copy(page = page))
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() = set(_state.value.query.copy(q = _state.value.search.trim(), page = 0))
    /** The × of the search chip. */
    fun clearSearch() {
        _state.update { it.copy(search = "") }
        search()
    }
    fun clear() {
        _state.update { it.copy(search = "") }
        set(StudentQuery(status = "ACTIVE", sort = _state.value.query.sort))
    }

    private fun load() {
        job?.cancel()
        val q = _state.value.query
        _state.update { it.copy(loading = it.items.isEmpty(), failed = false) }
        job = viewModelScope.launch {
            try {
                // a scope of its own: a failed part lands in the catch below instead of ending the app
                coroutineScope {
                    val page = async { api.list(providerId, q) }
                    val counts = async { runCatching { api.counts(providerId, q) }.getOrNull() }
                    val p = page.await()
                    _state.update { it.copy(loading = false, items = p.items, totalPages = p.totalPages, counts = counts.await() ?: it.counts) }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }
}
