package com.kursbul.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.BuildConfig
import com.kursbul.app.R
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.platform.requestGoogleIdToken
import com.kursbul.app.ui.components.AuthFrame
import com.kursbul.app.ui.components.BrowseLink
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LinkLine
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SocialButtons
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import kotlinx.coroutines.launch

/** Giriş yap: email + password, Google, Apple. Full screen; "Kurslara göz at" opens the guest search over it. */
@Composable
fun SignInScreen(onForgot: () -> Unit, onSignUp: () -> Unit, onSocialSignup: () -> Unit, onBrowse: () -> Unit) {
    val vm = appViewModel { c, saved ->
        SignInViewModel(c.backend, c.sessionManager, c.pendingSignup, c.appleReturns, saved)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.goToSocialSignup) {
        if (state.goToSocialSignup) {
            vm.onSocialSignupOpened()
            onSocialSignup()
        }
    }

    // "Şifreniz değiştirildi…" after a password change; said once, forgotten when this screen closes
    val sessions = com.kursbul.app.feature.auth.LocalAppContainer.current.sessionManager
    val notice by sessions.notice.collectAsStateWithLifecycle()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { sessions.clearNotice() } }

    AuthFrame(title = stringResource(R.string.action_sign_in)) {
        if (notice == com.kursbul.app.session.SignOutNotice.PASSWORD_CHANGED) {
            MessageBox(MessageKind.SUCCESS, stringResource(R.string.password_changed))
        }
        state.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4), modifier = Modifier.fillMaxWidth()) {
            KursbulTextField(
                label = stringResource(R.string.field_email),
                value = state.email,
                onValueChange = vm::onEmail,
                keyboardType = KeyboardType.Email,
                enabled = !state.busy,
            )
            KursbulTextField(
                label = stringResource(R.string.field_password),
                value = state.password,
                onValueChange = vm::onPassword,
                secret = true,
                imeAction = ImeAction.Done,
                onImeAction = vm::submit,
                enabled = !state.busy,
            )
            PrimaryButton(
                text = stringResource(R.string.action_sign_in),
                onClick = vm::submit,
                enabled = state.email.isNotBlank() && state.password.isNotEmpty(),
                busy = state.busy,
            )
        }
        Text(
            text = stringResource(R.string.common_or),
            style = MaterialTheme.typography.bodyLarge,
            color = KursbulTheme.colors.muted,
            textAlign = TextAlign.Center,
        )
        SocialButtons(
            enabled = !state.busy,
            onGoogle = {
                scope.launch { vm.onGoogleResult(requestGoogleIdToken(context, BuildConfig.GOOGLE_WEB_CLIENT_ID)) }
            },
            onApple = {
                if (!openInBrowser(context, vm.beginApple())) vm.appleOpenFailed()
            },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            QuietButton(text = stringResource(R.string.login_forgot), onClick = onForgot)
            LinkLine(
                text = stringResource(R.string.login_no_account),
                linkText = stringResource(R.string.action_sign_up),
                onClick = onSignUp,
            )
            BrowseLink(text = stringResource(R.string.login_browse), onClick = onBrowse)
        }
    }
}
