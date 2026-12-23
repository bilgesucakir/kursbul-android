package com.kursbul.app.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Chat
import com.kursbul.core.model.BlockedProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BlockedUiState(
    /** Null while the list is being read. */
    val items: List<BlockedProvider>? = null,
    val loadError: ErrorText? = null,
    /** The row the person asked to unblock, waiting for the confirmation. */
    val pending: BlockedProvider? = null,
    val busy: Boolean = false,
    /** The name of the kurum whose block was just lifted. */
    val unblockedName: String? = null,
    val failed: ErrorText? = null,
    /** A pulled reload is running (the list stays). */
    val refreshing: Boolean = false,
)

/** Engellenen kurumlar (web AccountBlockedView): the kurums this account blocked, each with "Engeli kaldır" (asks first; it is the thread's unblock). */
class BlockedProvidersViewModel(private val accountId: String, private val chat: Chat) : ViewModel() {
    private val _state = MutableStateFlow(BlockedUiState())
    val state: StateFlow<BlockedUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() = load(pulled = false)

    /** Pull to refresh: reads the list again while it stays on screen. */
    fun refresh() {
        if (!_state.value.busy && !_state.value.refreshing) load(pulled = true)
    }

    private fun load(pulled: Boolean) {
        _state.update { if (pulled) it.copy(refreshing = true, loadError = null) else BlockedUiState() }
        viewModelScope.launch {
            try {
                val list = chat.blocks(accountId)
                _state.update { it.copy(items = list) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loadError = e.toErrorText()) }
            } finally {
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    fun ask(row: BlockedProvider) {
        _state.update { it.copy(pending = row, failed = null, unblockedName = null) }
    }

    fun cancel() {
        if (!_state.value.busy) _state.update { it.copy(pending = null) }
    }

    fun confirm() {
        val row = _state.value.pending ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, failed = null) }
        viewModelScope.launch {
            try {
                chat.unblock(accountId, row.conversationId)
                _state.update {
                    it.copy(
                        items = it.items?.filter { x -> x.conversationId != row.conversationId },
                        pending = null,
                        busy = false,
                        unblockedName = row.providerName,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(pending = null, busy = false, failed = e.toErrorText()) }
            }
        }
    }
}
