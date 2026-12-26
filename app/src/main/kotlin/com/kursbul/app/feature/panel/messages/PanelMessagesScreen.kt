package com.kursbul.app.feature.panel.messages

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.messages.ConversationRow
import com.kursbul.app.feature.messages.ConversationsViewModel
import com.kursbul.app.feature.messages.LocalKurumSide
import com.kursbul.app.feature.messages.PollWhileResumed
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

private const val LIST_POLL_MS = 30_000L

/**
 * Kurum › Mesajlar (web MessagesView, kurum side): the kurum's threads with the account holder's name, the course, the last line and the
 * unread count, a sort, "Daha fazla göster", read again every 30 s while in front. The kurum starts a thread only from an application.
 */
@Composable
fun PanelMessagesScreen(providerId: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val vm = appViewModel(key = "pconversations-$providerId") { c, _ -> ConversationsViewModel(providerId, c.providerChat) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    var sort by rememberSaveable { mutableStateOf(vm.sort ?: "NEWEST") }
    PollWhileResumed(LIST_POLL_MS) { vm.refreshQuietly() }
    CompositionLocalProvider(LocalKurumSide provides true) {
        PageFrame(header = { BackTitleRow(stringResource(R.string.panel_messages), onBack) }, quiet = true) {
            // One small chip would sit on the band's stripe
            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.size(KursbulSpacing.s5))
            PillDropdown(
                options = listOf(
                    "NEWEST" to stringResource(R.string.pmsg_sort_newest),
                    "OLDEST" to stringResource(R.string.pmsg_sort_oldest),
                    "NAME_ASC" to stringResource(R.string.pmsg_sort_name_asc),
                    "NAME_DESC" to stringResource(R.string.pmsg_sort_name_desc),
                ),
                selected = sort,
                onSelect = { sort = it; vm.sortBy(it) },
            )
            if (state.unread > 0) Text(pluralStringResource(R.plurals.msg_unread_lead, state.unread, state.unread), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            when {
                state.loading -> LoadingBlock()
                state.error != null -> ErrorState(title = stringResource(R.string.pmsg_load_error), detail = state.error?.text().orEmpty(), onRetry = vm::load)
                state.isEmpty -> EmptyState(title = stringResource(R.string.pmsg_empty_title), text = stringResource(R.string.pmsg_empty_text))
                else -> Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), modifier = Modifier.fillMaxWidth()) {
                    for (row in state.items) ConversationRow(row = row, onOpen = { onOpen(row.id) })
                    if (state.hasMore) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            QuietButton(
                                text = stringResource(if (state.loadingMore) R.string.msg_loading else R.string.msg_more),
                                onClick = vm::more,
                                enabled = !state.loadingMore,
                                icon = R.drawable.ic_chevron_down,
                            )
                        }
                    }
                }
            }
        }
    }
}
