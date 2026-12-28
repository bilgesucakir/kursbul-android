package com.kursbul.app.feature.panel.courses

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.search.EnumTexts
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.CourseSort
import com.kursbul.core.model.CourseStatus
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.model.NamedRef
import com.kursbul.core.model.PanelCourse
import java.time.Instant

/**
 * Kurslar (web CoursesView, docs/tabs/panel-courses.md section 1): "Kurs ekle", the Başlangıç "3/10 kurs", the status filter, the order and the
 * name search (ListTools), one card per course (name, status, admin hold and its note, taking applications, new applications, join requests, last update) ; the list grows while scrolling.
 */
@Composable
fun PanelCoursesScreen(providerId: String, courseLimit: Int?, onBack: () -> Unit, onOpen: (String, CourseTab?) -> Unit, onAdd: () -> Unit) {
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
        // Nothing in the list, nothing to filter (owner 2026-12-27)
        if (state.loading || state.items.isNotEmpty() || state.narrowed) ListTools(
            sorts = CourseSort.entries.map { it to stringResource(it.textRes()) },
            sort = state.sort,
            onSort = vm::sort,
            searchLabel = stringResource(R.string.pc_search),
            search = state.search,
            onType = vm::typing,
            onSearch = vm::search,
            narrowed = state.narrowed,
            onClear = vm::clear,
        ) {
            PillDropdown(
                options = listOf(null, CourseStatus.PUBLISHED, CourseStatus.DRAFT, CourseStatus.ARCHIVED).map { it to stringResource(it?.textRes() ?: R.string.pap_status_all) },
                selected = state.status,
                onSelect = vm::filter,
            )
        }
        when {
            state.loading -> LoadingBlock()
            state.failed -> ErrorState(title = stringResource(R.string.pc_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
            state.items.isEmpty() && !state.narrowed -> EmptyState(title = stringResource(R.string.pc_empty_title), text = stringResource(R.string.pc_empty_text), actionText = stringResource(R.string.pc_add), onAction = onAdd, actionIcon = R.drawable.ic_plus, primary = true)
            state.items.isEmpty() -> EmptyState(
                title = stringResource(if (state.q.isNotEmpty()) R.string.pc_empty_search_title else R.string.pc_empty_filter_title),
                text = stringResource(if (state.q.isNotEmpty()) R.string.pc_empty_search_text else R.string.pc_empty_filter_text),
                actionText = stringResource(R.string.pstu_clear),
                onAction = vm::clear,
            )
            else -> {
                state.items.forEach { CourseRow(it, onOpen = { t -> onOpen(it.id, t) }) }
                LoadMore(hasMore = state.page + 1 < state.totalPages, loaded = state.page, state = state.more, onMore = vm::loadMore)
            }
        }
    }
}

@Composable
private fun CourseRow(course: PanelCourse, onOpen: (CourseTab?) -> Unit) {
    val colors = KursbulTheme.colors
    val status = CourseStatus.entries.firstOrNull { it.name == course.status }
    D3Card(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = { onOpen(null) })) {
        Text(
            text = course.name.ifBlank { stringResource(R.string.pc_unnamed) },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
        )
        val kind = courseKindLine(CourseType.entries.firstOrNull { it.name == course.type } ?: CourseType.UNKNOWN, course.branch, course.customBranchName, LessonFormat.entries.firstOrNull { it.name == course.lessonFormat } ?: LessonFormat.UNKNOWN)
        if (kind.isNotBlank()) Text(text = kind, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        FlowRow(
            modifier = Modifier.padding(top = KursbulSpacing.s2),
            horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        ) {
            if (status != null) QuietPill(text = stringResource(status.textRes()), kind = status.pill())
            if (course.onAdminHold) QuietPill(text = stringResource(R.string.pc_hold), kind = PillKind.DANGER)
            if (course.hasActiveDiscount) DiscountPill()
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
                QuietButton(text = pluralStringResource(R.plurals.pc_new_apps, course.newApplicationCount, course.newApplicationCount), onClick = { onOpen(CourseTab.APPLICATIONS) })
            }
            if (course.pendingJoinCount > 0) {
                QuietButton(text = pluralStringResource(R.plurals.pc_pending_joins, course.pendingJoinCount, course.pendingJoinCount), onClick = { onOpen(CourseTab.MEMBERS) })
            }
            course.updatedAt?.let {
                Text(text = stringResource(R.string.pc_updated, relativeDay(it)), style = MaterialTheme.typography.bodySmall, color = colors.faint)
            }
        }
    }
}

/** "İndirimli" on orange, by the status (web `cbadge tone-eq`). */
@Composable
internal fun DiscountPill() {
    val colors = KursbulTheme.colors
    Text(
        text = stringResource(R.string.filter_discounted),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colors.ink,
        modifier = Modifier.background(colors.typeCrafts.copy(alpha = 0.3f), KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
    )
}

/** "Spor › Voleybol · Grup": the course type, its branch in the phone's language and the lesson format. */
@Composable
internal fun courseKindLine(type: CourseType, branch: NamedRef?, custom: String?, format: LessonFormat): String {
    val english = currentLocale().language == "en"
    val typeName = EnumTexts.type(type)?.let { stringResource(it) }
    val branchName = branch?.let { if (english) it.nameEn ?: it.nameTr else it.nameTr ?: it.nameEn } ?: custom
    val formatName = EnumTexts.format(format)?.let { stringResource(it) }
    return listOfNotNull(listOfNotNull(typeName, branchName?.ifBlank { null }).joinToString(" › ").ifBlank { null }, formatName).joinToString(" · ")
}

/** "bugün", "2 gün önce" in the phone's language. */
fun relativeDay(at: Instant, now: Long = System.currentTimeMillis()): String =
    DateUtils.getRelativeTimeSpanString(at.toEpochMilli(), now, DateUtils.DAY_IN_MILLIS).toString()

fun CourseStatus.textRes(): Int = when (this) {
    CourseStatus.PUBLISHED -> R.string.pc_status_published
    CourseStatus.DRAFT -> R.string.pc_status_draft
    CourseStatus.ARCHIVED -> R.string.pc_status_archived
}

/** As the web StatusText: published green, a draft and an archived course grey. */
fun CourseStatus.pill(): PillKind = if (this == CourseStatus.PUBLISHED) PillKind.SUCCESS else PillKind.NEUTRAL

private fun CourseSort.textRes(): Int = when (this) {
    CourseSort.NEWEST -> R.string.pc_sort_newest
    CourseSort.OLDEST -> R.string.pc_sort_oldest
    CourseSort.NAME_ASC -> R.string.sort_name_asc
    CourseSort.NAME_DESC -> R.string.sort_name_desc
}
