package com.kursbul.app.feature.panel

import androidx.annotation.StringRes
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.Providers
import com.kursbul.core.model.Membership
import com.kursbul.core.model.ProviderSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The kurum the panel works on and its plan (web `currentProvider` + `planAccess`). */
sealed interface PanelState {
    data object Idle : PanelState
    data object Loading : PanelState

    /** The account manages no kurum (404 NO_PROVIDER). */
    data object NoProvider : PanelState
    data class Failed(val error: Throwable) : PanelState

    /** [membership] null while unknown (not loaded or failed): then nothing is hidden, as on the web. */
    data class Ready(val provider: ProviderSummary, val membership: Membership?) : PanelState
}

/** Read once per kurum sign-in (and on pull to refresh); cleared at sign-out, so another account never sees this kurum. */
class PanelStore(private val providers: Providers, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<PanelState>(PanelState.Idle)
    val state: StateFlow<PanelState> = _state.asStateFlow()
    private var job: Job? = null
    private var refreshJob: Job? = null
    private var accountId: String? = null

    /** Set after creating or joining a kurum: the panel opens Bilgiler once, which shows this line. */
    var pendingWelcome: Int? = null
        private set

    fun load(accountId: String) {
        this.accountId = accountId
        job?.cancel()
        if (_state.value !is PanelState.Ready) _state.value = PanelState.Loading
        job = scope.launch {
            val provider = try {
                providers.forAccount(accountId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.value = if (e.status == 404 && e.code == "NO_PROVIDER") PanelState.NoProvider else PanelState.Failed(e)
                return@launch
            } catch (e: Exception) {
                _state.value = PanelState.Failed(e)
                return@launch
            }
            val membership = try {
                providers.membership(provider.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            _state.value = PanelState.Ready(provider, membership)
        }
    }

    /** The account has a kurum now (created or joined): read it, then greet with [text] on Bilgiler. */
    fun welcome(@StringRes text: Int) {
        pendingWelcome = text
        reload()
    }

    fun takeWelcome(): Int? = pendingWelcome.also { pendingWelcome = null }

    fun reload() {
        accountId?.let { load(it) }
    }

    /** The Üyelik page loaded the plan fresh: the menu follows a plan bought or changed elsewhere (web `planAccess.sync`). */
    fun syncMembership(providerId: String, membership: com.kursbul.core.model.Membership) {
        refreshJob?.cancel() // an older answer on its way never replaces this one
        show(providerId, membership)
    }

    /** The app came to the front again: the plan may have been bought, changed or ended on another device or in another store. */
    fun refreshMembership() {
        val id = (_state.value as? PanelState.Ready)?.provider?.id ?: return
        refreshJob?.cancel()
        refreshJob = scope.launch {
            try {
                show(id, providers.membership(id))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // What was known stays; the next return asks again.
            }
        }
    }

    private fun show(providerId: String, membership: com.kursbul.core.model.Membership) {
        val s = _state.value as? PanelState.Ready ?: return
        if (s.provider.id == providerId && s.membership != membership) _state.value = s.copy(membership = membership)
    }

    fun reset() {
        job?.cancel()
        refreshJob?.cancel()
        accountId = null
        pendingWelcome = null
        _state.value = PanelState.Idle
    }
}
