package com.kursbul.app.feature.applications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Applications
import com.kursbul.core.api.SearchApi
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ApplicationSummary
import com.kursbul.core.model.ApplicationTryout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ApplicationsUiState(
    val items: List<ApplicationSummary> = emptyList(),
    val totalElements: Long = 0,
    /** The page on screen, counted from 1. */
    val page: Int = 1,
    val totalPages: Int = 1,
    /** The status filter; null = every status. */
    val status: ApplicationStatus? = null,
    val loading: Boolean = true,
    /** A pull to refresh is on its way (the list stays on screen). */
    val refreshing: Boolean = false,
    val error: ErrorText? = null,
    /** The tryout of the rows that wait for one, by application id (the list has none by design, so each is read from its own page). */
    val tryouts: Map<String, ApplicationTryout> = emptyMap(),
) {
    val isEmpty: Boolean get() = !loading && error == null && items.isEmpty() && totalElements == 0L
}

/**
 * Başvurularım (web MyApplicationsView, API doc 19): the applications of this USER, newest first, one page at a time, with a status filter.
 * The list has no tryout details, so a row that waits for a tryout reads them from its own application (best effort, a failure leaves the line out).
 * Answers of an older request are dropped.
 */
class ApplicationsViewModel(
    private val accountId: String,
    private val applications: Applications,
    private val pageSize: Int = SearchApi.PAGE_SIZE,
) : ViewModel() {
    private val _state = MutableStateFlow(ApplicationsUiState())
    val state: StateFlow<ApplicationsUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var tryoutJob: Job? = null

    init {
        load(1)
    }

    fun goTo(page: Int) {
        val s = _state.value
        if (page < 1 || page > s.totalPages || (page == s.page && !s.loading && s.error == null)) return
        load(page)
    }

    /** A status pill of the filter row; null shows every status again. */
    fun filter(status: ApplicationStatus?) {
        if (status == _state.value.status) return
        _state.update { it.copy(status = status) }
        load(1)
    }

    fun retry() = load(_state.value.page)

    private var seenFirstResume = false

    /** The page came back to the front (for example after one application was withdrawn): asks again and keeps the rows meanwhile. */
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
        tryoutJob?.cancel()
        _state.update { it.copy(page = page, loading = !pulled, refreshing = pulled, error = null) }
        job = viewModelScope.launch {
            try {
                val answer = applications.list(accountId, _state.value.status, page - 1, pageSize)
                if (answer.items.isEmpty() && page > 1 && answer.totalPages > 0) {
                    // A page past the end: the last page that exists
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
                        tryouts = emptyMap(),
                    )
                }
                loadTryouts(answer.items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(items = emptyList(), loading = false, refreshing = false, error = e.toErrorText()) }
            }
        }
    }

    private fun loadTryouts(rows: List<ApplicationSummary>) {
        val waiting = rows.filter { it.status == ApplicationStatus.TRYOUT_PENDING }
        if (waiting.isEmpty()) return
        tryoutJob = viewModelScope.launch {
            val found = coroutineScope {
                waiting.map { row ->
                    async {
                        try {
                            applications.get(accountId, row.id).tryout?.let { row.id to it }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: ApiException) {
                            null
                        }
                    }
                }.awaitAll()
            }.filterNotNull().toMap()
            _state.update { it.copy(tryouts = found) }
        }
    }
}
