package com.kursbul.app.feature.applications

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.search.LoadState
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Applications
import com.kursbul.core.model.ApplicationDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the person asked to do and has to confirm first ("emin misiniz"). */
enum class PendingAction { WITHDRAW, LEAVE, WITHDRAW_HEALTH }

/** The line under the band after an action: it worked, or the words of what went wrong. */
sealed interface ApplicationNotice {
    data class Done(@StringRes val text: Int) : ApplicationNotice

    data class Failed(val error: ErrorText) : ApplicationNotice
}

data class ApplicationDetailUiState(
    val application: LoadState<ApplicationDetail> = LoadState.Loading,
    /** A pulled reload is running (the page stays). */
    val refreshing: Boolean = false,
    val pending: PendingAction? = null,
    val busy: Boolean = false,
    val notice: ApplicationNotice? = null,
)

/**
 * One application of the signed-in USER (web MyApplicationView, API doc 19): every answer as sent, the dates, the tryout while it waits,
 * the kurum's reason and note, and the actions that fit the status: withdraw, leave, withdraw the health consent (the health answers are
 * deleted, the application stays). Each one asks to be confirmed. When the status moved meanwhile (the kurum answered), the real state is read again.
 */
class ApplicationDetailViewModel(
    private val accountId: String,
    private val applicationId: String,
    private val applications: Applications,
) : ViewModel() {
    private val _state = MutableStateFlow(ApplicationDetailUiState())
    val state: StateFlow<ApplicationDetailUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    /** Pull to refresh: loads again while the page stays (a status the kurum changed meanwhile shows up). */
    fun refresh() {
        if (_state.value.busy) return
        load(pulled = true)
    }

    private fun load(pulled: Boolean = false) {
        _state.update { if (pulled) it.copy(refreshing = true, notice = null) else it.copy(application = LoadState.Loading, notice = null) }
        viewModelScope.launch {
            try {
                val a = applications.get(accountId, applicationId)
                _state.update { it.copy(application = LoadState.Ready(a)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.update { it.copy(application = if (e.status == 404) LoadState.NotFound else LoadState.Failed(e.toErrorText())) }
            } catch (e: ApiException) {
                _state.update { it.copy(application = LoadState.Failed(e.toErrorText())) }
            } finally {
                _state.update { it.copy(refreshing = false) }
            }
        }
    }

    fun ask(action: PendingAction) = _state.update { it.copy(pending = action, notice = null) }

    fun cancel() = _state.update { it.copy(pending = null) }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    /** The person said yes in the dialog. */
    fun confirm() {
        val s = _state.value
        val action = s.pending ?: return
        if (s.busy) return
        _state.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                val done = when (action) {
                    PendingAction.WITHDRAW -> {
                        val a = applications.withdraw(accountId, applicationId)
                        _state.update { it.copy(application = LoadState.Ready(a)) }
                        R.string.appdetail_withdrawn
                    }
                    PendingAction.LEAVE -> {
                        val a = applications.leave(accountId, applicationId)
                        _state.update { it.copy(application = LoadState.Ready(a)) }
                        R.string.appdetail_left
                    }
                    PendingAction.WITHDRAW_HEALTH -> {
                        applications.withdrawHealthConsent(accountId, applicationId)
                        // The API deletes the health answers and keeps the application: read it again so the block is gone
                        val a = applications.get(accountId, applicationId)
                        _state.update { it.copy(application = LoadState.Ready(a)) }
                        R.string.appdetail_health_withdrawn
                    }
                }
                _state.update { it.copy(busy = false, pending = null, notice = ApplicationNotice.Done(done)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, pending = null, notice = ApplicationNotice.Failed(e.toErrorText())) }
                // The status may have moved (the kurum answered meanwhile): show the real state
                val code = (e as? ApiError)?.code
                if (code == "INVALID_STATUS_TRANSITION" || code == "HEALTH_CONSENT_NOT_FOUND") refreshQuietly()
            }
        }
    }

    private suspend fun refreshQuietly() {
        try {
            val a = applications.get(accountId, applicationId)
            _state.update { it.copy(application = LoadState.Ready(a)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            // The error above stays
        }
    }
}
