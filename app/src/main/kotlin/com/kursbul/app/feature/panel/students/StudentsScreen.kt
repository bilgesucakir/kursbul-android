package com.kursbul.app.feature.panel.students

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.StudentSummary

/**
 * Kurum › Öğrenciler. Every kurum manager reads it; adding needs STUDENT_MANAGEMENT ([canWrite]), otherwise a plan note shows.
 * [refreshKey] changes when a student page saved or deleted something, so the list reloads on the way back.
 */
@Composable
fun StudentsScreen(providerId: String, canWrite: Boolean, refreshKey: Int, onBack: () -> Unit, onOpen: (String) -> Unit, onAdd: () -> Unit) {
    val vm = appViewModel(key = "students-$providerId") { c, _ -> StudentsViewModel(providerId, c.studentAdmin, c.providers) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LaunchedEffect(refreshKey) { if (refreshKey > 0) vm.refresh() }
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_students), onBack) }, quiet = true) {
        ExportSection(key = "attendance-$providerId", name = stringResource(R.string.pxl_file_attendance), courses = state.courses.map { it.id to it.name }) { c ->
            attendance(providerId, c.courseId, c.from, c.to.ifEmpty { null })
        }
        if (canWrite) PrimaryButton(text = stringResource(R.string.pstu_add), onClick = onAdd, icon = R.drawable.ic_plus)
        else MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.pstu_plan_notice))
        if (state.pendingJoins > 0) MessageBox(kind = MessageKind.INFO, text = pluralStringResource(R.plurals.pstu_pending_joins, state.pendingJoins, state.pendingJoins))
        state.counts?.let { c ->
            Text(stringResource(R.string.pstu_summary, c.total, c.byStatus["ACTIVE"] ?: 0), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        Filters(state, vm)
        when {
            state.loading -> LoadingBlock()
            state.failed -> ErrorState(title = stringResource(R.string.pstu_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
            state.items.isEmpty() && state.narrowed && (state.counts?.total ?: 0) > 0 ->
                EmptyState(title = stringResource(R.string.pstu_empty_filter_title), text = stringResource(R.string.pstu_empty_filter_text), actionText = stringResource(R.string.pstu_clear), onAction = vm::clear)
            state.items.isEmpty() -> EmptyState(
                title = stringResource(R.string.pstu_empty_title),
                text = stringResource(R.string.pstu_empty_text),
                actionText = if (canWrite) stringResource(R.string.pstu_add) else null,
                onAction = onAdd,
                actionIcon = R.drawable.ic_plus,
                primary = true,
            )
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                    state.items.forEach { StudentRow(it, onOpen = { onOpen(it.id) }) }
                }
                LoadMore(hasMore = state.query.page + 1 < state.totalPages, loaded = state.query.page, state = state.more, onMore = vm::loadMore)
            }
        }
    }
}

@Composable
private fun Filters(state: StudentsState, vm: StudentsViewModel) {
    val statusOptions = listOf<Pair<String?, String>>(
        "ACTIVE" to stringResource(R.string.pstu_status_active),
        "PASSIVE" to stringResource(R.string.pstu_status_passive),
        null to stringResource(R.string.pstu_status_all),
    )
    val sourceOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pstu_all_sources)) +
        listOf("APPLICATION", "MANUAL", "JOIN_CODE").map { it to stringResource(sourceRes(it)) }
    val courseOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + state.courses.map { it.id to it.name }
    // Nothing in the list, nothing to filter (owner 2026-12-27)
    if (!state.none) ListTools(
        sorts = STUDENT_SORTS.map { (key, label) -> key to stringResource(label) },
        sort = state.query.sort,
        onSort = vm::sort,
        searchLabel = stringResource(R.string.pstu_search),
        search = state.search,
        onType = vm::typing,
        onSearch = vm::search,
        narrowed = state.narrowed,
        onClear = vm::clear,
        active = listOf(state.query.status != "ACTIVE", state.query.courseId != null, state.query.source != null).count { it },
    ) {
        PillDropdown(statusOptions, state.query.status, vm::status)
        if (state.courses.isNotEmpty()) PillDropdown(courseOptions, state.query.courseId, vm::course)
        PillDropdown(sourceOptions, state.query.source, vm::source)
    }
}

/** The API's orders and their words. */
private val STUDENT_SORTS = listOf(
    "NAME_ASC" to R.string.sort_name_asc,
    "NAME_DESC" to R.string.sort_name_desc,
    "NEWEST" to R.string.pap_sort_newest,
    "AGE_ASC" to R.string.pstu_sort_age_asc,
    "AGE_DESC" to R.string.pstu_sort_age_desc,
    "COURSE_ASC" to R.string.pstu_sort_course_asc,
    "COURSE_DESC" to R.string.pstu_sort_course_desc,
)

/** Name and age, then the open courses, where the student came from, whether an app account is linked, and Aktif or Pasif. */
@Composable
private fun StudentRow(s: StudentSummary, onOpen: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, KursbulShapes.card)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(KursbulSpacing.s4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = s.name.ifBlank { stringResource(R.string.pstu_unnamed) },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            s.age?.let { Text(stringResource(R.string.pap_age_value, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(start = KursbulSpacing.s2)) }
        }
        Text(
            text = if (s.openCourses.isEmpty()) stringResource(R.string.pstu_no_courses) else s.openCourses.joinToString(", ") { it.name },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(stringResource(sourceRes(s.source)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        Text(stringResource(if (s.linkedToAccount) R.string.pstu_app_yes else R.string.pstu_app_no), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        val passive = s.status == "PASSIVE"
        QuietPill(text = stringResource(if (passive) R.string.pstu_status_passive else R.string.pstu_status_active), kind = if (passive) PillKind.WARNING else PillKind.SUCCESS)
    }
}
