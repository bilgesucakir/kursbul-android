package com.kursbul.app.feature.panel.create

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ProviderAdmin
import com.kursbul.core.panel.FormProblem
import com.kursbul.core.panel.ProviderForms
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class CreateProviderState(
    /** False: the new kurum form; true: the invitation code form. */
    val joining: Boolean = false,
    val form: ProviderForms.Form = ProviderForms.Form(),
    val errors: Map<String, FormProblem> = emptyMap(),
    /** The API's refusal of the phone, next to that field. */
    @StringRes val phoneError: Int? = null,
    val code: String = "",
    @StringRes val codeError: Int? = null,
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
)

/** The text for a refused create or invitation. */
@StringRes
internal fun createProviderErrorRes(e: Throwable): Int = when {
    e is ApiError -> when (e.code) {
        "ALREADY_PROVIDER_MEMBER" -> R.string.pnew_err_member
        "INVALID_INVITATION" -> R.string.pnew_err_invitation
        "INVITATION_EMAIL_MISMATCH" -> R.string.pnew_err_email_mismatch
        "INVALID_PHONE" -> R.string.pstu_err_phone
        "CONTACT_REQUIRED" -> R.string.pinfo_v_contact
        else -> if (e.isRateLimited) R.string.error_rate_limit else R.string.error_generic
    }
    e is IOException -> R.string.error_network
    else -> R.string.error_generic
}

/** Create the kurum, or join one with an invitation code (web ProviderNewView). [onDone] gets the line to show on Bilgiler.
 * [onAlreadyMember]: the account has a kurum after all (made on the web, or an earlier answer got lost), so the panel is read again instead of
 * leaving the person on this form.
 */
class CreateProviderViewModel(
    private val api: ProviderAdmin,
    private val onAlreadyMember: () -> Unit,
    private val onDone: (Int) -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(CreateProviderState())
    val state: StateFlow<CreateProviderState> = _state.asStateFlow()

    fun edit(change: (ProviderForms.Form) -> ProviderForms.Form) = _state.update {
        val next = change(it.form)
        it.copy(form = next, errors = if (it.errors.isEmpty()) it.errors else ProviderForms.validateNew(next), phoneError = null, error = null)
    }

    fun code(v: String) = _state.update { it.copy(code = v.take(CODE_MAX), codeError = null) }

    fun switchTo(joining: Boolean) = _state.update {
        if (it.busy) it else it.copy(joining = joining, errors = emptyMap(), phoneError = null, codeError = null, error = null)
    }

    fun create() {
        val s = _state.value
        if (s.busy) return
        val errors = ProviderForms.validateNew(s.form)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, error = R.string.validation_fix_fields) }
            return
        }
        send(R.string.pnew_done, { api.create(ProviderForms.createRequest(s.form)) }) { e ->
            val text = createProviderErrorRes(e)
            if (ProviderForms.fieldForCode((e as? ApiError)?.code) == "phone") copy(phoneError = text, error = R.string.validation_fix_fields) else copy(error = text)
        }
    }

    fun join() {
        val s = _state.value
        if (s.busy) return
        val code = s.code.trim()
        if (code.isEmpty()) {
            _state.update { it.copy(codeError = R.string.pnew_code_required) }
            return
        }
        send(R.string.pnew_joined, { api.acceptInvitation(code) }) { e -> copy(codeError = createProviderErrorRes(e)) }
    }

    private fun send(@StringRes done: Int, call: suspend () -> Unit, failed: CreateProviderState.(Exception) -> CreateProviderState) {
        _state.update { it.copy(busy = true, errors = emptyMap(), phoneError = null, codeError = null, error = null) }
        viewModelScope.launch {
            try {
                call()
                _state.value = CreateProviderState()
                onDone(done)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.failed(e).copy(busy = false) }
                if ((e as? ApiError)?.code == "ALREADY_PROVIDER_MEMBER") onAlreadyMember()
            }
        }
    }

    private companion object {
        const val CODE_MAX = 200
    }
}
