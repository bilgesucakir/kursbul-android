package com.kursbul.app.feature.panel.courses

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.CourseStatus
import com.kursbul.core.model.PanelCourse
import java.time.Instant

/**
 * Kurslar (web CoursesView, docs/tabs/panel-courses.md section 1): "Kurs ekle", the Başlangıç "3/10 kurs", the status filter with counts
 * (newest update first, as the web: no sort control), one card per course (name, status, admin hold and its note, taking applications, new applications, join requests, last update) and numbered pages.
 */
@Composable
fun PanelCoursesScreen(providerId: String, courseLimit: Int?, onBack: () -> Unit, onOpen: (String) -> Unit, onAdd: () -> Unit) {
    val vm = appViewModel(key = "panel-courses-$providerId") { c, _ -> PanelCoursesViewModel(providerId, c.providers) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    PageFrame(
        header = { BackTitleRow(stringResource(R.string.panel_courses), onBack) },
        quiet = true,
        refreshing = state.refreshing,
        onRefresh = vm::refresh,
    ) {
        PrimaryButton(text = stringResource(R.string.pc_add), onClick = onAdd, icon = R.drawable.ic_plus)
        // "3/10 kurs": published courses against the plan limit (Başlangıç), left out when the plan has none (web plan-count)
        val published = state.counts?.of(CourseStatus.PUBLISHED)
        if (courseLimit != null && published != null) {
            Text(
                text = pluralStringResource(R.plurals.pc_plan_count, courseLimit, published, courseLimit),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = KursbulTheme.colors.muted,
                modifier = Modifier.background(KursbulTheme.colors.surface, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
            )
        }
        StatusFilter(state, onSelect = vm::filter)
        when {
            state.loading -> LoadingBlock()
            state.failed -> ErrorState(title = stringResource(R.string.pc_load_error), detail = "", onRetry = vm::retry)
            state.items.isEmpty() && state.status == null -> EmptyState(title = stringResource(R.string.pc_empty_title), text = stringResource(R.string.pc_empty_text))
            state.items.isEmpty() -> EmptyState(
                title = stringResource(R.string.pc_empty_filter_title),
                text = stringResource(R.string.pc_empty_filter_text),
                actionText = stringResource(R.string.pc_status_all),
                onAction = { vm.filter(null) },
            )
            else -> {
                state.items.forEach { CourseRow(it, onOpen = { onOpen(it.id) }) }
                if (state.totalPages > 1) PagerNav(current = state.page + 1, total = state.totalPages, onPage = { vm.goTo(it - 1) })
            }
        }
    }
}

/** Tümü and one chip per status with its count (web filter tabs), sideways; the chosen one is filled blue. */
@Composable
private fun StatusFilter(state: CoursesState, onSelect: (CourseStatus?) -> Unit) {
    val colors = KursbulTheme.colors
    val options: List<CourseStatus?> = listOf(null, CourseStatus.PUBLISHED, CourseStatus.DRAFT, CourseStatus.ARCHIVED)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        items(options, key = { it?.name ?: "all" }) { option ->
            val on = option == state.status
            val name = stringResource(option.textRes())
            val count = state.counts?.of(option)
            Text(
                text = if (count != null) stringResource(R.string.pc_filter_count, name, count) else name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (on) colors.onPrimary else colors.ink,
                modifier = Modifier
                    .background(if (on) colors.primary else colors.field, KursbulShapes.pill)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(option) })
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
            )
        }
    }
}

@Composable
private fun CourseRow(course: PanelCourse, onOpen: () -> Unit) {
    val colors = KursbulTheme.colors
    val status = CourseStatus.entries.firstOrNull { it.name == course.status }
    D3Card(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)) {
        Text(
            text = course.name.ifBlank { stringResource(R.string.pc_unnamed) },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
        )
        Row(
            modifier = Modifier.padding(top = KursbulSpacing.s2),
            horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status != null) StatusPill(text = stringResource(status.textRes()), kind = status.pill())
            if (course.onAdminHold) StatusPill(text = stringResource(R.string.pc_hold), kind = PillKind.DANGER)
        }
        Column(modifier = Modifier.padding(top = KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            val holdNote = course.adminHoldNote
            if (course.onAdminHold && !holdNote.isNullOrBlank()) {
                Text(text = stringResource(R.string.pc_hold_note, holdNote), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
            if (status == CourseStatus.PUBLISHED) {
                Text(
                    text = stringResource(if (course.acceptingApplications) R.string.pc_apps_open else R.string.pc_apps_closed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }
            if (course.newApplicationCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.pc_new_apps, course.newApplicationCount, course.newApplicationCount),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primaryText,
                )
            }
            if (course.pendingJoinCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.pc_pending_joins, course.pendingJoinCount, course.pendingJoinCount),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primaryText,
                )
            }
            course.updatedAt?.let {
                Text(text = stringResource(R.string.pc_updated, relativeDay(it)), style = MaterialTheme.typography.bodySmall, color = colors.faint)
            }
        }
    }
}

/** "bugün", "2 gün önce" in the phone's language. */
fun relativeDay(at: Instant, now: Long = System.currentTimeMillis()): String =
    DateUtils.getRelativeTimeSpanString(at.toEpochMilli(), now, DateUtils.DAY_IN_MILLIS).toString()

fun CourseStatus?.textRes(): Int = when (this) {
    null -> R.string.pc_status_all
    CourseStatus.PUBLISHED -> R.string.pc_status_published
    CourseStatus.DRAFT -> R.string.pc_status_draft
    CourseStatus.ARCHIVED -> R.string.pc_status_archived
}

/** As the web StatusText: published green, a draft and an archived course grey. */
fun CourseStatus.pill(): PillKind = if (this == CourseStatus.PUBLISHED) PillKind.SUCCESS else PillKind.NEUTRAL
