package com.kursbul.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.data.AuthBackend
import com.kursbul.app.session.SessionManager
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LegalUpdateUiState(
    val legal: LegalLoad = LegalLoad.Loading,
    val terms: Boolean = false,
    val privacy: Boolean = false,
    val busy: Boolean = false,
    val error: ErrorText? = null,
)

/**
 * `legalUpdateRequired` (API doc 26): the person reads the current terms and privacy notice (the web pages), ticks both
 * and the app sends `POST /accounts/{accountId}/consents` with the current versions from `GET /legal/versions`.
 */
class LegalUpdateViewModel(
    private val backend: AuthBackend,
    private val session: SessionManager,
    private val accountId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(LegalUpdateUiState())
    val state: StateFlow<LegalUpdateUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(legal = LegalLoad.Loading) }
        viewModelScope.launch {
            val result = loadLegal(backend)
            _state.update { it.copy(legal = result) }
        }
    }

    fun onTerms(v: Boolean) = _state.update { it.copy(terms = v) }

    fun onPrivacy(v: Boolean) = _state.update { it.copy(privacy = v) }

    fun submit() {
        val s = _state.value
        val versions = (s.legal as? LegalLoad.Ready)?.versions
        if (s.busy || versions == null) return
        if (!s.terms || !s.privacy) {
            _state.update { it.copy(error = ErrorText.Plain(R.string.validation_consent_required)) }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                backend.acceptLegal(accountId, versions.terms.version, versions.privacy.version)
                session.refreshAccount()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val outdated = e is ApiError && e.code == "LEGAL_VERSION_OUTDATED"
                _state.update { it.copy(error = e.toErrorText(), terms = it.terms && !outdated, privacy = it.privacy && !outdated) }
                if (outdated) load()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }

    fun reset() {
        _state.value = LegalUpdateUiState()
        load()
    }
}
