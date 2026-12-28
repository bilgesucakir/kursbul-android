package com.kursbul.app.feature.mycourses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.MyCourses
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.MyCourse
import com.kursbul.core.model.MyCourseJoin
import com.kursbul.core.search.OwnChoices
import com.kursbul.core.search.OwnQuery
import com.kursbul.core.search.OwnRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MyCoursesUiState(
    /** Every course of the account; [courses] are the ones the tools let through. */
    val all: List<MyCourse> = emptyList(),
    val query: OwnQuery = OwnQuery(),
    val events: List<CourseEvent> = emptyList(),
    val pending: List<MyCourseJoin> = emptyList(),
    val loading: Boolean = true,
    /** A pull to refresh is on its way (the page stays on screen). */
    val refreshing: Boolean = false,
    val error: ErrorText? = null,
    /** The join the person is about to withdraw (the dialog is open). */
    val toWithdraw: MyCourseJoin? = null,
    val busy: Boolean = false,
    /** After withdrawing, or why it failed. */
    val withdrawn: Boolean = false,
    val withdrawError: ErrorText? = null,
) {
    val courses: List<MyCourse> = query.apply(all) { it.ownRow() }
    val choices: OwnChoices = OwnChoices.of(all.map { it.ownRow() })
    val isEmpty: Boolean get() = !loading && error == null && all.isEmpty() && pending.isEmpty()
}

private fun MyCourse.ownRow() = OwnRow(courseType, courseName, providerName, applicantName)

/**
 * Kurslarım (web MyCoursesView, API docs 20 and 21): the courses the account is accepted to, then the next events and the invite-code joins
 * still waiting. Every course is read at once: the search, the filters and Sırala work on the phone, as on iOS. The courses decide the page; the events and the joins are extras, and when they fail the courses still show.
 */
class MyCoursesViewModel(
    private val accountId: String,
    private val api: MyCourses,
    private val pageSize: Int = MyCourses.LIST_SIZE,
) : ViewModel() {
    private val _state = MutableStateFlow(MyCoursesUiState())
    val state: StateFlow<MyCoursesUiState> = _state.asStateFlow()
    private var job: Job? = null
    private var seenFirstResume = false

    init {
        load(pulled = false)
    }

    fun retry() = load(pulled = false)

    fun query(q: OwnQuery) = _state.update { it.copy(query = q) }

    /** Pull to refresh: asks again and keeps the page until the answer comes. */
    fun refresh() = load(pulled = true)

    /** Back to the front (for example after leaving a course in its space): asks again quietly. */
    fun onResumed() {
        if (!seenFirstResume) {
            seenFirstResume = true
            return
        }
        if (!_state.value.loading) load(pulled = true)
    }

    private fun load(pulled: Boolean) {
        job?.cancel()
        _state.update { if (pulled) it.copy(refreshing = true) else it.copy(loading = true, error = null) }
        job = viewModelScope.launch {
            try {
                val answer = readPages(Int.MAX_VALUE, { row -> row.key }) { n -> api.courses(accountId, n, pageSize) }
                val pending = extra { api.pendingJoins(accountId).items }
                val events = extra { api.upcomingEvents(accountId).items.take(MAX_EVENTS) }
                _state.update { 
                    it.copy(
                        all = answer.items,
                        pending = pending,
                        events = events,
                        loading = false,
                        refreshing = false,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loading = false, refreshing = false, error = if (it.loading || it.all.isEmpty()) e.toErrorText() else it.error) }
            }
        }
    }

    private suspend fun <T> extra(read: suspend () -> List<T>): List<T> = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        emptyList()
    }

    fun askWithdraw(join: MyCourseJoin) = _state.update { it.copy(toWithdraw = join, withdrawn = false, withdrawError = null) }

    fun dismiss() = _state.update { if (it.busy) it else it.copy(toWithdraw = null) }

    fun withdraw() {
        val join = _state.value.toWithdraw ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                api.withdrawJoin(accountId, join.id)
                _state.update { s -> s.copy(pending = s.pending.filter { it.id != join.id }, busy = false, toWithdraw = null, withdrawn = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, toWithdraw = null, withdrawError = e.toErrorText()) }
            }
        }
    }

    private companion object {
        const val MAX_EVENTS = 5
    }
}
