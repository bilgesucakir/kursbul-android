package com.kursbul.app.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.toErrorText
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Applications
import com.kursbul.core.api.Chat
import com.kursbul.core.api.MyCourses
import com.kursbul.core.api.Notifications
import com.kursbul.core.api.SearchApi
import com.kursbul.core.model.AppNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Course id -> name, and conversation id -> its course name. */
data class CourseNames(val courses: Map<String, String>, val conversations: Map<String, String>)

data class NotificationsUiState(
    val items: List<AppNotification> = emptyList(),
    /** How many pages are on screen. */
    val page: Int = 1,
    val totalPages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    /** Okunmamış: only the unread ones. */
    val onlyUnread: Boolean = false,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: ErrorText? = null,
    /** Tümünü okundu işaretle is on its way; its failure is shown above the list. */
    val busy: Boolean = false,
    val markAllError: ErrorText? = null,
    /** course id -> name, and conversation id -> its course name: the "Kurs: ..." line (best effort, left out when unknown). */
    val courseNames: Map<String, String> = emptyMap(),
    val conversationCourses: Map<String, String> = emptyMap(),
) {
    val hasUnread: Boolean get() = items.any { !it.read }

    /** The course line of a row: none for a dues reminder (its sentence names the course). */
    fun courseName(n: AppNotification): String? = when (n.type) {
        "DUES_REMINDER" -> null
        "NEW_MESSAGE" -> n.payload.conversationId?.let { conversationCourses[it] }
        else -> n.payload.courseId?.let { courseNames[it] }
    }
}

/**
 * Bildirimler (web NotificationsView, user side): growing as the person scrolls, Tümü or Okunmamış, newest first; opening a row marks it read and goes to
 * its page; "Tümünü okundu işaretle" while something is unread. Course names come from the account's courses, applications and conversations.
 */
class NotificationsViewModel(
    private val accountId: String,
    private val api: Notifications,
    private val myCourses: MyCourses,
    private val applications: Applications,
    private val chat: Chat,
    /** The bell's number: one less for a row read here, 0 after Tümünü okundu işaretle. */
    private val unread: UnreadNotifications,
    private val pageSize: Int = SearchApi.PAGE_SIZE,
    /** A kurum account has no lists of its own: its names come from the kurum's courses and conversations. Null on the user side. */
    private val kurumNames: (suspend () -> CourseNames)? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(NotificationsUiState())
    val state: StateFlow<NotificationsUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load(1)
        if (kurumNames == null) loadNames() else loadKurumNames(kurumNames)
    }

    fun showUnread(unread: Boolean) {
        if (_state.value.onlyUnread == unread) return
        _state.update { it.copy(onlyUnread = unread) }
        load(1)
    }

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.page >= s.totalPages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { api.list(accountId, _state.value.onlyUnread, s.page, pageSize) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(items = it.items.withMore(next.items) { row -> row.id }, page = s.page + 1, totalPages = next.totalPages.coerceAtLeast(1), more = MoreState.IDLE) }
        }
    }

    fun retry() = load(_state.value.page)

    fun refresh() = load(_state.value.page, pulled = true)

    /** Back on the page (after opening a row): the list is read again, keeping the rows meanwhile. */
    fun onResumed() {
        if (!_state.value.loading) load(_state.value.page, pulled = true, quiet = true)
    }

    private fun load(page: Int, pulled: Boolean = false, quiet: Boolean = false) {
        job?.cancel()
        _state.update { it.copy(page = page, loading = !pulled && !quiet, refreshing = pulled && !quiet, error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val answer = readPages(page, { row -> row.id }) { n -> api.list(accountId, _state.value.onlyUnread, n, pageSize) }
                _state.update { it.copy(items = answer.items, page = answer.page + 1, totalPages = answer.totalPages, loading = false, refreshing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loading = false, refreshing = false, error = if (quiet && it.items.isNotEmpty()) null else e.toErrorText()) }
            }
        }
    }

    private fun loadKurumNames(read: suspend () -> CourseNames) {
        viewModelScope.launch {
            val names = runCatching { read() }.getOrElse { rethrow(it); return@launch }
            _state.update { it.copy(courseNames = names.courses, conversationCourses = names.conversations) }
        }
    }

    private fun loadNames() {
        viewModelScope.launch {
            // each list is a bonus on its own: a failed one only leaves its lines out
            val courses = async { runCatching { myCourses.courses(accountId, 0, NAMES_SIZE).items }.getOrElse { rethrow(it); emptyList() } }
            val apps = async { runCatching { applications.list(accountId, null, 0, NAMES_SIZE).items }.getOrElse { rethrow(it); emptyList() } }
            val talks = async { runCatching { chat.list(accountId, 0, NAMES_SIZE).items }.getOrElse { rethrow(it); emptyList() } }
            val names = HashMap<String, String>()
            for (c in courses.await()) names[c.courseId] = c.courseName
            for (a in apps.await()) a.courseId?.let { id -> if (id !in names && a.courseName.isNotBlank()) names[id] = a.courseName }
            val conversations = talks.await().mapNotNull { c -> c.courseName?.takeIf { it.isNotBlank() }?.let { c.id to it } }.toMap()
            _state.update { it.copy(courseNames = names, conversationCourses = conversations) }
        }
    }

    private fun rethrow(t: Throwable) {
        if (t is CancellationException) throw t
    }

    /** Marks a row read (a failure is ignored: opening still works). */
    fun markRead(n: AppNotification) {
        if (n.read) return
        _state.update { s -> s.copy(items = s.items.map { if (it.id == n.id) it.copy(read = true) else it }) }
        unread.decrement()
        viewModelScope.launch {
            try {
                api.markRead(accountId, n.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { s -> s.copy(items = s.items.map { if (it.id == n.id) it.copy(read = false) else it }) }
                unread.refresh(accountId)
            }
        }
    }

    fun markAll() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, markAllError = null) }
        viewModelScope.launch {
            try {
                api.markAllRead(accountId)
                unread.set(0)
                _state.update { it.copy(busy = false) }
                load(1)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, markAllError = e.toErrorText()) }
            }
        }
    }

    private companion object {
        /** How many courses, applications and conversations are read for the names (web: 100 each). */
        const val NAMES_SIZE = 100
    }
}
