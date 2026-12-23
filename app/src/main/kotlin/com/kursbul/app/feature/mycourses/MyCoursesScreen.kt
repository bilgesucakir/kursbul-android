package com.kursbul.app.feature.mycourses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.formatMoment
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.components.TypeDot
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Account
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.MyCourse
import com.kursbul.core.model.MyCourseJoin

/**
 * Kurslarım (web MyCoursesView): the band with the title, the bell and "Davet kodu ile katıl"; one card per course with its type (the card or its
 * arrow opens the kurs alanı); the next events; the joins waiting for the kurum (Geri çek); and what the kurs alanı holds. Pull to refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyCoursesScreen(
    account: Account,
    onOpenNotifications: () -> Unit,
    onOpenSpace: (String) -> Unit,
    onJoin: () -> Unit,
    onFindCourses: () -> Unit,
) {
    val vm = appViewModel(key = "my-courses-${account.id}") { c, _ -> MyCoursesViewModel(account.id, c.myCourses) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    val lift = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)
    val side = Modifier.padding(horizontal = KursbulSpacing.s4)

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize().background(colors.bg)) {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            item(key = "band") {
                Band {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        BandTitle(stringResource(R.string.tab_my_courses))
                        com.kursbul.app.ui.components.NotificationBell(onOpenNotifications)
                    }
                    PrimaryButton(text = stringResource(R.string.mycourses_join), onClick = onJoin, icon = R.drawable.ic_plus)
                }
            }
            when {
                state.loading -> item(key = "loading") { D3Card(modifier = lift) { LoadingBlock() } }
                state.error != null -> item(key = "error") {
                    D3Card(modifier = lift) { ErrorState(title = stringResource(R.string.mycourses_load_error), detail = state.error?.text().orEmpty(), onRetry = vm::retry) }
                }
                else -> {
                    item(key = "top") {
                        Column(modifier = lift, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                            if (state.withdrawn) MessageBox(MessageKind.SUCCESS, stringResource(R.string.mycourses_withdrawn))
                            state.withdrawError?.let { MessageBox(MessageKind.ERROR, it.text()) }
                            if (state.isEmpty) {
                                D3Card {
                                    EmptyState(
                                        title = stringResource(R.string.mycourses_empty_title),
                                        text = null,
                                        actionText = stringResource(R.string.mycourses_empty_action),
                                        onAction = onFindCourses,
                                        actionIcon = R.drawable.ic_search,
                                    )
                                }
                            }
                        }
                    }
                    itemsIndexed(state.courses, key = { _, c -> "c-" + c.key }) { _, course ->
                        CourseCard(
                            course = course,
                            forWhom = if (course.isForOther(account.firstName, account.lastName)) stringResource(R.string.mycourses_for_other, course.applicantName) else null,
                            onOpen = { onOpenSpace(course.courseId) },
                            modifier = side,
                        )
                    }
                    if (state.events.isNotEmpty()) {
                        item(key = "events") {
                            SectionCard(title = stringResource(R.string.mycourses_upcoming), accent = colors.typeEducation, modifier = side) {
                                for (e in state.events) EventRow(e)
                            }
                        }
                    }
                    if (state.pending.isNotEmpty()) {
                        item(key = "pending") {
                            SectionCard(title = stringResource(R.string.mycourses_pending), accent = colors.typeCrafts, modifier = side) {
                                for (j in state.pending) PendingRow(j, onWithdraw = { vm.askWithdraw(j) })
                            }
                        }
                    }
                    item(key = "info") {
                        SectionCard(title = stringResource(R.string.mycourses_space_title), accent = colors.typeMusic, modifier = side) {
                            for (line in listOf(R.string.mycourses_space_1, R.string.mycourses_space_2, R.string.mycourses_space_3)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.primaryText, modifier = Modifier.size(18.dp))
                                    Text(stringResource(line), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                }
                            }
                            Text(stringResource(R.string.mycourses_space_note), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        }
                    }
                    item(key = "end") { Box(Modifier.padding(bottom = KursbulSpacing.s4)) }
                }
            }
        }
    }

    state.toWithdraw?.let { j ->
        AlertDialog(
            onDismissRequest = vm::dismiss,
            containerColor = colors.raised,
            titleContentColor = colors.ink,
            textContentColor = colors.muted,
            shape = KursbulShapes.card,
            title = { Text(stringResource(R.string.mycourses_withdraw_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.mycourses_withdraw_text, j.courseName, j.studentName), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = vm::withdraw, enabled = !state.busy) {
                    Text(stringResource(if (state.busy) R.string.action_working else R.string.mycourses_withdraw), color = colors.danger)
                }
            },
            dismissButton = { TextButton(onClick = vm::dismiss, enabled = !state.busy) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun CourseCard(course: MyCourse, forWhom: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    D3Card(modifier = modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            TypeDot(course.courseType)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                Text(
                    text = course.courseName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = course.providerName, style = MaterialTheme.typography.bodyMedium, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                forWhom?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink) }
            }
            // The arrow opens the kurs alanı (the whole card does too)
            IconButton(onClick = onOpen) {
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.mycourses_open_space, course.courseName), tint = colors.primaryText)
            }
        }
    }
}

@Composable
private fun EventRow(e: CourseEvent) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(e.courseName, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        Text(e.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        formatMoment(e.startsAt, locale)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.ink) }
        e.place?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.mycourses_place, it), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
    }
}

@Composable
private fun PendingRow(j: MyCourseJoin, onWithdraw: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(j.courseName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        Text(j.providerName, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        Text(stringResource(R.string.mycourses_for_other, j.studentName), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            StatusPill(text = stringResource(R.string.mycourses_pending_pill), kind = PillKind.WARNING)
            QuietButton(text = stringResource(R.string.mycourses_withdraw), onClick = onWithdraw)
        }
    }
}
