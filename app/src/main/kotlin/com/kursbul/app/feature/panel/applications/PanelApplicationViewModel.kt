package com.kursbul.app.feature.panel.applications

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ProviderApplications
import com.kursbul.core.api.Providers
import com.kursbul.core.model.ApplicationDetail
import com.kursbul.core.model.RejectionReason
import com.kursbul.core.panel.PanelApplicationRules
import com.kursbul.core.panel.ProviderActions
import com.kursbul.core.panel.TryoutProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

enum class AppForm { TRYOUT, REJECT, REMOVE }

/** The three small forms; [problems] are the tryout's, [noteLong] the note's. */
data class AppForms(
    val open: AppForm? = null,
    val date: String = "",
    val time: String = "",
    val place: String = "",
    val notes: String = "",
    val reason: RejectionReason? = null,
    val note: String = "",
    val problems: Set<TryoutProblem> = emptySet(),
    val noteLong: Boolean = false,
    /** Kurstan çıkar asks once more before it ends the enrolment. */
    val confirmRemove: Boolean = false,
)

data class AppNotice(val success: Boolean, val text: ErrorText) {
    constructor(success: Boolean, @StringRes res: Int) : this(success, ErrorText.Plain(res))
}

sealed interface AppLoad {
    data object Loading : AppLoad
    data object NotFound : AppLoad
    data class Failed(val error: ErrorText) : AppLoad
    data class Ready(val app: ApplicationDetail, val tryoutRequired: Boolean) : AppLoad
}

data class PanelApplicationState(
    val load: AppLoad = AppLoad.Loading,
    val forms: AppForms = AppForms(),
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    val notice: AppNotice? = null,
) {
    val ready: AppLoad.Ready? get() = load as? AppLoad.Ready
    val actions: ProviderActions? get() = ready?.let { PanelApplicationRules.actions(it.app.status, it.tryoutRequired) }
}

/**
 * One application as the kurum sees it (web panel ApplicationView, doc 19). Opening it marks it seen for the whole kurum. Every action
 * sends the version read; when a colleague changed it first (409), the page shows the new state and says so. [starter]: Başlangıç has
 * no Öğrenciler or Üyeler, so the accept and remove texts leave them out.
 */
class PanelApplicationViewModel(
    private val providerId: String,
    private val applicationId: String,
    private val applications: ProviderApplications,
    private val providers: Providers,
    val starter: Boolean,
    private val now: () -> Instant = Instant::now,
) : ViewModel() {
    private val _state = MutableStateFlow(PanelApplicationState())
    val state: StateFlow<PanelApplicationState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    fun refresh() = load(pulled = true)

    private fun load(pulled: Boolean = false) {
        _state.update { it.copy(load = if (pulled) it.load else AppLoad.Loading, refreshing = pulled) }
        viewModelScope.launch {
            _state.update {
                try {
                    val app = applications.get(providerId, applicationId)
                    // whether the course has tryouts decides Seçmeye çağır or Kabul et; a course that is gone has none
                    val tryout = app.courseId?.let { id -> providers.course(providerId, id).tryoutRequired } ?: false
                    it.copy(load = AppLoad.Ready(app, tryout), refreshing = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    it.copy(load = if (e.status == 404) AppLoad.NotFound else AppLoad.Failed(e.toPanelErrorText()), refreshing = false)
                } catch (e: Exception) {
                    it.copy(load = AppLoad.Failed(e.toPanelErrorText()), refreshing = false)
                }
            }
        }
    }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    /** "Mesaj gönder" opened a conversation: the button now opens it. */
    fun messaged(conversationId: String) = _state.update { s -> s.copy(load = s.ready?.let { it.copy(app = it.app.copy(conversationId = conversationId)) } ?: s.load) }

    fun toggle(form: AppForm) = _state.update { it.copy(forms = if (it.forms.open == form) AppForms() else AppForms(open = form), notice = null) }

    fun closeForms() = _state.update { it.copy(forms = AppForms()) }

    fun edit(change: (AppForms) -> AppForms) = _state.update { it.copy(forms = change(it.forms)) }

    fun review() = act(R.string.pap_reviewed) { v -> applications.review(providerId, applicationId, v) }

    fun accept() = act(if (starter) R.string.pap_accepted_starter else R.string.pap_accepted) { v -> applications.accept(providerId, applicationId, v) }

    fun sendTryout() {
        val f = _state.value.forms
        val problems = PanelApplicationRules.validateTryout(f.date, f.time, f.place, f.notes, now())
        if (problems.isNotEmpty()) {
            _state.update { it.copy(forms = f.copy(problems = problems), notice = AppNotice(false, R.string.pap_fix_fields)) }
            return
        }
        act(R.string.pap_tryout_done) { v -> applications.tryout(providerId, applicationId, PanelApplicationRules.tryoutRequest(f.date, f.time, f.place, f.notes, v)) }
    }

    fun sendReject() {
        val f = _state.value.forms
        if (PanelApplicationRules.noteTooLong(f.note)) {
            _state.update { it.copy(forms = f.copy(noteLong = true)) }
            return
        }
        act(R.string.pap_rejected) { v -> applications.reject(providerId, applicationId, PanelApplicationRules.rejectRequest(f.reason, f.note, v)) }
    }

    fun askRemove() {
        val f = _state.value.forms
        _state.update { it.copy(forms = if (PanelApplicationRules.noteTooLong(f.note)) f.copy(noteLong = true) else f.copy(noteLong = false, confirmRemove = true)) }
    }

    fun cancelRemove() = _state.update { it.copy(forms = it.forms.copy(confirmRemove = false)) }

    fun sendRemove() {
        val f = _state.value.forms
        act(R.string.pap_removed) { v -> applications.remove(providerId, applicationId, PanelApplicationRules.removeRequest(f.note, v)) }
    }

    private fun act(@StringRes ok: Int, run: suspend (version: Int) -> ApplicationDetail) {
        val s = _state.value
        val ready = s.ready ?: return
        if (s.busy) return
        _state.update { it.copy(busy = true, notice = null, forms = it.forms.copy(confirmRemove = false)) }
        viewModelScope.launch {
            try {
                val next = run(ready.app.version)
                _state.update { it.copy(load = ready.copy(app = next), forms = AppForms(), busy = false, notice = AppNotice(true, ok)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                failed(e, ready)
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, notice = AppNotice(false, e.toPanelErrorText())) }
            }
        }
    }

    /** A colleague changed it first, or the status moved: show the real state and say so. */
    private suspend fun failed(e: ApiError, ready: AppLoad.Ready) {
        when (e.code) {
            "STALE_VERSION", "INVALID_STATUS_TRANSITION" -> {
                val fresh = try {
                    applications.get(providerId, applicationId)
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                    null
                }
                val text = if (e.code == "STALE_VERSION") R.string.pap_stale else R.string.pap_not_allowed
                _state.update { it.copy(load = fresh?.let { a -> ready.copy(app = a) } ?: it.load, forms = AppForms(), busy = false, notice = AppNotice(false, text)) }
            }
            "TRYOUT_DATE_IN_PAST" -> _state.update {
                it.copy(forms = it.forms.copy(problems = setOf(TryoutProblem.PAST)), busy = false, notice = AppNotice(false, R.string.pap_fix_fields))
            }
            else -> _state.update { it.copy(busy = false, notice = AppNotice(false, e.toPanelErrorText())) }
        }
    }
}
