package com.kursbul.app.feature.panel.students

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.StatusPill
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
        state.counts?.let { c ->
            Text(stringResource(R.string.pstu_summary, c.total, c.byStatus["ACTIVE"] ?: 0), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        KursbulTextField(
            label = stringResource(R.string.pstu_search),
            value = state.search,
            onValueChange = vm::typing,
            imeAction = ImeAction.Search,
            onImeAction = vm::search,
        )
        Filters(state, vm)
        if (state.narrowed) QuietButton(text = stringResource(R.string.pstu_clear), onClick = vm::clear, icon = R.drawable.ic_x_circle)
        when {
            state.loading -> LoadingBlock()
            state.failed -> ErrorState(title = stringResource(R.string.pstu_load_error), detail = "", onRetry = vm::retry)
            state.items.isEmpty() && (state.narrowed || state.query.status != null) && (state.counts?.total ?: 0) > 0 ->
                EmptyState(title = stringResource(R.string.pstu_empty_filter_title), text = stringResource(R.string.pstu_empty_filter_text))
            state.items.isEmpty() -> EmptyState(title = stringResource(R.string.pstu_empty_title), text = stringResource(R.string.pstu_empty_text))
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                    state.items.forEach { StudentRow(it, onOpen = { onOpen(it.id) }) }
                }
                if (state.totalPages > 1) PagerNav(current = state.query.page + 1, total = state.totalPages, onPage = { vm.goTo(it - 1) })
            }
        }
    }
}

@Composable
private fun Filters(state: StudentsState, vm: StudentsViewModel) {
    val counts = state.counts
    fun withCount(text: String, n: Int?) = if (n == null) text else "$text ($n)"
    val statusOptions = listOf<Pair<String?, String>>(
        "ACTIVE" to withCount(stringResource(R.string.pstu_status_active), counts?.byStatus?.get("ACTIVE")),
        "PASSIVE" to withCount(stringResource(R.string.pstu_status_passive), counts?.byStatus?.get("PASSIVE")),
        null to withCount(stringResource(R.string.pstu_status_all), counts?.total),
    )
    val sortOptions = listOf(
        "NAME_ASC" to stringResource(R.string.pap_sort_name_asc),
        "NAME_DESC" to stringResource(R.string.pap_sort_name_desc),
        "NEWEST" to stringResource(R.string.pap_sort_newest),
    )
    val sourceOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pstu_all_sources)) +
        listOf("APPLICATION", "MANUAL", "JOIN_CODE").map { it to stringResource(sourceRes(it)) }
    val courseOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + state.courses.map { it.id to it.name }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        item(key = "status") { PillDropdown(statusOptions, state.query.status, vm::status) }
        item(key = "sort") { PillDropdown(sortOptions, state.query.sort, vm::sort) }
        if (state.courses.isNotEmpty()) item(key = "course") { PillDropdown(courseOptions, state.query.courseId, vm::course) }
        item(key = "source") { PillDropdown(sourceOptions, state.query.source, vm::source) }
    }
}

/** Name and age, then the open courses, then where the student came from (plain text, no pill); a passive student says so. */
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
        if (s.status == "PASSIVE") StatusPill(text = stringResource(R.string.pstu_status_passive), kind = PillKind.WARNING)
    }
}
