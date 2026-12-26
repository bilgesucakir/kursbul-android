package com.kursbul.app.feature.panel.applications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ProviderApplications
import com.kursbul.core.panel.PanelApplicationRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MessageApplicantState(val body: String = "", val busy: Boolean = false, val error: ErrorText? = null) {
    val left: Int get() = PanelApplicationRules.MESSAGE_MAX - body.trim().length
}

/** The text is kept nowhere but here, and goes when the window closes. */
class MessageApplicantViewModel(private val providerId: String, private val applicationId: String, private val applications: ProviderApplications) : ViewModel() {
    private val _state = MutableStateFlow(MessageApplicantState())
    val state: StateFlow<MessageApplicantState> = _state.asStateFlow()

    fun edit(v: String) = _state.update { it.copy(body = v.take(PanelApplicationRules.MESSAGE_MAX), error = null) }
    fun clear() = _state.update { MessageApplicantState() }

    fun send(onSent: (conversationId: String) -> Unit) {
        val text = _state.value.body.trim()
        if (_state.value.busy) return
        if (text.isEmpty()) {
            _state.update { it.copy(error = ErrorText.Plain(R.string.pmsg_required)) }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val conversation = applications.message(providerId, applicationId, text)
                clear()
                onSent(conversation.id)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val own = if ((e as? ApiError)?.code == "APPLICATION_NOT_ACTIVE") ErrorText.Plain(R.string.pmsg_not_active) else e.toPanelErrorText()
                _state.update { it.copy(busy = false, error = own) }
            }
        }
    }
}

/** "Mesaj gönder" from an application (web ProviderMessageDialog, API doc 21): writes to the account that applied, then opens the conversation. */
@Composable
fun MessageApplicantDialog(providerId: String, applicationId: String, onClose: () -> Unit, onSent: (conversationId: String) -> Unit) {
    val vm = appViewModel(key = "message-applicant-$applicationId") { c, _ -> MessageApplicantViewModel(providerId, applicationId, c.providerApplications) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val close = { if (!state.busy) { vm.clear(); onClose() } }
    AlertDialog(
        onDismissRequest = close,
        containerColor = colors.raised,
        title = { Text(stringResource(R.string.pmsg_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                Text(stringResource(R.string.pmsg_intro))
                KursbulTextField(label = stringResource(R.string.pmsg_body), value = state.body, onValueChange = vm::edit, error = state.error?.text(), singleLine = false)
                if (state.left < 100) Text(stringResource(R.string.pmsg_left, state.left), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        },
        confirmButton = {
            DialogButtons(
                cancelText = stringResource(R.string.pap_cancel),
                onCancel = close,
                cancelEnabled = !state.busy,
                confirm = { m -> PrimaryButton(text = stringResource(R.string.pmsg_send), onClick = { vm.send(onSent) }, enabled = !state.busy, busy = state.busy, modifier = m) },
            )
        },
    )
}
