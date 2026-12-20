package com.kursbul.app.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.session.SessionManager
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.components.AuthFrame
import com.kursbul.app.ui.components.KursbulWordmark
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType
import kotlinx.coroutines.launch

/** The quiet start state: the wordmark only, no spinner (it would flicker on a fast start). */
@Composable
fun SplashScreen() {
    BackHandler(enabled = true) {}
    Box(
        modifier = Modifier.fillMaxSize().background(KursbulTheme.colors.bg),
        contentAlignment = Alignment.Center,
    ) {
        KursbulWordmark(size = KursbulType.display)
    }
}

/** Admin accounts use the website: a short message and a sign-out button. */
@Composable
fun AdminAccountScreen(session: SessionManager) {
    val scope = rememberCoroutineScope()
    BackHandler(enabled = true) {}
    AuthFrame(title = stringResource(R.string.admin_title)) {
        Text(text = stringResource(R.string.admin_text), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
        PrimaryButton(text = stringResource(R.string.action_sign_out), onClick = { scope.launch { session.signOut() } }, icon = R.drawable.ic_leave)
    }
}

/** The start could not reach the server (the stored sign-in is kept): try again, or sign out. */
@Composable
fun StartFailedScreen(error: ErrorText, onRetry: () -> Unit, session: SessionManager) {
    val scope = rememberCoroutineScope()
    BackHandler(enabled = true) {}
    AuthFrame(title = stringResource(R.string.start_failed_title)) {
        MessageBox(MessageKind.ERROR, error.text())
        PrimaryButton(text = stringResource(R.string.action_retry), onClick = onRetry)
        QuietButton(text = stringResource(R.string.action_sign_out), onClick = { scope.launch { session.signOut() } }, icon = R.drawable.ic_leave)
    }
}
