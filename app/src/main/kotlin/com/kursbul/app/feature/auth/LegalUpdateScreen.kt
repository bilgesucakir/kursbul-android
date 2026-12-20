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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.ui.components.AuthFrame
import com.kursbul.app.ui.components.ConsentRow
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** Yasal metinler güncellendi: the accept screen that comes first when `legalUpdateRequired` is true (API doc 26). */
@Composable
fun LegalUpdateScreen(accountId: String) {
    val vm = appViewModel<LegalUpdateViewModel>(key = "legal-$accountId") { c, _ ->
        LegalUpdateViewModel(c.backend, c.sessionManager, accountId)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val versions = (s.legal as? LegalLoad.Ready)?.versions
    BackHandler(enabled = true) {}
    DisposableEffect(Unit) { onDispose { vm.reset() } }

    AuthFrame(title = stringResource(R.string.legal_update_title)) {
        Text(text = stringResource(R.string.legal_update_intro), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
        s.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
        (s.legal as? LegalLoad.Failed)?.let { failed ->
            MessageBox(MessageKind.ERROR, failed.error.text())
            QuietButton(text = stringResource(R.string.action_retry), onClick = vm::load)
        }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4), modifier = Modifier.fillMaxWidth()) {
            ConsentRow(
                checked = s.terms,
                onCheckedChange = vm::onTerms,
                text = stringResource(R.string.register_accept_terms),
                linkText = stringResource(R.string.register_read_terms).takeIf { versions != null },
                onLinkClick = { versions?.let { v -> legalUrl(v.terms, locale)?.let { openInBrowser(context, it) } } },
            )
            ConsentRow(
                checked = s.privacy,
                onCheckedChange = vm::onPrivacy,
                text = stringResource(R.string.register_accept_privacy),
                linkText = stringResource(R.string.register_read_privacy).takeIf { versions != null },
                onLinkClick = { versions?.let { v -> legalUrl(v.privacy, locale)?.let { openInBrowser(context, it) } } },
            )
            PrimaryButton(
                text = stringResource(R.string.legal_update_submit),
                onClick = vm::submit,
                enabled = s.terms && s.privacy && versions != null,
                busy = s.busy,
            )
            QuietButton(text = stringResource(R.string.action_sign_out), onClick = vm::signOut, icon = R.drawable.ic_leave)
        }
    }
}
