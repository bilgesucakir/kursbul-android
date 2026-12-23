package com.kursbul.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.api.SearchApi
import com.kursbul.core.model.CourseCard
import com.kursbul.core.search.SearchFilters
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
    /** The filters the list was searched with; the searched text is `filters.q` (null = no text). */
    val filters: SearchFilters = SearchFilters(),
    /** The courses of the page on screen. */
    val items: List<CourseCard> = emptyList(),
    val totalElements: Long = 0,
    /** The page on screen, counted from 1 (what the pager shows). */
    val page: Int = 1,
    /** At least 1, so the pager always shows "1" (web search page, owner review W11). */
    val totalPages: Int = 1,
    /** A page is on its way. */
    val loading: Boolean = true,
    /** A pulled reload is running (the list stays until the answer comes). */
    val refreshing: Boolean = false,
    /** The page failed: the screen shows the error state with a retry. */
    val error: ErrorText? = null,
) {
    /** The search worked and found nothing. */
    val isEmpty: Boolean get() = !loading && error == null && items.isEmpty()

    /** The text the list was searched with (null = no text). */
    val submitted: String? get() = filters.q
}

/**
 * Ara: the text box and the result list of `GET /courses/search`, one page at a time with numbered pages under it (like the web: < 1 … 4 5 6 … 20 >).
 * Starts with the newest courses (no text, no sort: the API default). A new search goes back to page 1; any answer still on its way for an
 * older request is dropped. The order of the list is the API's; nothing is sorted here.
 */
class SearchViewModel(
    private val catalog: PublicCatalog,
    private val pageSize: Int = SearchApi.PAGE_SIZE,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        load(1)
    }

    fun onText(value: String) = _state.update { it.copy(text = value.take(SearchApi.MAX_QUERY_LENGTH)) }

    /** Searches for the typed text (the keyboard's search key), from page 1. */
    fun submit() {
        val text = _state.value.text.trim()
        _state.update { it.copy(text = text, filters = it.filters.copy(q = text.ifEmpty { null })) }
        load(1)
    }

    /** Empties the box; when a text search was showing, the list goes back to the other filters, page 1. */
    fun clear() {
        val wasSearching = _state.value.filters.q != null
        _state.update { it.copy(text = "", filters = it.filters.copy(q = null)) }
        if (wasSearching) load(1)
    }

    /** Takes new filters (the text stays what was searched), normalised, and reloads from page 1. */
    fun setFilters(filters: SearchFilters) {
        _state.update { it.copy(filters = filters.copy(q = it.filters.q).normalized()) }
        load(1)
    }

    /** "Temizle": every filter, the place and the sort go; the searched text stays. */
    fun clearFilters() = setFilters(_state.value.filters.withoutFilters())

    /** "Tüm aramayı temizle": the text and every filter. */
    fun clearAll() {
        _state.update { it.copy(text = "", filters = SearchFilters()) }
        load(1)
    }

    /** Pull to refresh on Ara (owner 2026-12-23): back to the default search, the text and every filter gone, page 1. */
    fun refresh() {
        _state.update { it.copy(text = "", filters = SearchFilters()) }
        load(1, pulled = true)
    }

    /** Starts from the answers of the course finder (the text is dropped, as the web does). */
    fun applyFinder(filters: SearchFilters) {
        _state.update { it.copy(text = "", filters = filters.copy(q = null).normalized()) }
        load(1)
    }

    /** Opens page [page] (from 1) of the current search. Ignores pages outside the list and the page already on screen. */
    fun goTo(page: Int) {
        val s = _state.value
        if (page < 1 || page > s.totalPages || (page == s.page && !s.loading && s.error == null)) return
        load(page)
    }

    /** Asks for the page that failed again. */
    fun retry() {
        if (_state.value.error != null) load(_state.value.page)
    }

    private fun load(page: Int, pulled: Boolean = false) {
        job?.cancel()
        _state.update { it.copy(page = page, loading = !pulled, refreshing = pulled, error = null) }
        val filters = _state.value.filters
        job = viewModelScope.launch {
            try {
                val answer = catalog.search(filters, page - 1, pageSize)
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
}
