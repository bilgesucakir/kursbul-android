package com.kursbul.app.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Chat
import com.kursbul.core.model.Conversation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationsUiState(
    val items: List<Conversation> = emptyList(),
    val loading: Boolean = true,
    /** A pull to refresh is on its way (the list stays on screen). */
    val refreshing: Boolean = false,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val hasMore: Boolean = false,
    val error: ErrorText? = null,
) {
    val isEmpty: Boolean get() = !loading && error == null && items.isEmpty()
    val unread: Int get() = items.sumOf { it.unreadCount }
}

/**
 * Mesajlar, the list (web `useConversationList`): the first page, the next ones while scrolling, a quiet refresh for the poll (the first page put in
 * front of what is loaded, failures ignored) and a pull to refresh. Answers of an older request are dropped.
 */
class ConversationsViewModel(private val accountId: String, private val chat: Chat) : ViewModel() {
    /** Kurum › Mesajlar only (the user side has no sort): NEWEST, OLDEST, NAME_ASC or NAME_DESC. */
    var sort: String? = null
        private set

    fun sortBy(s: String) {
        if (s == sort) return
        sort = s
        load()
    }

    private val _state = MutableStateFlow(ConversationsUiState())
    val state: StateFlow<ConversationsUiState> = _state.asStateFlow()

    private var page = 0
    private var token = 0
    private var job: Job? = null

    init {
        load()
    }

    fun load() {
        val mine = ++token
        job?.cancel()
        _state.update { it.copy(loading = true, refreshing = false, error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val answer = chat.list(accountId, 0, sort = sort)
                if (mine != token) return@launch
                page = 0
                _state.update { it.copy(items = answer.items, hasMore = answer.hasMore, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (mine == token) _state.update { it.copy(items = emptyList(), loading = false, error = e.toErrorText()) }
            }
        }
    }

    /** Pull to refresh: the first page again, the rows stay until the answer comes. */
    fun pull() {
        val mine = ++token
        job?.cancel()
        _state.update { it.copy(refreshing = true, error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val answer = chat.list(accountId, 0, sort = sort)
                if (mine != token) return@launch
                page = 0
                _state.update { it.copy(items = answer.items, hasMore = answer.hasMore, loading = false, refreshing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (mine == token) _state.update { it.copy(refreshing = false, error = if (it.items.isEmpty()) e.toErrorText() else null) }
            }
        }
    }

    fun more() {
        val s = _state.value
        if (s.more == MoreState.LOADING || !s.hasMore || s.loading) return
        val mine = token
        _state.update { it.copy(more = MoreState.LOADING) }
        viewModelScope.launch {
            try {
                val answer = chat.list(accountId, page + 1, sort = sort)
                if (mine != token) return@launch
                page += 1
                _state.update {
                    val have = it.items.mapTo(HashSet()) { c -> c.id }
                    it.copy(items = it.items + answer.items.filter { c -> c.id !in have }, hasMore = answer.hasMore, more = MoreState.IDLE)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (mine == token) _state.update { it.copy(more = MoreState.FAILED) }
            }
        }
    }

    /** The poll (and the return to this screen): the first page again, put in front of what was loaded. A failure is ignored; the next poll tries again. */
    suspend fun refreshQuietly() {
        val s = _state.value
        if (s.loading || s.refreshing || s.error != null) return
        val mine = token
        try {
            val answer = chat.list(accountId, 0, sort = sort)
            if (mine != token) return
            _state.update {
                val fresh = answer.items.mapTo(HashSet()) { c -> c.id }
                it.copy(items = answer.items + it.items.filter { c -> c.id !in fresh }, hasMore = it.hasMore || answer.hasMore)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            // keep what is shown
        }
    }
}
