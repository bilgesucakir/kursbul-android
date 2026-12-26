package com.kursbul.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.session.SignOutNotice
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Account

/**
 * Şifre ve e-posta (opened from Profil; the web Güvenlik page without the sessions, which have their own Oturumlar page here).
 * Two cards: Şifre and "E-posta adresini değiştir". See [SecurityViewModel] for the steps.
 */
@Composable
fun SecurityScreen(account: Account, onBack: () -> Unit) {
    val vm = appViewModel(key = "security-${account.id}") { c, _ ->
        SecurityViewModel(
            accountId = account.id,
            hasPassword = account.hasPassword,
            backend = c.profileBackend,
            onPasswordChanged = { c.sessionManager.signOut(SignOutNotice.PASSWORD_CHANGED) },
            onEmailChanged = { c.sessionManager.refreshAccount() },
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    PageFrame(header = { BackTitleRow(stringResource(R.string.profile_row_security), onBack) }) {
        when (val n = state.notice) {
            is SecurityNotice.Info -> MessageBox(MessageKind.INFO, stringResource(n.res))
            is SecurityNotice.Success -> MessageBox(MessageKind.SUCCESS, stringResource(n.res))
            is SecurityNotice.Failed -> MessageBox(MessageKind.ERROR, n.error.text())
            null -> Unit
        }

        SectionCard(title = stringResource(R.string.security_password_title)) {
            if (!vm.hasPassword) {
                Text(text = stringResource(R.string.security_password_none), style = MaterialTheme.typography.bodyLarge, color = colors.muted)
            } else {
                KursbulTextField(
                    label = stringResource(R.string.security_current_password),
                    value = state.currentPassword,
                    onValueChange = vm::onCurrentPassword,
                    error = state.currentPasswordError?.let { stringResource(it) },
                    secret = true,
                    keyboardType = KeyboardType.Password,
                    enabled = !state.passwordBusy,
                )
                KursbulTextField(
                    label = stringResource(R.string.security_new_password),
                    value = state.newPassword,
                    onValueChange = vm::onNewPassword,
                    error = state.newPasswordError?.let { stringResource(it) },
                    hint = stringResource(R.string.security_password_rule),
                    secret = true,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    onImeAction = vm::changePassword,
                    enabled = !state.passwordBusy,
                )
                Text(text = stringResource(R.string.security_sessions_note), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                PrimaryButton(
                    text = stringResource(R.string.security_password_submit),
                    onClick = vm::changePassword,
                    busy = state.passwordBusy,
                    icon = R.drawable.ic_check,
                )
            }
        }

        SectionCard(title = stringResource(R.string.security_email_title), accent = colors.typeSports) {
            Text(text = stringResource(R.string.security_email_current, account.email), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
            when (state.stage) {
                EmailStage.REQUEST -> {
                    // Never prefilled, no autofill: a field of its own for the NEW address only
                    KursbulTextField(
                        label = stringResource(R.string.security_new_email),
                        value = state.newEmail,
                        onValueChange = vm::onNewEmail,
                        error = state.newEmailError?.let { stringResource(it) },
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Send,
                        onImeAction = vm::startEmailChange,
                        enabled = !state.emailBusy,
                    )
                    PrimaryButton(
                        text = stringResource(R.string.security_send_code),
                        onClick = vm::startEmailChange,
                        busy = state.emailBusy && !state.dialogOpen,
                        icon = R.drawable.ic_send,
                    )
                }
                EmailStage.CONFIRM -> {
                    Text(
                        text = stringResource(R.string.security_confirm_intro, state.newEmail.trim()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.muted,
                    )
                    KursbulTextField(
                        label = stringResource(R.string.security_new_code),
                        value = state.newCode,
                        onValueChange = vm::onNewCode,
                        error = state.newCodeError?.let { stringResource(it) },
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                        onImeAction = vm::confirmChange,
                        enabled = !state.emailBusy,
                    )
                    PrimaryButton(
                        text = stringResource(R.string.security_confirm_email),
                        onClick = vm::confirmChange,
                        busy = state.emailBusy && !state.dialogOpen,
                        icon = R.drawable.ic_check,
                    )
                    SecondaryButton(
                        text = resendLabel(state.cooldown),
                        onClick = vm::resendNewCode,
                        enabled = !state.emailBusy && state.cooldown == 0,
                    )
                    QuietButton(text = stringResource(R.string.security_restart), onClick = vm::restart, enabled = !state.emailBusy)
                }
            }
        }
    }
    if (state.dialogOpen) ReauthDialog(vm, state)
}

@Composable
private fun resendLabel(cooldown: Int): String =
    if (cooldown > 0) pluralStringResource(R.plurals.security_resend_in, cooldown, cooldown) else stringResource(R.string.security_resend)

/**
 * The question after "Kod gönder" (the web ReauthDialog): the current password, or the 6-digit code mailed to the current address. The field
 * starts empty every time and nothing typed is kept after the dialog closes.
 */
@Composable
private fun ReauthDialog(vm: SecurityViewModel, state: SecurityState) {
    val colors = KursbulTheme.colors
    var proof by remember { mutableStateOf("") }
    val password = vm.hasPassword
    AlertDialog(
        onDismissRequest = vm::dismissDialog,
        containerColor = colors.raised,
        titleContentColor = colors.ink,
        textContentColor = colors.muted,
        shape = KursbulShapes.card,
        title = {
            Text(
                text = stringResource(if (password) R.string.security_password_dialog_title else R.string.security_code_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                Text(
                    text = stringResource(if (password) R.string.security_password_dialog_text else R.string.security_code_dialog_text),
                    style = MaterialTheme.typography.bodyLarge,
                )
                state.dialogError?.let { MessageBox(MessageKind.ERROR, it.text()) }
                KursbulTextField(
                    label = stringResource(if (password) R.string.field_password else R.string.field_code),
                    value = proof,
                    onValueChange = { proof = if (password) it.take(128) else it.filter(Char::isDigit).take(6) },
                    secret = password,
                    keyboardType = if (password) KeyboardType.Password else KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                    onImeAction = { vm.requestChange(proof) },
                    enabled = !state.emailBusy,
                )
                if (!password) {
                    QuietButton(text = resendLabel(state.cooldown), onClick = vm::resendOldCode, enabled = !state.emailBusy && state.cooldown == 0)
                }
            }
        },
        confirmButton = {
            DialogButtons(stringResource(R.string.action_cancel), vm::dismissDialog, cancelEnabled = !state.emailBusy) {
                PrimaryButton(
                    text = stringResource(R.string.security_send_code),
                    onClick = { vm.requestChange(proof) },
                    busy = state.emailBusy,
                    enabled = proof.isNotBlank(),
                    icon = R.drawable.ic_send,
                    modifier = it,
                )
            }
        },
    )
}
