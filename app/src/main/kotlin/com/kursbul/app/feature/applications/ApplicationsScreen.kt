package com.kursbul.app.feature.applications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.formatMoment
import com.kursbul.app.feature.search.OwnListTools
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandLead
import com.kursbul.app.ui.components.BarCard
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.IconCircle
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.components.typeColor
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.applications.ApplicationStatuses
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ApplicationSummary

/**
 * Başvurularım (web MyApplicationsView): the navy band with the title and "N başvurunuz var", a row of status filters, one card per application
 * (course, kurum, who it is for, the status in words and colour, the day it was sent, the tryout while it waits), numbered pages, pull to refresh,
 * and an empty state with "Kurs ara". [onOpen] opens one application; [onFindCourses] goes to Kurs ara.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplicationsScreen(accountId: String, onOpen: (String) -> Unit, onFindCourses: () -> Unit, onOpenNotifications: () -> Unit) {
    val vm = appViewModel(key = "applications-$accountId") { c, _ -> ApplicationsViewModel(accountId, c.applications) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val listState = rememberLazyListState()
    LaunchedEffect(state.loading) { if (state.loading) listState.scrollToItem(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    val locale = LocalConfiguration.current.locales[0]

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize().background(colors.bg)) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            item(key = "band") {
                Band {
                    com.kursbul.app.ui.components.BandTitleWithBell(stringResource(R.string.tab_applications), onOpenNotifications)
                    if (state.all.isNotEmpty()) {
                        BandLead(text = pluralStringResource(R.plurals.apps_count, state.all.size, state.all.size))
                    }
                    // No application, nothing to filter (owner 2026-12-27)
                    if (!state.isEmpty) StatusFilters(selected = state.status, onSelect = vm::filter)
                }
            }
            when {
                state.loading -> item(key = "loading") { StateCard { LoadingBlock() } }
                state.error != null -> item(key = "error") {
                    StateCard {
                        ErrorState(title = stringResource(R.string.apps_load_error), detail = state.error?.text().orEmpty(), onRetry = vm::retry)
                    }
                }
                state.isEmpty -> item(key = "empty") {
                    StateCard {
                        EmptyState(
                            title = stringResource(R.string.apps_empty_title),
                            text = stringResource(R.string.apps_empty_text),
                            actionText = stringResource(R.string.apps_empty_action),
                            onAction = onFindCourses,
                            actionIcon = R.drawable.ic_search,
                            primary = true,
                        )
                    }
                }
                else -> {
                    item(key = "tools") {
                        Column(Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)) {
                            OwnListTools(state.query, state.choices, onQuery = vm::query, byCourse = true)
                        }
                    }
                    if (state.items.isEmpty()) item(key = "empty-filter") {
                        D3Card(Modifier.padding(horizontal = KursbulSpacing.s4)) {
                            EmptyState(
                                title = stringResource(R.string.apps_empty_filter_title),
                                text = stringResource(R.string.apps_empty_filter_text),
                                actionText = stringResource(R.string.apps_show_all),
                                onAction = vm::clear,
                                actionIcon = R.drawable.ic_list,
                            )
                        }
                    }
                    items(state.items, key = { it.id }) { row ->
                        ApplicationRow(
                            row = row,
                            tryoutLine = state.tryouts[row.id]?.let {
                                stringResource(R.string.apps_tryout, formatMoment(it.at, locale).orEmpty(), it.place).trimEnd(',', ' ')
                            },
                            onOpen = { onOpen(row.id) },
                            modifier = Modifier.padding(horizontal = KursbulSpacing.s4),
                        )
                    }
                }
            }
            if (!state.loading && state.error == null) item(key = "flow") { FlowCard() }
        }
    }
}

/** "Tümü" and one chip per status, sideways; the chosen one is filled. Each chip is a radio button of one group. */
@Composable
private fun StatusFilters(selected: ApplicationStatus?, onSelect: (ApplicationStatus?) -> Unit) {
    val options: List<ApplicationStatus?> = listOf(null) + ApplicationStatuses.FILTER
    LazyRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        items(options, key = { it?.name ?: "all" }) { option ->
            val on = option == selected
            val colors = KursbulTheme.colors
            Text(
                text = stringResource(option?.textRes() ?: R.string.apps_filter_all),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (on) colors.band else colors.onBand,
                modifier = Modifier
                    .background(if (on) colors.onBand else colors.glassStrong, KursbulShapes.pill)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(option) })
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
            )
        }
    }
}

@Composable
private fun ApplicationRow(row: ApplicationSummary, tryoutLine: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val status = stringResource(row.status.textRes())
    val sent = formatMoment(row.submittedAt, locale)?.let { stringResource(R.string.apps_sent_on, it) }
    val who = if (row.relationship == ApplicationRelationship.SELF) {
        stringResource(R.string.apps_for_self)
    } else {
        stringResource(R.string.apps_for_other, listOf(row.applicantFirstName, row.applicantLastName).filter { it.isNotBlank() }.joinToString(" "))
    }
    val spoken = listOfNotNull(row.courseName, row.providerName, status, who, sent, tryoutLine).joinToString(". ")
    val bar = row.courseType?.let { colors.typeColor(it) } ?: colors.primary
    BarCard(bar = bar, top = false, modifier = modifier.clip(KursbulShapes.card).clickable(onClick = onOpen, role = Role.Button).semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                Text(
                    text = row.courseName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = row.providerName, style = MaterialTheme.typography.bodyMedium, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            StatusPill(text = status, kind = row.status.pillKind())
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = who, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.padding(top = KursbulSpacing.s2))
                tryoutLine?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink) }
                sent?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
            }
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.muted, modifier = Modifier.size(KursbulSpacing.icon))
        }
    }
}

/** "Başvuru nasıl ilerler?" (web `.flow`): the four steps with their status colours and one note. */
@Composable
private fun FlowCard() {
    val colors = KursbulTheme.colors
    D3Card(modifier = Modifier.padding(horizontal = KursbulSpacing.s4).padding(bottom = KursbulSpacing.s4)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            IconCircle(R.drawable.ic_apply, fill = colors.typeMusic, ink = colors.onType)
            Text(
                text = stringResource(R.string.apps_flow_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = colors.ink,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        for ((status, text) in FLOW) {
            Column(modifier = Modifier.padding(top = KursbulSpacing.s4), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                StatusPill(text = stringResource(status.textRes()), kind = status.pillKind())
                Text(text = stringResource(text), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
            }
        }
        Text(text = stringResource(R.string.apps_flow_note), style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = KursbulSpacing.s4))
    }
}

private val FLOW = listOf(
    ApplicationStatus.SUBMITTED to R.string.apps_flow_sent,
    ApplicationStatus.IN_REVIEW to R.string.apps_flow_review,
    ApplicationStatus.TRYOUT_PENDING to R.string.apps_flow_tryout,
    ApplicationStatus.ACCEPTED to R.string.apps_flow_accepted,
)

/** A white card that rises over the band, for the loading, error and empty states of the list. */
@Composable
private fun StateCard(content: @Composable () -> Unit) {
    D3Card(modifier = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)) { content() }
}
