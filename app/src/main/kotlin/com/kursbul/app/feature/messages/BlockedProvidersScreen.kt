package com.kursbul.app.feature.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.profile.formatMoment
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.BlockedProvider

/**
 * Engellenen kurumlar (opened from Profil, web AccountBlockedView): the kurums this account blocked, each with the date and an icon-only
 * "Engeli kaldır" at the right of its row. Lifting a block asks first.
 */
@Composable
fun BlockedProvidersScreen(accountId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "blocked-$accountId") { c, _ -> BlockedProvidersViewModel(accountId, c.chat) }
    val state by vm.state.collectAsStateWithLifecycle()
    val locale = currentLocale()
    PageFrame(header = { BackTitleRow(stringResource(R.string.profile_row_blocked), onBack) }) {
        state.unblockedName?.let { MessageBox(MessageKind.SUCCESS, stringResource(R.string.blocked_unblocked, it)) }
        state.failed?.let { MessageBox(MessageKind.ERROR, it.text()) }
        // Coral bar (owner 2026-12-20): blocking is a warning, like Hesabı sil
        SectionCard(title = stringResource(R.string.profile_row_blocked), accent = KursbulTheme.colors.danger) {
            val list = state.items
            when {
                state.loadError != null -> ErrorState(
                    title = stringResource(R.string.blocked_load_error),
                    detail = state.loadError?.text().orEmpty(),
                    onRetry = vm::load,
                )
                list == null -> LoadingBlock()
                list.isEmpty() -> EmptyState(title = stringResource(R.string.blocked_empty), text = null)
                else -> Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
                    for (row in list) {
                        BlockedRow(row, since = formatMoment(row.blockedAt, locale), busy = state.busy, onUnblock = { vm.ask(row) })
                    }
                }
            }
        }
    }
    state.pending?.let { row ->
        val colors = KursbulTheme.colors
        AlertDialog(
            onDismissRequest = vm::cancel,
            containerColor = colors.surface,
            shape = KursbulShapes.card,
            title = {
                Text(text = stringResource(R.string.msg_unblock), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink)
            },
            text = { Text(text = stringResource(R.string.blocked_confirm_text, row.providerName), style = MaterialTheme.typography.bodyLarge, color = colors.ink) },
            confirmButton = {
                DialogButtons(stringResource(R.string.action_cancel), vm::cancel, cancelEnabled = !state.busy) {
                    PrimaryButton(text = stringResource(R.string.msg_unblock), onClick = vm::confirm, busy = state.busy, icon = R.drawable.ic_undo, modifier = it)
                }
            },
        )
    }
}

/** One row: the kurum's name and the date on the left, the icon-only unblock button on the right. */
@Composable
private fun BlockedRow(row: BlockedProvider, since: String?, busy: Boolean, onUnblock: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            Text(text = row.providerName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            since?.let { Text(text = stringResource(R.string.blocked_since, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
        }
        FilledIconButton(
            onClick = onUnblock,
            enabled = !busy,
            modifier = Modifier.size(KursbulSpacing.target),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = colors.primarySoft.compositeOver(colors.surface),
                contentColor = colors.primaryText,
            ),
        ) {
            Icon(painter = painterResource(R.drawable.ic_undo), contentDescription = stringResource(R.string.blocked_unblock_cd, row.providerName))
        }
    }
}

