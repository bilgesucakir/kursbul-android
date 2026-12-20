package com.kursbul.app.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Chat
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.chat.ChatLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NewMessagePhase { LOADING, READY, UNAVAILABLE, ERROR }

data class NewMessageUiState(
    val phase: NewMessagePhase = NewMessagePhase.LOADING,
    val providerId: String = "",
    val providerName: String = "",
    val logoUrl: String? = null,
    val courseId: String? = null,
    val courseName: String? = null,
    val draft: String = "",
    val sending: Boolean = false,
    val problem: SendProblem? = null,
    val lookupError: ErrorText? = null,
    /** The conversation the first message opened (or reused): the screen goes there once. */
    val openedConversationId: String? = null,
)

/**
 * Yeni mesaj (web NewMessageView): "Mesaj gönder" on a course, kurum or application page. The kurum (and the course) are read from the public
 * pages (a course page gives only the course, so the kurum comes from it), the person writes the first message and `start` opens the thread or
 * reuses the one that exists. The text never goes into a route.
 */
class NewMessageViewModel(
    private val accountId: String,
    private val providerIdArg: String?,
    private val courseIdArg: String?,
    private val catalog: PublicCatalog,
    private val chat: Chat,
) : ViewModel() {
    private val _state = MutableStateFlow(NewMessageUiState())
    val state: StateFlow<NewMessageUiState> = _state.asStateFlow()

    init {
        lookup()
    }

    fun lookup() {
        _state.update { NewMessageUiState(draft = it.draft) }
        viewModelScope.launch {
            try {
                var providerId = providerIdArg.orEmpty()
                var courseId = courseIdArg
                var courseName: String? = null
                if (courseId != null) {
                    try {
                        val c = catalog.course(courseId)
                        if (providerId.isEmpty() || c.card.provider.id == providerId) {
                            providerId = c.card.provider.id
                            courseName = c.card.name
                        } else {
                            courseId = null
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ApiException) {
                        // With a kurum given the thread is about the kurum alone; without one there is nothing to write to
                        if (providerId.isEmpty()) throw e
                        courseId = null
                    }
                }
                if (providerId.isEmpty()) {
                    _state.update { it.copy(phase = NewMessagePhase.UNAVAILABLE) }
                    return@launch
                }
                val p = catalog.provider(providerId)
                _state.update {
                    it.copy(
                        phase = NewMessagePhase.READY,
                        providerId = providerId,
                        providerName = p.name,
                        logoUrl = p.logo?.urls?.small?.takeIf { u -> u.isNotBlank() },
                        courseId = courseId.takeIf { courseName != null },
                        courseName = courseName,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (e is ApiError && (e.status == 404 || e.code == "PROVIDER_NOT_FOUND" || e.code == "COURSE_NOT_FOUND")) {
                    _state.update { it.copy(phase = NewMessagePhase.UNAVAILABLE) }
                } else {
                    _state.update { it.copy(phase = NewMessagePhase.ERROR, lookupError = e.toErrorText()) }
                }
            }
        }
    }

    fun onDraft(text: String) {
        _state.update { it.copy(draft = text, problem = null) }
    }

    fun send() {
        val s = _state.value
        if (s.sending || s.phase != NewMessagePhase.READY) return
        val body = when (val check = ChatLogic.checkBody(s.draft)) {
            is ChatLogic.BodyCheck.Ok -> check.body
            ChatLogic.BodyCheck.Empty -> return _state.update { it.copy(problem = SendProblem.Empty) }
            ChatLogic.BodyCheck.TooLong -> return _state.update { it.copy(problem = SendProblem.TooLong) }
        }
        _state.update { it.copy(sending = true, problem = null) }
        viewModelScope.launch {
            try {
                val conversation = chat.start(accountId, s.providerId, s.courseId, body)
                _state.update { it.copy(sending = false, openedConversationId = conversation.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(sending = false, problem = SendProblem.Failed(e.toStartErrorText())) }
            }
        }
    }

    /** The screen went to the conversation: forget it, so coming back does not jump again. */
    fun opened() {
        _state.update { it.copy(openedConversationId = null) }
    }
}

/** The words for a refused first message: a missing kurum or course says its own sentence, the rest are the usual texts. */
private fun ApiException.toStartErrorText(): ErrorText = when ((this as? ApiError)?.code) {
    "PROVIDER_NOT_FOUND" -> ErrorText.Plain(com.kursbul.app.R.string.error_chat_provider_not_found)
    "COURSE_NOT_FOUND" -> ErrorText.Plain(com.kursbul.app.R.string.error_chat_course_not_found)
    else -> toErrorText()
}
