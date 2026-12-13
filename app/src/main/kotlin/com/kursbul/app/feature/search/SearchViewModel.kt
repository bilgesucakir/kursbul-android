package com.kursbul.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.api.SearchApi
import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    /** What is typed in the box. */
    val text: String = "",
    /** The text the list was searched with (null = no text). */
    val submitted: String? = null,
    val items: List<CourseCard> = emptyList(),
    val totalElements: Long = 0,
    val hasMore: Boolean = false,
    /** The first page is on its way. */
    val loading: Boolean = true,
    /** A next page is on its way. */
    val loadingMore: Boolean = false,
    /** The first page failed: the screen shows the error state with a retry. */
    val error: ErrorText? = null,
    /** A next page failed: the list stays and a retry sits under it. */
    val moreError: ErrorText? = null,
) {
    /** The search worked and found nothing. */
    val isEmpty: Boolean get() = !loading && error == null && items.isEmpty()
}

/**
 * Ara: the text box and the paged list of `GET /courses/search` (no filters or map yet). Starts with the newest courses (no text, no sort:
 * the API default). A new search drops the old list and any answer still on its way; the next page is asked for at the end of the
 * list and added without doubles. The order of the list is the API's; nothing is sorted here.
 */
class SearchViewModel(
    private val catalog: PublicCatalog,
    private val pageSize: Int = SearchApi.PAGE_SIZE,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var nextPage = 0

    init {
        reload()
    }

    fun onText(value: String) = _state.update { it.copy(text = value.take(SearchApi.MAX_QUERY_LENGTH)) }

    /** Searches for the typed text (the keyboard's search key). */
    fun submit() {
        val text = _state.value.text.trim()
        _state.update { it.copy(text = text, submitted = text.ifEmpty { null }) }
        reload()
    }

    /** Empties the box; when a text search was showing, the list goes back to all courses. */
    fun clear() {
        val wasSearching = _state.value.submitted != null
        _state.update { it.copy(text = "", submitted = null) }
        if (wasSearching) reload()
    }

    /** The retry of whatever failed last: the first page, else the next one. */
    fun retry() {
        val s = _state.value
        when {
            s.error != null -> reload()
            s.moreError != null -> {
                _state.update { it.copy(moreError = null) }
                loadMore()
            }
        }
    }

    /** Called when the end of the list is near. Does nothing while a page is on its way, after a failed page (retry asks again), or at the end. */
    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || !s.hasMore || s.error != null || s.moreError != null) return
        _state.update { it.copy(loadingMore = true, moreError = null) }
        val page = nextPage
        val query = s.submitted
        job = launchFetch(query, page) { answer ->
            val known = _state.value.items.mapTo(HashSet()) { it.id }
            _state.update {
                it.copy(
                    items = it.items + answer.items.filter { card -> card.id !in known },
                    totalElements = answer.totalElements,
                    hasMore = answer.hasMore,
                    loadingMore = false,
                )
            }
            nextPage = page + 1
        }
    }

    private fun reload() {
        job?.cancel()
        nextPage = 0
        _state.update { it.copy(items = emptyList(), totalElements = 0, hasMore = false, loading = true, loadingMore = false, error = null, moreError = null) }
        val query = _state.value.submitted
        job = launchFetch(query, 0) { answer ->
            _state.update { it.copy(items = answer.items, totalElements = answer.totalElements, hasMore = answer.hasMore, loading = false) }
            nextPage = 1
        }
    }

    private fun launchFetch(query: String?, page: Int, onAnswer: (Page<CourseCard>) -> Unit): Job =
        viewModelScope.launch {
            try {
                onAnswer(catalog.searchCourses(query, page, pageSize))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val text = e.toErrorText()
                _state.update {
                    if (page == 0) it.copy(loading = false, error = text) else it.copy(loadingMore = false, moreError = text)
                }
            }
        }
}
