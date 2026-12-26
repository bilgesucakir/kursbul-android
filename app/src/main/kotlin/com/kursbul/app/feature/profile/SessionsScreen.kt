package com.kursbul.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.FieldBlock
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.SessionInfo

/**
 * Oturumlar (opened from Profil): the devices that are signed in, this phone marked "Bu cihaz". "Oturumu kapat" ends another device at once
 * (no question: only deleting asks); "Tüm cihazlardan çıkış yap" ends all and signs this phone out too.
 */
@Composable
fun SessionsScreen(accountId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "sessions-$accountId") { c, _ ->
        SessionsViewModel(accountId, c.profileBackend) { c.sessionManager.signOut() }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val locale = currentLocale()
    PageFrame(header = { BackTitleRow(stringResource(R.string.sessions_title), onBack) }, refreshing = state.refreshing, onRefresh = vm::refresh) {
        if (state.ended) MessageBox(MessageKind.SUCCESS, stringResource(R.string.sessions_ended))
        state.failed?.let { MessageBox(MessageKind.ERROR, it.text()) }
        SectionCard(title = stringResource(R.string.sessions_title), accent = KursbulTheme.colors.typeArt) {
            val list = state.sessions
            when {
                state.loadError != null -> ErrorState(
                    title = stringResource(R.string.sessions_load_error),
                    detail = state.loadError?.text().orEmpty(),
                    onRetry = vm::load,
                )
                list == null -> LoadingBlock()
                list.isEmpty() -> Text(stringResource(R.string.sessions_empty), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
                else -> Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    for (s in list) {
                        SessionRow(s, locale, busy = state.busy, onEnd = { vm.end(s.id) })
                    }
                }
            }
            DangerButton(text = stringResource(R.string.sessions_end_all), onClick = vm::endAll, enabled = !state.busy, icon = R.drawable.ic_leave, soft = true)
        }
    }
}

@Composable
private fun SessionRow(session: SessionInfo, locale: java.util.Locale, busy: Boolean, onEnd: () -> Unit) {
    val colors = KursbulTheme.colors
    // One row per session (owner 2026-12-20): the text on the left, a red icon-only "Oturumu kapat" on the right
    FieldBlock {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            Text(
                text = session.deviceLabel ?: stringResource(R.string.sessions_unknown_device),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (session.current) StatusPill(text = stringResource(R.string.sessions_current), kind = PillKind.SUCCESS)
        }
        formatMoment(session.createdAt, locale)?.let {
            Text(text = stringResource(R.string.sessions_started, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        formatMoment(session.lastUsedAt, locale)?.let {
            Text(text = stringResource(R.string.sessions_last_used, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
    }
    if (!session.current) {
        FilledIconButton(
            onClick = onEnd,
            enabled = !busy,
            modifier = Modifier.size(KursbulSpacing.target),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = colors.errorSoft,
                contentColor = colors.error,
                disabledContainerColor = colors.errorSoft.copy(alpha = 0.05f),
                disabledContentColor = colors.error.copy(alpha = 0.5f),
            ),
        ) {
            Icon(painter = painterResource(R.drawable.ic_leave), contentDescription = stringResource(R.string.sessions_end))
        }
    }
    }
    }
}
