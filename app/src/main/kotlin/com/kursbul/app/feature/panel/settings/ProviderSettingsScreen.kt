package com.kursbul.app.feature.panel.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.DeleteProviderRequest
import com.kursbul.core.api.LocationAdmin
import com.kursbul.core.api.TeamAdmin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsState(
    val locations: Int? = null,
    val invitations: Int? = null,
    val members: Int? = null,
    val dialogOpen: Boolean = false,
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
    @StringRes val info: Int? = null,
    val cooldown: Int = 0,
    val deleted: Boolean = false,
)

/**
 * Kurum › Ayarlar (web SettingsView): deleting the kurum. Owner only. The account's password confirms it, or for an account without one the
 * 6-digit code the API mails. What goes with the kurum is listed with counts where the API can tell.
 */
class ProviderSettingsViewModel(
    private val providerId: String,
    val hasPassword: Boolean,
    private val team: TeamAdmin,
    private val locations: LocationAdmin,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val l = async { runCatching { locations.list(providerId).size }.getOrNull() }
            val i = async { runCatching { team.invitations(providerId).size }.getOrNull() }
            val m = async { runCatching { team.members(providerId).size }.getOrNull() }
            _state.update { it.copy(locations = l.await(), invitations = i.await(), members = m.await()) }
        }
    }

    fun open() {
        _state.update { it.copy(error = null, info = null) }
        if (hasPassword) _state.update { it.copy(dialogOpen = true) } else sendCode(openAfter = true)
    }

    fun dismiss() = _state.update { if (it.busy) it else it.copy(dialogOpen = false) }

    fun sendCode(openAfter: Boolean = false) {
        if (_state.value.busy || _state.value.cooldown > 0) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                team.sendDeletionCode(providerId)
                _state.update { it.copy(busy = false, info = R.string.pset_code_sent, dialogOpen = it.dialogOpen || openAfter) }
                startCooldown(COOLDOWN)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val wait = (e as? ApiError)?.takeIf { it.code == "CODE_COOLDOWN" }?.retryAfterSeconds?.toInt()
                _state.update { it.copy(busy = false, error = if (wait != null) R.string.error_code_cooldown else R.string.pset_error) }
                if (wait != null) startCooldown(wait)
            }
        }
    }

    private fun startCooldown(seconds: Int) {
        viewModelScope.launch {
            for (s in seconds downTo 1) {
                _state.update { it.copy(cooldown = s) }
                delay(1000)
            }
            _state.update { it.copy(cooldown = 0) }
        }
    }

    fun confirm(proof: String) {
        if (_state.value.busy || proof.isBlank()) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                team.deleteProvider(providerId, if (hasPassword) DeleteProviderRequest(password = proof) else DeleteProviderRequest(code = proof))
                _state.update { it.copy(busy = false, dialogOpen = false, deleted = true) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val msg = when ((e as? ApiError)?.code) {
                    "REAUTHENTICATION_FAILED", "INVALID_CREDENTIALS" -> R.string.error_reauthentication_failed
                    "INVALID_OR_EXPIRED_CODE" -> R.string.error_invalid_or_expired_code
                    "OWNER_ONLY" -> R.string.pteam_err_owner_only
                    else -> R.string.pset_error
                }
                _state.update { it.copy(busy = false, dialogOpen = false, error = msg) }
            }
        }
    }

    private companion object {
        const val COOLDOWN = 60
    }
}

@Composable
fun ProviderSettingsScreen(providerId: String, providerName: String, owner: Boolean, hasPassword: Boolean, onBack: () -> Unit, onDeleted: () -> Unit) {
    val colors = KursbulTheme.colors
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_settings), onBack) }, quiet = true) {
        if (!owner) {
            EmptyState(title = stringResource(R.string.pset_owner_only), text = "")
            return@PageFrame
        }
        val vm = appViewModel(key = "provider-settings-$providerId") { c, _ -> ProviderSettingsViewModel(providerId, hasPassword, c.teamAdmin, c.locationAdmin) }
        val state by vm.state.collectAsStateWithLifecycle()
        LaunchedEffect(state.deleted) { if (state.deleted) onDeleted() }
        state.error?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
        state.info?.let { if (!state.dialogOpen) MessageBox(kind = MessageKind.INFO, text = stringResource(it)) }
        PanelGroupCard(title = stringResource(R.string.pset_title), tone = PanelTone.ART) {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                Text(stringResource(R.string.pset_text), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                Text(stringResource(R.string.pset_goes), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                for (g in goes(state)) Text("– $g", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                DangerButton(text = stringResource(R.string.pset_open), onClick = vm::open, enabled = !state.busy, icon = R.drawable.ic_x_circle, soft = true)
            }
        }
        if (state.dialogOpen) ConfirmDialog(vm, state, providerName)
    }
}

@Composable
private fun goes(s: SettingsState): List<String> = buildList {
    add(s.locations?.let { pluralStringResource(R.plurals.pset_goes_locations, it, it) } ?: stringResource(R.string.pset_goes_locations_unknown))
    add(stringResource(R.string.pset_goes_courses))
    add(stringResource(R.string.pset_goes_images))
    add(s.invitations?.let { pluralStringResource(R.plurals.pset_goes_invitations, it, it) } ?: stringResource(R.string.pset_goes_invitations_unknown))
    s.members?.let { add(pluralStringResource(R.plurals.pset_goes_members, it, it)) }
    add(stringResource(R.string.pset_goes_conversations))
}

@Composable
private fun ConfirmDialog(vm: ProviderSettingsViewModel, state: SettingsState, name: String) {
    val colors = KursbulTheme.colors
    var proof by remember { mutableStateOf("") }
    val password = vm.hasPassword
    AlertDialog(
        onDismissRequest = vm::dismiss,
        containerColor = colors.raised,
        title = { Text(stringResource(R.string.pset_dialog_title, name), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                // What goes with the kurum is said once more, right before it goes (web `dialogText`)
                Text(stringResource(R.string.pset_goes) + " " + goes(state).joinToString("; ") + ".", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                Text(
                    stringResource(if (password) R.string.pset_dialog_password else R.string.pset_dialog_code),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.ink,
                )
                state.info?.let { MessageBox(kind = MessageKind.INFO, text = stringResource(it)) }
                KursbulTextField(
                    label = stringResource(if (password) R.string.field_password else R.string.field_code),
                    value = proof,
                    onValueChange = { proof = if (password) it.take(128) else it.filter(Char::isDigit).take(6) },
                    secret = password,
                    keyboardType = if (password) KeyboardType.Password else KeyboardType.NumberPassword,
                    enabled = !state.busy,
                )
                if (!password) {
                    QuietButton(
                        text = if (state.cooldown > 0) pluralStringResource(R.plurals.security_resend_in, state.cooldown, state.cooldown) else stringResource(R.string.security_resend),
                        onClick = { vm.sendCode() },
                        enabled = !state.busy && state.cooldown == 0,
                    )
                }
            }
        },
        confirmButton = {
            DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = vm::dismiss, cancelEnabled = !state.busy) { m ->
                DangerButton(text = stringResource(R.string.pset_confirm), onClick = { vm.confirm(proof) }, modifier = m, enabled = !state.busy && proof.isNotBlank(), icon = R.drawable.ic_x_circle)
            }
        },
    )
}
