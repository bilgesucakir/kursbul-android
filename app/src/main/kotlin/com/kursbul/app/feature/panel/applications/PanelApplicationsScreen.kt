package com.kursbul.app.feature.panel.applications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.applications.gradeText
import com.kursbul.app.feature.applications.pillKind
import com.kursbul.app.feature.applications.textRes
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.CourseType
import com.kursbul.core.panel.ApplicationSort
import com.kursbul.core.panel.PanelApplicationRules
import com.kursbul.core.panel.ProviderApplicationRow
import com.kursbul.core.panel.StatusFilter
import com.kursbul.app.feature.panel.excel.ExportSection
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Kurum paneli › Başvurular (web ApplicationsView): every course's applications. */
@Composable
fun PanelApplicationsScreen(providerId: String, onBack: () -> Unit, onOpen: (String) -> Unit, onOpenConversation: (String) -> Unit, startStatus: String? = null) {
    val start = StatusFilter.OPTIONS.firstOrNull { it.key == startStatus } ?: PanelApplicationRules.DEFAULT_STATUS
    val vm = appViewModel(key = "panel-apps-$providerId-${start.key}") { c, _ -> PanelApplicationsViewModel(providerId, null, c.providerApplications, c.providers, start) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    PageFrame(
        header = { BackTitleRow(stringResource(R.string.panel_applications), onBack) },
        quiet = true,
        refreshing = state.refreshing,
        onRefresh = vm::refresh,
    ) {
        if (state.exportCourses.isNotEmpty()) {
            ExportSection(
                key = "applicants-$providerId",
                name = stringResource(R.string.pxl_file_applicants),
                dated = false,
                courses = state.exportCourses.map { it.id to it.name },
                courseRequired = true,
                startCourse = state.courseId,
                kvkk = R.string.pxl_kvkk_applicants,
                hasData = !state.none,
            ) { c -> applicants(providerId, checkNotNull(c.courseId)) }
        }
        ApplicationsList(providerId, state, vm, oneCourse = false, onOpen = onOpen, onOpenConversation = onOpenConversation)
    }
}

/** The course's Başvurular tab: the same list for that course only (web CourseApplicationsTab). Call inside the course page's column. */
@Composable
fun ColumnScope.CourseApplicationsTab(providerId: String, courseId: String, courseName: String, onOpen: (String) -> Unit, onOpenConversation: (String) -> Unit) {
    val vm = appViewModel(key = "course-apps-$courseId") { c, _ -> PanelApplicationsViewModel(providerId, courseId, c.providerApplications, c.providers) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    ExportSection(
        key = "applicants-$courseId",
        name = stringResource(R.string.pxl_file_applicants),
        courseName = courseName,
        dated = false,
        kvkk = R.string.pxl_kvkk_applicants,
        hasData = !state.none,
    ) { applicants(providerId, courseId) }
    ApplicationsList(providerId, state, vm, oneCourse = true, onOpen = onOpen, onOpenConversation = onOpenConversation)
}

@Composable
private fun ColumnScope.ApplicationsList(
    providerId: String,
    state: ApplicationsListState,
    vm: PanelApplicationsViewModel,
    oneCourse: Boolean,
    onOpen: (String) -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    var messaging by rememberSaveable { mutableStateOf<String?>(null) }
    messaging?.let { id ->
        MessageApplicantDialog(providerId, id, onClose = { messaging = null }) { conversation ->
            messaging = null
            onOpenConversation(conversation)
        }
    }
    // Nothing in the list, nothing to filter (owner 2026-12-27)
    if (state.loading || state.items.isNotEmpty() || state.narrowed) Filters(state, oneCourse, vm)
    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pap_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
        state.items.isEmpty() && state.narrowed -> EmptyState(title = stringResource(R.string.pap_empty_filter), text = null)
        state.items.isEmpty() -> EmptyState(title = stringResource(R.string.pap_empty_title), text = stringResource(R.string.pap_empty_text))
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                state.items.forEach { ApplicationRow(it, oneCourse, onOpen = { onOpen(it.id) }, onMessage = { messaging = it.id }) }
            }
            LoadMore(hasMore = state.page + 1 < state.totalPages, loaded = state.page, state = state.more, onMore = vm::loadMore)
        }
    }
}

/** Durum and Kurs at the left, Sırala at the right and the applicant's name under them; without labels (owner 2026-12-24). */
@Composable
private fun Filters(state: ApplicationsListState, oneCourse: Boolean, vm: PanelApplicationsViewModel) {
    val statusOptions = StatusFilter.OPTIONS.map { it to statusName(it) }
    val courseOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + state.courses.map { it.id to it.name }
    ListTools(
        sorts = ApplicationSort.entries.map { it to stringResource(it.textRes()) },
        sort = state.sort,
        onSort = vm::sort,
        searchLabel = stringResource(R.string.pap_search),
        search = state.search,
        onType = vm::typing,
        onSearch = vm::search,
        narrowed = state.narrowed,
        onClear = vm::clear,
        // One course shows only the status, which stands on the page
        active = if (oneCourse) null else listOf(state.filter != PanelApplicationRules.DEFAULT_STATUS, state.courseId != null).count { it },
    ) {
        PillDropdown(statusOptions, state.filter, vm::status)
        if (!oneCourse && state.courses.isNotEmpty()) PillDropdown(courseOptions, state.courseId, vm::course)
    }
}

@Composable
private fun statusName(f: StatusFilter): String = when (f) {
    StatusFilter.NEW -> stringResource(R.string.pap_status_new)
    StatusFilter.ALL -> stringResource(R.string.pap_status_all)
    else -> f.status?.let { stringResource(it.textRes()) } ?: f.key
}

private fun ApplicationSort.textRes(): Int = when (this) {
    ApplicationSort.NEWEST -> R.string.pap_sort_newest
    ApplicationSort.OLDEST -> R.string.pap_sort_oldest
    ApplicationSort.NAME_ASC -> R.string.pap_sort_name_asc
    ApplicationSort.NAME_DESC -> R.string.pap_sort_name_desc
    ApplicationSort.STATUS -> R.string.pap_sort_status
}

/** A filter as a pill that opens its list (as İstatistikler's course choice). */
@Composable
fun <T> PillDropdown(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val colors = KursbulTheme.colors
    var open by remember { mutableStateOf(false) }
    val text = options.firstOrNull { it.first == selected }?.second ?: options.firstOrNull()?.second.orEmpty()
    Box {
        Text(
            text = "$text ▾",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = PILL_MAX)
                .background(colors.field, KursbulShapes.pill)
                .clickable(role = Role.DropdownList, onClick = { open = true })
                .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.raised) {
            options.forEach { (value, label) ->
                val on = value == selected
                DropdownMenuItem(
                    // The chosen row is soft blue, as in the web's lists
                    modifier = if (on) Modifier.background(colors.primarySoft) else Modifier,
                    text = { Text(label, color = if (on) colors.primaryText else colors.ink) },
                    onClick = { open = false; onSelect(value) },
                )
            }
        }
    }
}

private val PILL_MAX = 240.dp

/** Name and date, then age and course, then the status. A dot stands before one nobody has opened yet, with no coloured row (as the web, 2026-12-27). */
@Composable
private fun ApplicationRow(a: ProviderApplicationRow, oneCourse: Boolean, onOpen: () -> Unit, onMessage: () -> Unit) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val resources = LocalResources.current
    val name = listOf(a.applicantFirstName, a.applicantLastName).filter { it.isNotBlank() }.joinToString(" ")
    val unseen = stringResource(R.string.pap_unseen)
    val grade = a.applicantGrade
    val age = if (a.courseType == CourseType.EDUCATION && grade != null) gradeText(grade, resources) else stringResource(R.string.pap_age_value, a.applicantAge)
    val date = a.submittedAt?.let { DateTimeFormatter.ofPattern("d MMM yyyy", locale).withZone(ZoneId.of("Europe/Istanbul")).format(it) }
    Column(
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, KursbulShapes.card)
            .clickable(role = Role.Button, onClick = onOpen)
            .then(if (a.unseen) Modifier.semantics { contentDescription = "$unseen, $name" } else Modifier)
            .padding(KursbulSpacing.s4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (a.unseen) Box(Modifier.padding(end = KursbulSpacing.s2).size(KursbulSpacing.s2).background(colors.primary, KursbulShapes.pill))
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (a.unseen) FontWeight.ExtraBold else FontWeight.Bold),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (date != null) Text(text = date, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(start = KursbulSpacing.s2))
        }
        Text(
            text = if (oneCourse) age else stringResource(R.string.pap_row_line, age, a.courseName),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            QuietPill(text = stringResource(a.status.textRes()), kind = a.status.pillKind())
            if (a.status in PanelApplicationRules.MESSAGE_STATUSES) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onMessage) {
                    Icon(painterResource(R.drawable.ic_send), contentDescription = stringResource(R.string.pmsg_to, name), tint = colors.primaryText)
                }
            }
        }
    }
}
