package com.kursbul.app.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.search.BackChip
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.AppNotification
import com.kursbul.core.notifications.DayLabel
import com.kursbul.core.notifications.Inbox
import com.kursbul.core.notifications.NotificationKind
import com.kursbul.core.notifications.NotificationSentence
import com.kursbul.core.notifications.NotificationTarget
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first

/**
 * Bildirimler, opened from the bell on any user tab and the Bildirimler tab of the kurum side (no back there; web NotificationsView, Design 3.0): the band with back, title, Tümü / Okunmamış and
 * "Tümünü okundu işaretle" while something is unread; rows grouped by day (Bugün, Dün, the date) with a coloured badge per kind, the sentence
 * (bold when unread), the course and the time; a page at a time. Opening a row marks it read and goes to its page ([onOpen]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsPage(accountId: String, onBack: (() -> Unit)?, onOpen: (NotificationTarget) -> Unit, userSide: Boolean = true) {
    val vm = appViewModel(key = "notifications-$accountId") { c, _ -> NotificationsViewModel(accountId, c.notifications, c.myCourses, c.applications, c.chat, c.unreadNotifications, kurumNames = if (userSide) null else kurumNames(c)) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val listState = rememberLazyListState()
    LaunchedEffect(state.loading) { if (state.loading) listState.scrollToItem(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    val now = Instant.now()

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize().background(colors.bg)) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            item(key = "band") {
                // A short band: the list starts under it (the day headings are not pulled over it)
                Band(bottom = KursbulSpacing.s5) {
                    // The kurum side has it as a tab: no back there
                    onBack?.let { BackChip(it) }
                    BandTitle(stringResource(R.string.tab_notifications))
                    // On the band, above the coloured stripe (owner 2026-12-28), like the chips of Başvurularım. No notification at all: nothing to filter
                    if (state.loading || state.items.isNotEmpty() || state.onlyUnread) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                            Row(Modifier.weight(1f).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                                FilterChip(stringResource(R.string.notif_all), on = !state.onlyUnread) { vm.showUnread(false) }
                                FilterChip(stringResource(R.string.notif_unread), on = state.onlyUnread) { vm.showUnread(true) }
                            }
                            if (state.hasUnread) MarkAllButton(busy = state.busy, onClick = vm::markAll)
                        }
                    }
                }
            }
            val lift = Modifier.padding(horizontal = KursbulSpacing.s4)
            state.markAllError?.let { e -> item(key = "mark-error") { Box(lift) { MessageBox(MessageKind.ERROR, e.text()) } } }
            when {
                state.loading -> item(key = "loading") { D3Card(modifier = lift) { LoadingBlock() } }
                state.error != null -> item(key = "error") {
                    D3Card(modifier = lift) { ErrorState(title = stringResource(R.string.notif_load_error), detail = state.error?.text().orEmpty(), onRetry = vm::retry) }
                }
                state.items.isEmpty() -> item(key = "empty") {
                    D3Card(modifier = lift) {
                        Box(
                            Modifier.padding(top = KursbulSpacing.s4).align(Alignment.CenterHorizontally).size(56.dp).background(colors.primarySoft, KursbulShapes.pill),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.ic_tab_bell), contentDescription = null, tint = colors.primaryText, modifier = Modifier.size(28.dp))
                        }
                        EmptyState(title = stringResource(if (state.onlyUnread) R.string.notif_empty_unread else R.string.notif_empty_all), text = null, centered = true)
                    }
                }
                else -> {
                    Inbox.groups(state.items).forEachIndexed { index, (day, rows) ->
                        item(key = "day-$index-$day") {
                            // The day headings sit under the band (web .day-label), never over it
                            Text(
                                text = day?.let { dayText(Inbox.dayLabel(rows.first().createdAt ?: now, now)) }.orEmpty(),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.muted,
                                modifier = Modifier
                                    .padding(horizontal = KursbulSpacing.s5)
                                    .padding(top = KursbulSpacing.s2)
                                    .semantics { heading() },
                            )
                        }
                        items(rows, key = { it.id }) { n ->
                            NotificationRow(
                                n = n,
                                course = state.courseName(n),
                                now = now,
                                manager = !userSide,
                                onOpen = {
                                    vm.markRead(n)
                                    Inbox.target(n, manager = !userSide)?.let(onOpen)
                                },
                                modifier = Modifier.padding(horizontal = KursbulSpacing.s4),
                            )
                        }
                    }
                    item(key = "more") { LoadMore(hasMore = state.page < state.totalPages, loaded = state.page, state = state.more, onMore = vm::loadMore) }
                }
            }
            item(key = "end") { Box(Modifier.padding(bottom = KursbulSpacing.s4)) }
        }
    }
}

@Composable
private fun FilterChip(text: String, on: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = if (on) colors.band else colors.onBand,
        modifier = Modifier
            .background(if (on) colors.onBand else colors.glassStrong, KursbulShapes.pill)
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
    )
}

/** "Tümünü okundu işaretle": the double tick beside the filter, its words read out (web `.mark-all`, its text hidden on phones). */
@Composable
private fun MarkAllButton(busy: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    val label = stringResource(R.string.notif_mark_all)
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(colors.glassStrong, KursbulShapes.pill)
            .clickable(enabled = !busy, role = Role.Button, onClickLabel = label, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_check_double), contentDescription = null, tint = colors.onBand, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun NotificationRow(n: AppNotification, course: String?, now: Instant, manager: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val target = Inbox.target(n, manager)
    val sentence = sentenceText(Inbox.sentence(n, manager))
    val courseLine = course?.let { stringResource(R.string.notif_in_course, it) }
    val time = n.createdAt?.let { timeText(it, now, locale) }.orEmpty()
    val unreadMark = stringResource(R.string.notif_unread)
    val spoken = listOfNotNull(if (!n.read) unreadMark else null, sentence, courseLine, time).joinToString(". ")
    // A row with somewhere to go, or an unread one (opening marks it read), can be tapped; a read row with no page is plain text
    val tappable = target != null || !n.read
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(if (n.read) colors.surface else colors.field, KursbulShapes.card)
            .then(if (tappable) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
            .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s3)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        KindBadge(Inbox.kind(n), unread = !n.read)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                sentence,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (n.read) FontWeight.ExtraBold else FontWeight.Black),
                color = colors.ink,
            )
            courseLine?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
            Text(time, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        if (target != null) Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp))
    }
}

/** The round badge of a kind (web `.kind-*`): its colour and icon, on the user and the kurum side (owner 2026-12-24). */
@Composable
private fun KindBadge(kind: NotificationKind, unread: Boolean) {
    val colors = KursbulTheme.colors
    val (fill, ink, icon) = when (kind) {
        NotificationKind.APPLICATION -> Triple(colors.primary, colors.onPrimary, R.drawable.ic_apply)
        NotificationKind.MESSAGE -> Triple(colors.typeSports, colors.onType, R.drawable.ic_send)
        NotificationKind.SPACE -> Triple(colors.typeMusic, colors.onType, R.drawable.ic_calendar)
        NotificationKind.DUES -> Triple(colors.typeCrafts, colors.onType, R.drawable.ic_tag)
        NotificationKind.CANCEL -> Triple(colors.typeArt, colors.onType, R.drawable.ic_x_circle)
        NotificationKind.MATCH -> Triple(colors.typeEducation, colors.onType, R.drawable.ic_type_education)
        NotificationKind.OTHER -> Triple(if (unread) colors.fieldHover else colors.field, colors.muted, R.drawable.ic_tab_bell)
    }
    Box(Modifier.size(40.dp).background(fill, KursbulShapes.pill), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun sentenceText(s: NotificationSentence): String = when (s) {
    is NotificationSentence.DuesFirst -> stringResource(R.string.notif_dues_first, s.course, duesDates(s, LocalConfiguration.current.locales[0]))
    is NotificationSentence.DuesLast -> stringResource(R.string.notif_dues_last, s.course)
    is NotificationSentence.Simple -> stringResource(
        when (s.key) {
            "NEW_ANNOUNCEMENT" -> R.string.notif_new_announcement
            "NEW_EVENT" -> R.string.notif_new_event
            "TRYOUT_INVITE" -> R.string.notif_tryout_invite
            "NEW_MESSAGE" -> R.string.notif_new_message
            "NEW_COURSE_MATCH" -> R.string.notif_new_course_match
            "NEW_APPLICATION" -> R.string.notif_new_application
            "COURSE_UNAVAILABLE" -> R.string.notif_course_unavailable
            "HEALTH_CONSENT_WITHDRAWN" -> R.string.notif_health_withdrawn
            "app.SUBMITTED" -> R.string.notif_app_submitted
            "app.IN_REVIEW" -> R.string.notif_app_in_review
            "app.TRYOUT_PENDING" -> R.string.notif_app_tryout_pending
            "app.ACCEPTED" -> R.string.notif_app_accepted
            "app.REJECTED" -> R.string.notif_app_rejected
            "app.REMOVED" -> R.string.notif_app_removed
            "app.WITHDRAWN" -> R.string.notif_app_withdrawn
            "app.LEFT" -> R.string.notif_app_left
            "join.ACCEPTED" -> R.string.notif_join_accepted
            "join.REJECTED" -> R.string.notif_join_rejected
            "join.EXPIRED" -> R.string.notif_join_expired
            "join.WITHDRAWN" -> R.string.notif_join_withdrawn
            "join.PENDING" -> R.string.notif_join_pending
            "mapp.SUBMITTED" -> R.string.notif_mapp_submitted
            "mapp.WITHDRAWN" -> R.string.notif_mapp_withdrawn
            "mapp.LEFT" -> R.string.notif_mapp_left
            "mapp.other" -> R.string.notif_mapp_other
            "mjoin.PENDING" -> R.string.notif_mjoin_pending
            "mjoin.WITHDRAWN" -> R.string.notif_mjoin_withdrawn
            "mjoin.other" -> R.string.notif_mjoin_other
            else -> R.string.notif_other
        },
    )
}

@Composable
private fun dayText(label: DayLabel): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (label) {
        DayLabel.Today -> stringResource(R.string.notif_today)
        DayLabel.Yesterday -> stringResource(R.string.notif_yesterday)
        is DayLabel.Date -> DateTimeFormatter.ofPattern(if (label.withYear) "d MMMM yyyy" else "d MMMM", locale).format(label.date)
    }
}

/** "1-5 Aralık". */
private fun duesDates(s: NotificationSentence.DuesFirst, locale: Locale): String {
    val days = if (s.from == s.to) "${s.from}" else "${s.from}-${s.to}"
    return s.month?.let { days + " " + DateTimeFormatter.ofPattern("MMMM", locale).format(it) } ?: days
}

/** "şimdi", "5 dakika önce", "2 saat önce", then "9 Ara 14:05" in Istanbul time (web formatNotificationTime). */
@Composable
private fun timeText(at: Instant, now: Instant, locale: Locale): String {
    val minutes = Duration.between(at, now).toMinutes()
    return when {
        minutes < 1 -> stringResource(R.string.notif_ago_now)
        minutes < 60 -> pluralStringResource(R.plurals.notif_ago_minutes, minutes.toInt(), minutes.toInt())
        minutes < 24 * 60 -> (minutes / 60).toInt().let { pluralStringResource(R.plurals.notif_ago_hours, it, it) }
        else -> DateTimeFormatter.ofPattern("d MMM HH:mm", locale).format(at.atZone(Inbox.ZONE))
    }
}

/** The names of the kurum's courses, by course and by conversation; each list is a bonus, so a failed one is only left out. */
private fun kurumNames(c: com.kursbul.app.AppContainer): suspend () -> CourseNames = {
    val id = c.panel.state.filterIsInstance<com.kursbul.app.feature.panel.PanelState.Ready>().first().provider.id
    val courses = try {
        c.providers.courses(id).items.associate { it.id to it.name }
    } catch (_: com.kursbul.core.api.ApiException) {
        emptyMap()
    }
    val talks = try {
        c.providerChat.list(id, 0, KURUM_NAMES).items.mapNotNull { t -> t.courseName?.takeIf { it.isNotBlank() }?.let { t.id to it } }.toMap()
    } catch (_: com.kursbul.core.api.ApiException) {
        emptyMap()
    }
    CourseNames(courses, talks)
}

private const val KURUM_NAMES = 100
