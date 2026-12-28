package com.kursbul.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.ui.components.AuthFrame
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.textRes
import com.kursbul.app.ui.theme.KursbulSpacing

/** Şifremi unuttum: ask for a code, then set a new password with it (the web flow, API doc 13). */
@Composable
fun ForgotPasswordScreen(onBack: () -> Unit) {
    val vm = appViewModel { c, _ -> ForgotPasswordViewModel(c.backend) }
    val s by vm.state.collectAsStateWithLifecycle()

    AuthFrame(title = stringResource(if (s.step == ForgotStep.REQUEST) R.string.forgot_title else R.string.forgot_confirm_title)) {
        s.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
        s.info?.let { MessageBox(MessageKind.SUCCESS, it.text()) }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4), modifier = Modifier.fillMaxWidth()) {
            when (s.step) {
                ForgotStep.REQUEST -> {
                    KursbulTextField(
                        label = stringResource(R.string.field_email),
                        value = s.email,
                        onValueChange = vm::onEmail,
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                        onImeAction = vm::request,
                        error = s.emailError?.let { stringResource(it.textRes()) },
                        enabled = !s.busy,
                    )
                    PrimaryButton(text = stringResource(R.string.forgot_request_submit), onClick = vm::request, busy = s.busy)
                    QuietButton(text = stringResource(R.string.forgot_confirm_title), onClick = vm::haveCode)
                }
                ForgotStep.CONFIRM -> {
                    KursbulTextField(
                        label = stringResource(R.string.field_email),
                        value = s.email,
                        onValueChange = vm::onEmail,
                        keyboardType = KeyboardType.Email,
                        error = s.emailError?.let { stringResource(it.textRes()) },
                        enabled = !s.busy,
                    )
                    KursbulTextField(
                        label = stringResource(R.string.field_code),
                        value = s.code,
                        onValueChange = vm::onCode,
                        keyboardType = KeyboardType.NumberPassword,
                        error = s.codeError?.text(),
                        enabled = !s.busy,
                    )
                    KursbulTextField(
                        label = stringResource(R.string.field_new_password),
                        value = s.newPassword,
                        onValueChange = vm::onNewPassword,
                        secret = true,
                        imeAction = ImeAction.Done,
                        onImeAction = vm::confirm,
                        error = s.passwordError?.let { stringResource(it.textRes()) },
                        hint = stringResource(R.string.register_password_rule),
                        enabled = !s.busy,
                    )
                    PrimaryButton(text = stringResource(R.string.forgot_confirm_submit), onClick = vm::confirm, busy = s.busy)
                    QuietButton(
                        text = if (s.countdown > 0) stringResource(R.string.verify_resend_in, s.countdown) else stringResource(R.string.verify_resend),
                        onClick = vm::request,
                        enabled = s.countdown == 0 && !s.busy,
                    )
                }
                ForgotStep.DONE -> {
                    MessageBox(MessageKind.SUCCESS, stringResource(R.string.forgot_done))
                    PrimaryButton(text = stringResource(R.string.action_sign_in), onClick = onBack)
                }
            }
        }
        if (s.step != ForgotStep.DONE) {
            QuietButton(text = stringResource(R.string.action_back_to_sign_in), onClick = onBack)
        }
    }
}
