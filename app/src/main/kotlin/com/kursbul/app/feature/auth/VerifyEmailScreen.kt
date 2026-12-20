package com.kursbul.app.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** E-postanızı doğrulayın: shown over everything while the account's email is not verified. */
@Composable
fun VerifyEmailScreen(accountId: String) {
    val vm = appViewModel<VerifyEmailViewModel>(key = "verify-$accountId") { c, _ ->
        VerifyEmailViewModel(c.backend, c.sessionManager, accountId)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    // There is nothing behind this screen to go back to; the way out is "Çıkış yap".
    BackHandler(enabled = true) {}
    DisposableEffect(Unit) { onDispose { vm.reset() } }

    AuthFrame(title = stringResource(R.string.verify_title)) {
        Text(text = stringResource(R.string.verify_intro), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
        s.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
        s.info?.let { MessageBox(MessageKind.SUCCESS, it.text()) }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4), modifier = Modifier.fillMaxWidth()) {
            KursbulTextField(
                label = stringResource(R.string.field_code),
                value = s.code,
                onValueChange = vm::onCode,
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done,
                onImeAction = vm::confirm,
                enabled = !s.busy,
            )
            PrimaryButton(
                text = stringResource(R.string.verify_submit),
                onClick = vm::confirm,
                enabled = s.code.length == 6,
                busy = s.busy,
            )
            SecondaryButton(
                text = if (s.countdown > 0) stringResource(R.string.verify_resend_in, s.countdown) else stringResource(R.string.verify_resend),
                onClick = vm::resend,
                enabled = s.countdown == 0 && !s.busy,
            )
            QuietButton(text = stringResource(R.string.action_sign_out), onClick = vm::signOut, icon = R.drawable.ic_leave)
        }
    }
}
