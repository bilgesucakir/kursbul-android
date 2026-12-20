package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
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
    /** The page on screen, counted from 1. */
    val page: Int = 1,
    val totalPages: Int = 1,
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
 * Kaydettiklerim (web SavedView, API doc 17): the courses this USER saved, newest first, one page at a time like Ara.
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

    fun goTo(page: Int) {
        val s = _state.value
        if (page < 1 || page > s.totalPages || (page == s.page && !s.loading && s.error == null)) return
        load(page)
    }

    fun retry() = load(_state.value.page)

    private var seenFirstResume = false

    /**
     * The page came back to the front (for example from a course page where the heart was tapped): asks for the page on screen again and
     * keeps the rows meanwhile. The first call (the page just opened and loads by itself) does nothing.
     */
    fun onResumed() {
        if (!seenFirstResume) {
            seenFirstResume = true
            return
        }
        if (!_state.value.loading) load(_state.value.page, pulled = true)
    }

    /** Pull to refresh: asks for the page on screen again and keeps the rows until the answer comes. */
    fun refresh() = load(_state.value.page, pulled = true)

    private fun load(page: Int, pulled: Boolean = false) {
        job?.cancel()
        _state.update { it.copy(page = page, loading = !pulled, refreshing = pulled, error = null) }
        job = viewModelScope.launch {
            try {
                val answer = actions.savedCourses(accountId, page - 1, pageSize)
                if (answer.items.isEmpty() && page > 1 && answer.totalPages > 0) {
                    // A page past the end (the last row of the last page was removed): the last page that exists
                    load(answer.totalPages.coerceAtMost(page - 1).coerceAtLeast(1))
                    return@launch
                }
                _state.update {
                    it.copy(
                        items = answer.items,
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
                // The page emptied but more courses exist: show what is there now
                if (s.items.isEmpty() && s.totalElements > 0) load(s.page)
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
