package com.kursbul.app.feature.applications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Applications
import com.kursbul.core.api.MyCourses
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ApplicationSummary
import com.kursbul.core.model.ApplicationTryout
import com.kursbul.core.search.OwnChoices
import com.kursbul.core.search.OwnQuery
import com.kursbul.core.search.OwnRow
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
    /** Every application of the account; [items] are the ones the status and the tools let through. */
    val all: List<ApplicationSummary> = emptyList(),
    val query: OwnQuery = OwnQuery(),
    /** The status filter; null = every status. */
    val status: ApplicationStatus? = null,
    val loading: Boolean = true,
    /** A pull to refresh is on its way (the list stays on screen). */
    val refreshing: Boolean = false,
    val error: ErrorText? = null,
    /** The tryout of the rows that wait for one, by application id (the list has none by design, so each is read from its own page). */
    val tryouts: Map<String, ApplicationTryout> = emptyMap(),
) {
    val items: List<ApplicationSummary> = query.apply(all.filter { status == null || it.status == status }) { it.ownRow() }
    val choices: OwnChoices = OwnChoices.of(all.map { it.ownRow() })
    /** Not one application, so nothing to filter either. */
    val isEmpty: Boolean get() = !loading && error == null && all.isEmpty()
}

private fun ApplicationSummary.ownRow() = OwnRow(courseType, courseName, providerName, listOf(applicantFirstName, applicantLastName).filter { it.isNotBlank() }.joinToString(" "))

/**
 * Başvurularım (web MyApplicationsView, API doc 19): the applications of this USER, all read at once: the status, the search, the filters and Sırala work on the phone, as on iOS.
 * The list has no tryout details, so a row that waits for a tryout reads them from its own application (best effort, a failure leaves the line out).
 * Answers of an older request are dropped.
 */
class ApplicationsViewModel(
    private val accountId: String,
    private val applications: Applications,
    private val pageSize: Int = MyCourses.LIST_SIZE,
) : ViewModel() {
    private val _state = MutableStateFlow(ApplicationsUiState())
    val state: StateFlow<ApplicationsUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var tryoutJob: Job? = null

    init {
        load()
    }

    /** A status pill of the filter row; null shows every status again. */
    fun filter(status: ApplicationStatus?) = _state.update { it.copy(status = status) }

    fun query(q: OwnQuery) = _state.update { it.copy(query = q) }

    /** Every application again: no status, search or filter. */
    fun clear() = _state.update { it.copy(status = null, query = it.query.cleared()) }

    fun retry() = load()

    private var seenFirstResume = false

    /** The page came back to the front (for example after one application was withdrawn): asks again and keeps the rows meanwhile. */
    fun onResumed() {
        if (!seenFirstResume) {
            seenFirstResume = true
            return
        }
        if (!_state.value.loading) load(pulled = true)
    }

    /** Pull to refresh: asks for the rows again and keeps the rows until the answer comes. */
    fun refresh() = load(pulled = true)

    private fun load(pulled: Boolean = false) {
        job?.cancel()
        tryoutJob?.cancel()
        _state.update { it.copy(loading = !pulled, refreshing = pulled, error = null) }
        job = viewModelScope.launch {
            try {
                val answer = readPages(Int.MAX_VALUE, { row -> row.id }) { n -> applications.list(accountId, null, n, pageSize) }
                _state.update {
                    it.copy(
                        all = answer.items,
                        loading = false,
                        refreshing = false,
                    )
                }
                loadTryouts(answer.items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(all = emptyList(), loading = false, refreshing = false, error = e.toErrorText()) }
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
            _state.update { it.copy(tryouts = it.tryouts + found) }
        }
    }
}
