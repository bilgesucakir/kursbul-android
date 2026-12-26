package com.kursbul.app.feature.panel.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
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

/** What the Kurslar list shows (web CoursesView): the status filter with its counts, the order and one page of rows. */
data class CoursesState(
    val status: CourseStatus? = null,
    val sort: CourseSort = CourseSort.NEWEST,
    val counts: CourseCounts? = null,
    val items: List<PanelCourse> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
)

/** The kurum's courses, newest first by default. Phone pages are 10 rows, as on the web (LIST_SIZE_PHONE). */
class PanelCoursesViewModel(private val providerId: String, private val providers: Providers) : ViewModel() {
    private val _state = MutableStateFlow(CoursesState())
    val state: StateFlow<CoursesState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
    }

    fun filter(status: CourseStatus?) {
        if (status == _state.value.status) return
        _state.update { it.copy(status = status, page = 0) }
        load()
    }

    fun goTo(page: Int) {
        _state.update { it.copy(page = page) }
        load()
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
        _state.update { it.copy(loading = !pulled && !quiet, refreshing = pulled, failed = false) }
        job = viewModelScope.launch {
            try {
                val counts = runCatchingApi { providers.courseCounts(providerId) }
                var page = providers.coursePage(providerId, s.status, s.sort, s.page, PAGE_SIZE)
                if (page.items.isEmpty() && s.page > 0) page = providers.coursePage(providerId, s.status, s.sort, 0, PAGE_SIZE) // the last row of the last page went away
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
