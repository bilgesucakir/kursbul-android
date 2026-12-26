package com.kursbul.app.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandLead
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SoftPill
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Conversation

/**
 * Mesajlar (web MessagesView, user side): the navy band with the title, one card per conversation (the kurum's logo, name, course, the last line,
 * the short time and the unread count), "Daha fazla göster", pull to refresh, and an empty state with "Kurs ara". The list is read again every 30 s
 * while the screen is in front and when it comes back from a conversation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(accountId: String, onOpen: (String) -> Unit, onFindCourses: () -> Unit, onOpenNotifications: () -> Unit) {
    val vm = appViewModel(key = "conversations-$accountId") { c, _ -> ConversationsViewModel(accountId, c.chat) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    PollWhileResumed(LIST_POLL_MS) { vm.refreshQuietly() }

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::pull, modifier = Modifier.fillMaxSize().background(colors.bg)) {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            item(key = "band") {
                Band {
                    com.kursbul.app.ui.components.BandTitleWithBell(stringResource(R.string.tab_messages), onOpenNotifications)
                    if (state.unread > 0) BandLead(pluralStringResource(R.plurals.msg_unread_lead, state.unread, state.unread))
                }
            }
            when {
                state.loading -> item(key = "loading") { StateCard { LoadingBlock() } }
                state.error != null -> item(key = "error") {
                    StateCard { ErrorState(title = stringResource(R.string.msg_load_error), detail = state.error?.text().orEmpty(), onRetry = vm::load) }
                }
                state.isEmpty -> item(key = "empty") {
                    StateCard {
                        EmptyState(
                            title = stringResource(R.string.msg_empty_title),
                            text = stringResource(R.string.msg_empty_text),
                            actionText = stringResource(R.string.msg_empty_action),
                            onAction = onFindCourses,
                            actionIcon = R.drawable.ic_search,
                            primary = true,
                        )
                    }
                }
                else -> {
                    itemsIndexed(state.items, key = { _, c -> c.id }) { index, row ->
                        ConversationRow(
                            row = row,
                            onOpen = { onOpen(row.id) },
                            modifier = Modifier.then(if (index == 0) Modifier.pullUp(KursbulSpacing.overlap) else Modifier).padding(horizontal = KursbulSpacing.s4),
                        )
                    }
                    if (state.hasMore) {
                        item(key = "more") {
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
}

@Composable
internal fun ConversationRow(row: Conversation, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val kurum = LocalKurumSide.current
    val name = if (kurum) row.userName else row.providerName
    val unread = row.unreadCount > 0
    val preview = previewLine(row)
    val time = shortTime(row.lastMessageAt)
    val spoken = listOfNotNull(
        name,
        row.courseName,
        preview.takeIf { it.isNotBlank() },
        time.takeIf { it.isNotBlank() },
        if (unread) pluralStringResource(R.plurals.msg_unread_cd, row.unreadCount, row.unreadCount) else null,
    ).joinToString(". ")
    D3Card(modifier = modifier.clickable(onClick = onOpen, role = Role.Button).semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), verticalAlignment = Alignment.Top) {
            // The kurum's list is the quieter one (web): no badge for the person, the course as plain grey text
            if (!kurum) ProviderLogo(url = row.providerLogo?.urls?.small?.takeIf { it.isNotBlank() }, name = name, size = KursbulSpacing.logo, typeColor = hueOf(row.otherKey(kurum)))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = time, style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal), color = if (unread) colors.ink else colors.muted, maxLines = 1)
                }
                row.courseName?.takeIf { it.isNotBlank() }?.let {
                    if (kurum) Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) else SoftPill(it)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal),
                        color = if (unread) colors.ink else colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (unread) UnreadBadge(row.unreadCount)
                }
            }
        }
    }
}

/** The unread count: a dark number on the coral (web `.badge`). */
@Composable
internal fun UnreadBadge(count: Int) {
    val colors = KursbulTheme.colors
    Text(
        text = if (count > 99) "99+" else count.toString(),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = colors.onType,
        maxLines = 1,
        modifier = Modifier.background(colors.typeArt, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s2, vertical = KursbulSpacing.s1),
    )
}

/** A white card that rises over the band, for the loading, error and empty states of the list. */
@Composable
private fun StateCard(content: @Composable () -> Unit) {
    D3Card(modifier = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)) { content() }
}
