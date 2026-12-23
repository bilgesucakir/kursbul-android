package com.kursbul.app.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Chat
import com.kursbul.core.chat.ChatLogic
import com.kursbul.core.model.ChatMessage
import com.kursbul.core.model.Conversation
import com.kursbul.core.model.LastEvent
import com.kursbul.core.model.LastMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ThreadStatus { LOADING, READY, ERROR, NOT_FOUND }

/** Why a message was not sent, in words the screen can show. */
sealed interface SendProblem {
    data object Empty : SendProblem
    data object TooLong : SendProblem
    data class Failed(val error: ErrorText) : SendProblem
}

data class ConversationUiState(
    val status: ThreadStatus = ThreadStatus.LOADING,
    val loadError: ErrorText? = null,
    val conversation: Conversation? = null,
    /** Oldest first. */
    val messages: List<ChatMessage> = emptyList(),
    val hasOlder: Boolean = false,
    val loadingOlder: Boolean = false,
    val draft: String = "",
    val sending: Boolean = false,
    /** Block or unblock is on its way. */
    val busy: Boolean = false,
    val problem: SendProblem? = null,
    /** A block, unblock or older-page failure. */
    val actionError: ErrorText? = null,
    /** The messages changed in a way that should scroll the thread down (the first load, our own send, a new message while at the bottom). */
    val scrollTick: Int = 0,
)

/**
 * One open conversation (web `useThread`): the conversation and its newest 30 messages, older pages, a poll for newer ones, sending, block and unblock.
 * The thread is marked read when it has unread messages and again when a poll brings messages of the kurum. Bodies are only held in memory.
 */
class ConversationViewModel(
    private val accountId: String,
    private val conversationId: String,
    private val chat: Chat,
    /** After a message went out: the app may ask for the notification permission now (the answer comes later). */
    private val onSent: () -> Unit = {},
) : ViewModel() {
    private val _state = MutableStateFlow(ConversationUiState())
    val state: StateFlow<ConversationUiState> = _state.asStateFlow()

    init {
        open()
    }

    fun open() {
        _state.value = ConversationUiState()
        viewModelScope.launch {
            try {
                val c = chat.get(accountId, conversationId)
                val page = chat.messages(accountId, conversationId)
                _state.update {
                    it.copy(status = ThreadStatus.READY, conversation = c, messages = page.items, hasOlder = page.hasMore, scrollTick = it.scrollTick + 1)
                }
                if (c.unreadCount > 0) markRead()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (e is ApiError && (e.status == 404 || e.code == "CONVERSATION_NOT_FOUND")) {
                    _state.update { it.copy(status = ThreadStatus.NOT_FOUND) }
                } else {
                    _state.update { it.copy(status = ThreadStatus.ERROR, loadError = e.toErrorText()) }
                }
            }
        }
    }

    fun onDraft(text: String) {
        _state.update { it.copy(draft = text, problem = null) }
    }

    private suspend fun markRead() {
        try {
            val c = chat.markRead(accountId, conversationId)
            _state.update { it.copy(conversation = c) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            // the number stays; the next open or poll tries again
        }
    }

    fun older() {
        val s = _state.value
        val before = ChatLogic.firstId(s.messages) ?: return
        if (s.loadingOlder) return
        _state.update { it.copy(loadingOlder = true, actionError = null) }
        viewModelScope.launch {
            try {
                val page = chat.messages(accountId, conversationId, before = before)
                _state.update { it.copy(messages = ChatLogic.mergeOlder(it.messages, page.items), hasOlder = page.hasMore, loadingOlder = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loadingOlder = false, actionError = e.toErrorText()) }
            }
        }
    }

    /**
     * The poll: messages newer than the last one we have, up to five pages. Messages of the kurum mark the thread read. A step line that comes in
     * as the newest item updates the conversation's last line. A failure is ignored.
     */
    suspend fun poll() {
        if (_state.value.status != ThreadStatus.READY) return
        var fromOther = false
        var newestStep: ChatMessage? = null
        var added = false
        try {
            for (i in 0 until MAX_POLL_PAGES) {
                val after = ChatLogic.lastId(_state.value.messages)
                val page = chat.messages(accountId, conversationId, after = after)
                if (page.items.isEmpty()) break
                val before = _state.value.messages.size
                _state.update { it.copy(messages = ChatLogic.mergeNewer(it.messages, page.items)) }
                if (_state.value.messages.size == before) break
                added = true
                if (page.items.any { m -> !m.own && !m.isStep }) fromOther = true
                val newest = page.items.last()
                newestStep = if (newest.isStep) newest else null
                if (!page.hasMore) break
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            return
        }
        val step = newestStep
        val event = step?.event
        if (event != null) {
            _state.update { s ->
                s.copy(conversation = s.conversation?.copy(lastMessageAt = step.createdAt, lastEvent = LastEvent(event.status, event.courseName)))
            }
        }
        if (added) _state.update { it.copy(scrollTick = it.scrollTick + 1) }
        if (fromOther) markRead()
    }

    /** Sends the draft (trimmed). The box is cleared only when the message went. */
    fun send() {
        val s = _state.value
        if (s.sending || s.conversation == null) return
        val body = when (val check = ChatLogic.checkBody(s.draft)) {
            is ChatLogic.BodyCheck.Ok -> check.body
            ChatLogic.BodyCheck.Empty -> return _state.update { it.copy(problem = SendProblem.Empty) }
            ChatLogic.BodyCheck.TooLong -> return _state.update { it.copy(problem = SendProblem.TooLong) }
        }
        _state.update { it.copy(sending = true, problem = null) }
        viewModelScope.launch {
            try {
                val m = chat.send(accountId, conversationId, body)
                onSent()
                _state.update {
                    it.copy(
                        messages = ChatLogic.mergeNewer(it.messages, listOf(m)),
                        draft = "",
                        sending = false,
                        scrollTick = it.scrollTick + 1,
                        conversation = it.conversation?.copy(
                            unreadCount = 0,
                            lastEvent = null,
                            lastMessageAt = m.createdAt,
                            lastMessage = LastMessage((m.body ?: "").take(PREVIEW), m.side, m.createdAt),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(sending = false, problem = SendProblem.Failed(e.toErrorText())) }
                // The state changed under us (blocked, kurum switched off): read the conversation again so the composer follows `canSend`
                if (e is ApiError && e.code in RELOAD_CODES) reload()
            }
        }
    }

    private suspend fun reload() {
        try {
            val c = chat.get(accountId, conversationId)
            _state.update { it.copy(conversation = c) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            // keep what is shown
        }
    }

    fun block() = setBlocked(true)

    fun unblock() = setBlocked(false)

    private fun setBlocked(block: Boolean) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, actionError = null) }
        viewModelScope.launch {
            try {
                val c = if (block) chat.block(accountId, conversationId) else chat.unblock(accountId, conversationId)
                _state.update { it.copy(conversation = c, busy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, actionError = e.toErrorText()) }
            }
        }
    }

    companion object {
        private const val MAX_POLL_PAGES = 5
        private const val PREVIEW = 100
        private val RELOAD_CODES = setOf("CONVERSATION_BLOCKED", "CONVERSATION_UNAVAILABLE")
    }
}
