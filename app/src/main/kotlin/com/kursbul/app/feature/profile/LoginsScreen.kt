package com.kursbul.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.BuildConfig
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.platform.requestGoogleIdToken
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.FieldBlock
import com.kursbul.app.ui.components.GoogleButton
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Identity
import kotlinx.coroutines.launch

/** Giriş yöntemleri (opened from Profil, web AccountLoginsView): the ways to sign in, each with its address and last use, then "Giriş yöntemi ekle". */
@Composable
fun LoginsScreen(accountId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "logins-$accountId") { c, _ -> LoginsViewModel(accountId, c.profileBackend) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = KursbulTheme.colors
    PageFrame(header = { BackTitleRow(stringResource(R.string.logins_title), onBack) }) {
        state.done?.let { MessageBox(MessageKind.SUCCESS, stringResource(it)) }
        state.failed?.let { MessageBox(MessageKind.ERROR, it.text()) }
        val list = state.identities
        SectionCard(title = stringResource(R.string.logins_title)) {
            when {
                state.loadError != null && list == null -> ErrorState(title = stringResource(R.string.logins_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::load)
                list == null -> LoadingBlock()
                else -> Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    for (i in list) IdentityRow(i, busy = state.busy, onUnlink = { vm.askUnlink(i) })
                }
            }
        }
        if (list != null) {
            SectionCard(title = stringResource(R.string.logins_add_title)) {
                val google = state.has(Identity.GOOGLE)
                val apple = state.has(Identity.APPLE)
                if (!google) {
                    GoogleButton(
                        text = stringResource(R.string.logins_link_google),
                        onClick = { scope.launch { vm.onGoogle(requestGoogleIdToken(context, BuildConfig.GOOGLE_WEB_CLIENT_ID)) } },
                        enabled = !state.busy,
                    )
                }
                val note = if (google && apple) R.string.logins_all_linked else if (!apple) R.string.logins_apple_elsewhere else null
                note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
            }
        }
    }
    state.unlinking?.let { target ->
        AlertDialog(
            onDismissRequest = vm::cancelUnlink,
            containerColor = colors.raised,
            titleContentColor = colors.ink,
            textContentColor = colors.muted,
            shape = KursbulShapes.card,
            title = { Text(stringResource(R.string.logins_unlink_title, methodName(target.method)), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.logins_unlink_text), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                DialogButtons(stringResource(R.string.action_cancel), vm::cancelUnlink, cancelEnabled = !state.busy) {
                    DangerButton(text = stringResource(R.string.logins_unlink), onClick = vm::unlink, enabled = !state.busy, modifier = it)
                }
            },
        )
    }
}

@Composable
private fun methodName(method: String): String = when (method) {
    Identity.GOOGLE -> "Google"
    Identity.APPLE -> "Apple"
    else -> stringResource(R.string.logins_password)
}

@Composable
private fun IdentityRow(identity: Identity, busy: Boolean, onUnlink: () -> Unit) {
    val colors = KursbulTheme.colors
    val locale = currentLocale()
    FieldBlock {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                Text(methodName(identity.method), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                identity.providerEmail?.let { Text(stringResource(R.string.logins_account, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
                formatMoment(identity.lastUsedAt, locale)?.let { Text(stringResource(R.string.sessions_last_used, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
            }
            if (identity.method != Identity.PASSWORD) QuietButton(text = stringResource(R.string.logins_unlink), onClick = onUnlink, enabled = !busy, danger = true)
        }
    }
}
