package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.SessionInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionsState(
    /** Null while the first read is on its way. */
    val sessions: List<SessionInfo>? = null,
    val loadError: ErrorText? = null,
    val busy: Boolean = false,
    /** A pulled reload is running (the list stays). */
    val refreshing: Boolean = false,
    /** One session was ended (its words say the device can still work for a few minutes). */
    val ended: Boolean = false,
    val failed: ErrorText? = null,
)

/**
 * Oturumlar (the web SessionList): the devices that are signed in; the API says which one is this phone. Ending one needs no question;
 * "Tüm cihazlardan çık" ends all, this one too, so the app signs out ([onSignedOutEverywhere]).
 */
class SessionsViewModel(
    private val accountId: String,
    private val backend: ProfileBackend,
    private val onSignedOutEverywhere: suspend () -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(SessionsState())
    val state: StateFlow<SessionsState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() = load(pulled = false)

    /** Pull to refresh: reads the devices again while the list stays. */
    fun refresh() {
        if (!_state.value.busy && !_state.value.refreshing) load(pulled = true)
    }

    private fun load(pulled: Boolean) {
        _state.update { it.copy(loadError = null, refreshing = pulled, sessions = if (it.loadError != null) null else it.sessions) }
        viewModelScope.launch {
            try {
                val list = backend.sessions(accountId)
                _state.update { it.copy(sessions = list) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loadError = e.toErrorText()) }
            } finally {
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    fun end(sessionId: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, ended = false, failed = null) }
        viewModelScope.launch {
            try {
                backend.endSession(accountId, sessionId)
                _state.update { it.copy(busy = false, ended = true) }
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, failed = e.toErrorText()) }
            }
        }
    }

    fun endAll() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, ended = false, failed = null) }
        viewModelScope.launch {
            try {
                backend.revokeAllSessions(accountId)
                onSignedOutEverywhere()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, failed = e.toErrorText()) }
            }
        }
    }
}
