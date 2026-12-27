package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.toErrorText
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.SearchApi
import com.kursbul.core.api.UserActions
import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.SavedCourse
import com.kursbul.core.search.SavedCourses
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The course that was just taken off the list, for "Geri al". */
data class RemovedCourse(val id: String, val name: String)

data class SavedUiState(
    val items: List<SavedCourse> = emptyList(),
    val totalElements: Long = 0,
    /** How many pages are on screen. */
    val page: Int = 1,
    val totalPages: Int = 1,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val loading: Boolean = true,
    /** A pull to refresh is on its way (the list stays on screen). */
    val refreshing: Boolean = false,
    val error: ErrorText? = null,
    val removed: RemovedCourse? = null,
    /** The words of a heart or undo that the API refused. */
    val failed: ErrorText? = null,
) {
    val isEmpty: Boolean get() = !loading && error == null && items.isEmpty() && totalElements == 0L
}

/**
 * Kaydettiklerim (web SavedView, API doc 17): the courses this USER saved, newest first; the list grows as the person scrolls, like Ara.
 * The heart on a row removes the course; the page then offers "Geri al" and keeps it until the next action (nothing disappears by itself).
 * The API leaves out a saved course that is not public now, so every row can be opened. Answers of an older request are dropped.
 */
class SavedViewModel(
    private val accountId: String,
    private val actions: UserActions,
    private val saved: SavedCourses,
    private val pageSize: Int = SearchApi.PAGE_SIZE,
) : ViewModel() {
    private val _state = MutableStateFlow(SavedUiState())
    val state: StateFlow<SavedUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load(1)
    }

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.page >= s.totalPages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { actions.savedCourses(accountId, s.page, pageSize) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(items = it.items.withMore(next.items) { row -> row.card.id }, page = s.page + 1, totalPages = next.totalPages.coerceAtLeast(1), more = MoreState.IDLE) }
        }
    }

    fun retry() = load(_state.value.page)

    private var seenFirstResume = false

    /**
     * The page came back to the front (for example from a course page where the heart was tapped): asks for the rows on screen again and
     * keeps the rows meanwhile. The first call (the page just opened and loads by itself) does nothing.
     */
    fun onResumed() {
        if (!seenFirstResume) {
            seenFirstResume = true
            return
        }
        if (!_state.value.loading) load(_state.value.page, pulled = true)
    }

    /** Pull to refresh: asks for the rows on screen again and keeps the rows until the answer comes. */
    fun refresh() = load(_state.value.page, pulled = true)

    private fun load(page: Int, pulled: Boolean = false) {
        job?.cancel()
        _state.update { it.copy(page = page, loading = !pulled, refreshing = pulled, error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val answer = readPages(page, { row -> row.card.id }) { n -> actions.savedCourses(accountId, n, pageSize) }
                _state.update {
                    it.copy(
                        items = answer.items,
                        page = answer.page + 1,
                        totalElements = answer.totalElements,
                        totalPages = answer.totalPages.coerceAtLeast(1),
                        loading = false,
                        refreshing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(items = emptyList(), loading = false, refreshing = false, error = e.toErrorText()) }
            }
        }
    }

    /** The heart of a row: the course goes off the server list first; the row goes and "Geri al" appears only when the API said yes. */
    fun unsave(card: CourseCard) {
        _state.update { it.copy(failed = null) }
        viewModelScope.launch {
            try {
                saved.set(accountId, card.id, false)
                _state.update {
                    it.copy(
                        items = it.items.filterNot { entry -> entry.card.id == card.id },
                        totalElements = (it.totalElements - 1).coerceAtLeast(0),
                        removed = RemovedCourse(card.id, card.name),
                    )
                }
                val s = _state.value
                // The courses after it moved up by one: read them again, so that the next ones skip none
                if (s.page < s.totalPages) load(s.page, pulled = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(failed = e.toErrorText()) }
            }
        }
    }

    /** "Geri al": saves the removed course again and reads the page again. */
    fun undo() {
        val removed = _state.value.removed ?: return
        _state.update { it.copy(removed = null, failed = null) }
        viewModelScope.launch {
            try {
                saved.set(accountId, removed.id, true)
                load(_state.value.page, pulled = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(removed = removed, failed = e.toErrorText()) }
            }
        }
    }

    fun dismissFailed() = _state.update { it.copy(failed = null) }
}
