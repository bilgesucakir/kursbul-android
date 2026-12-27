package com.kursbul.app.feature.panel.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.Providers
import com.kursbul.core.model.CourseCounts
import com.kursbul.core.model.CourseSort
import com.kursbul.core.model.CourseStatus
import com.kursbul.core.model.PanelCourse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Kurslar list shows (web CoursesView): the status filter, the name search, the order and the rows read so far. */
data class CoursesState(
    val status: CourseStatus? = null,
    val sort: CourseSort = CourseSort.NEWEST,
    /** What is typed, and the part of it the list was asked for. */
    val search: String = "",
    val q: String = "",
    /** Only the published ones are shown, against the plan limit. */
    val counts: CourseCounts? = null,
    val items: List<PanelCourse> = emptyList(),
    /** The last page on screen, from 0. */
    val page: Int = 0,
    val totalPages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
) {
    val narrowed: Boolean get() = status != null || q.isNotEmpty()
}

/** The kurum's courses, newest first by default. The list grows by 10 rows as the person scrolls. */
class PanelCoursesViewModel(private val providerId: String, private val providers: Providers) : ViewModel() {
    private val _state = MutableStateFlow(CoursesState())
    val state: StateFlow<CoursesState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
    }

    fun filter(status: CourseStatus?) = show { it.copy(status = status) }
    fun sort(sort: CourseSort) = show { it.copy(sort = sort) }
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() = show { it.copy(q = it.search.trim()) }
    fun clear() = show { it.copy(status = null, search = "", q = "") }

    /** Another choice starts at the top of the list. */
    private fun show(change: (CoursesState) -> CoursesState) {
        _state.update { change(it).copy(page = 0) }
        load()
    }

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.page + 1 >= s.totalPages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { providers.coursePage(providerId, s.status, s.sort, s.page + 1, PAGE_SIZE, s.q) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(items = it.items.withMore(next.items) { row -> row.id }, page = s.page + 1, totalPages = next.totalPages, more = MoreState.IDLE) }
        }
    }

    fun retry() = load()

    fun refresh() = load(pulled = true)

    /** Back from a course page: what changed there (status, name, deletion) shows without a spinner. */
    fun onResumed() {
        if (!_state.value.loading) load(quiet = true)
    }

    private fun load(pulled: Boolean = false, quiet: Boolean = false) {
        job?.cancel()
        val s = _state.value
        _state.update { it.copy(loading = !pulled && !quiet, refreshing = pulled, failed = false, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val counts = runCatchingApi { providers.courseCounts(providerId) }
                val page = readPages(s.page + 1, { row -> row.id }) { n -> providers.coursePage(providerId, s.status, s.sort, n, PAGE_SIZE, s.q) }
                _state.update {
                    it.copy(
                        counts = counts ?: it.counts, items = page.items, page = page.page, totalPages = page.totalPages,
                        loading = false, refreshing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, refreshing = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }

    /** The counts are only labels: a failed count call never hides the list. */
    private suspend fun <T> runCatchingApi(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        const val PAGE_SIZE = 10
    }
}
