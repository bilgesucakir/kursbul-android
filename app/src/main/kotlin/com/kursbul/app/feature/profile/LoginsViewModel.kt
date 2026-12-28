package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.platform.GoogleResult
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.Identity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginsState(
    /** Null until the first read. */
    val identities: List<Identity>? = null,
    val loadError: ErrorText? = null,
    val busy: Boolean = false,
    /** What just worked (a string of ours). */
    val done: Int? = null,
    val failed: ErrorText? = null,
    /** The one the "kaldırılsın mı?" question is about. */
    val unlinking: Identity? = null,
) {
    fun has(method: String): Boolean = identities.orEmpty().any { it.method == method }
}

/**
 * Giriş yöntemleri (web AccountLoginsView, API doc 17): the ways this account signs in. Google can be linked here; Apple only on the website or
 * an iPhone, because the API links it with tokens that the Android sign-in never gives the app. The password cannot be removed.
 */
class LoginsViewModel(private val accountId: String, private val backend: ProfileBackend) : ViewModel() {
    private val _state = MutableStateFlow(LoginsState())
    val state: StateFlow<LoginsState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loadError = null) }
        viewModelScope.launch {
            try {
                val list = backend.identities(accountId)
                _state.update { it.copy(identities = list) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loadError = e.toErrorText()) }
            }
        }
    }

    fun onGoogle(result: GoogleResult) {
        when (result) {
            is GoogleResult.Token -> change(R.string.logins_linked) { backend.linkGoogle(accountId, result.idToken) }
            GoogleResult.Cancelled -> Unit
            GoogleResult.NoCredential -> _state.update { it.copy(done = null, failed = ErrorText.Plain(R.string.logins_no_google)) }
            GoogleResult.Failed -> _state.update { it.copy(done = null, failed = ErrorText.Plain(R.string.error_generic)) }
        }
    }

    fun askUnlink(identity: Identity) = _state.update { it.copy(unlinking = identity) }

    fun cancelUnlink() = _state.update { if (it.busy) it else it.copy(unlinking = null) }

    fun unlink() {
        val target = _state.value.unlinking ?: return
        change(R.string.logins_unlinked) { backend.unlinkIdentity(accountId, target.id) }
    }

    private fun change(done: Int, work: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, done = null, failed = null) }
        viewModelScope.launch {
            try {
                work()
                _state.update { it.copy(busy = false, done = done, unlinking = null) }
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, failed = e.toErrorText(), unlinking = null) }
            }
        }
    }
}
