package com.kursbul.app.feature.panel.duespage

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.ToneTile
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.panel.dues.periodWords
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.excel.anyPayment
import com.kursbul.app.feature.panel.excel.rememberHasData
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SegmentedSwitch
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.DuesRecordSort
import com.kursbul.core.api.DuesStatusRow
import com.kursbul.core.api.DuesStatusSort
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.panel.DuesRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Kurum › Aidat: Ödenmeyenler (every student whose period of today is not paid) and Ödemeler (every payment). The page only shows; "Aidat gir"
 * opens the Aidat tab of the course ([onEnter], with the student when one was chosen) and a period opens its payment ([onOpenPayment]).
 */
@Composable
fun DuesPageScreen(
    providerId: String,
    canWrite: Boolean,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onEnter: (courseId: String, studentId: String?) -> Unit,
    onOpenPayment: (courseId: String, duesId: String) -> Unit,
    onOpenStudent: (String) -> Unit,
) {
    val vm = appViewModel(key = "dues-page-$providerId") { c, _ -> DuesPageViewModel(providerId, c.duesOverview, c.providers) }
    val state by vm.state.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_dues), onBack) }, quiet = true) {
        val hasPayments = rememberHasData("dues-$providerId") { anyPayment(providerId, null) }
        ExportSection(key = "dues-$providerId", name = stringResource(R.string.pxl_file_dues), hasData = hasPayments) { c -> dues(providerId, null, c.from, c.to.ifEmpty { null }) }
        if (state.courses?.isEmpty() == true) {
            EmptyState(title = stringResource(R.string.pdp_courses_none), text = "")
            return@PageFrame
        }
        val enterable = state.enterable
        if (canWrite && enterable.isNotEmpty()) {
            PrimaryButton(text = stringResource(R.string.pdp_enter), onClick = { if (enterable.size == 1) onEnter(enterable.first().id, null) else choosing = true }, icon = R.drawable.ic_plus)
        }
        SegmentedSwitch(options = listOf(false to stringResource(R.string.pdp_tab_unpaid), true to stringResource(R.string.pdp_tab_payments)), selected = state.payments, onSelect = vm::show)
        // Nothing in the list, nothing to filter (owner 2026-12-27)
        if (state.loading || state.rows.isNotEmpty() || state.narrowed) Tools(state, vm)
        val error = state.error
        when {
            state.loading -> LoadingBlock()
            error != null -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = error.text(), onRetry = vm::retry)
            state.rows.isEmpty() -> EmptyState(
                title = stringResource(if (state.narrowed) R.string.pdp_empty_filter else if (state.payments) R.string.pdp_empty_payments else R.string.pdp_empty_unpaid),
                text = "",
            )
            else -> {
                // Over the list: its end loads by itself while scrolling
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    ToneTile(stringResource(if (state.payments) R.string.pdp_payment_count else R.string.pdp_student_count), state.count.toString(), PanelTone.EDUCATION, Modifier.weight(1f))
                    ToneTile(stringResource(if (state.payments) R.string.pdp_payment_total else R.string.pdp_unpaid_total), DuesRules.lira(state.sum), PanelTone.SPORTS, Modifier.weight(1f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                    for (row in state.rows) when (row) {
                        is DuesRow.Unpaid -> UnpaidCard(row.row, canWrite, onOpenCourse, onOpenStudent, onEnter)
                        is DuesRow.Payment -> PaymentCard(row.record, onOpenCourse, onOpenStudent, onOpenPayment)
                    }
                }
                LoadMore(hasMore = state.page + 1 < state.pages, loaded = state.page, state = state.more, onMore = vm::loadMore)
            }
        }
    }
    if (choosing) ChooseCourse(state.enterable, onClose = { choosing = false }) { id ->
        choosing = false
        onEnter(id, null)
    }
}

/** The course filter for both lists, the paid-on range for Ödemeler, each list's own order, and the student's name. */
@Composable
private fun Tools(state: DuesPageState, vm: DuesPageViewModel) {
    val courses = state.courses.orEmpty()
    val filters: @Composable () -> Unit = {
        if (courses.isNotEmpty()) PillDropdown(listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + courses.map { it.id to it.name }, state.course, vm::course)
    }
    if (state.payments) {
        ListTools(
            sorts = DuesRecordSort.entries.map { it to stringResource(it.textRes()) }, sort = state.paymentSort, onSort = vm::sortPayments,
            searchLabel = stringResource(R.string.pdp_search), search = state.search, onType = vm::typing, onSearch = vm::search, narrowed = state.narrowed, onClear = vm::clear,
            active = listOf(state.course != null, state.from.isNotEmpty() || state.to.isNotEmpty()).count { it },
        ) {
            filters()
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                val from = runCatching { LocalDate.parse(state.from) }.getOrNull()
                val to = runCatching { LocalDate.parse(state.to) }.getOrNull()
                Column(Modifier.weight(1f)) { DateField(label = stringResource(R.string.pdp_from), value = state.from, onChange = { vm.dates(it, state.to) }, clearable = true, min = DuesRules.EARLIEST, max = to) }
                Column(Modifier.weight(1f)) { DateField(label = stringResource(R.string.pdp_to), value = state.to, onChange = { vm.dates(state.from, it) }, clearable = true, min = from) }
            }
        }
    } else {
        ListTools(
            sorts = DuesStatusSort.entries.map { it to stringResource(it.textRes()) }, sort = state.unpaidSort, onSort = vm::sortUnpaid,
            searchLabel = stringResource(R.string.pdp_search), search = state.search, onType = vm::typing, onSearch = vm::search, narrowed = state.narrowed, onClear = vm::clear,
        ) { filters() }
    }
}

@Composable
private fun UnpaidCard(r: DuesStatusRow, canWrite: Boolean, onOpenCourse: (String) -> Unit, onOpenStudent: (String) -> Unit, onEnter: (String, String?) -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            NameLink(r.name, Modifier.weight(1f)) { onOpenStudent(r.studentId) }
            // A course paid per lesson says the first unpaid lesson and how many more (as the web)
            val since = r.unpaidSince
            val more = (r.unpaidLessons ?: 1) - 1
            Column(horizontalAlignment = Alignment.End) {
                QuietPill(text = if (since != null) stringResource(R.string.pdp_lesson_of, shortDay(since)) else periodWords(r.billingPeriod, r.currentPeriodStart, end = r.currentPeriodEnd), kind = PillKind.DANGER)
                if (since != null && more > 0) Text(pluralStringResource(R.plurals.pdp_more_lessons, more, more), style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted, modifier = Modifier.padding(end = KursbulSpacing.s2))
            }
        }
        CourseLink(r.courseName) { onOpenCourse(r.courseId) }
        val last = r.lastPaidPeriodStart
        Line(R.string.pdp_last_paid, if (last == null) stringResource(R.string.pdp_never_paid) else periodWords(r.billingPeriod, last))
        val price = r.amount?.let(DuesRules::lira) ?: stringResource(R.string.pdu_no_price)
        val open = r.openAmount
        val lessonCount = r.unpaidLessons ?: 1
        Line(R.string.pdp_price, if (open != null && lessonCount > 1) DuesRules.lira(open) else price, strong = true)
        if (open != null && lessonCount > 1) Text(stringResource(R.string.pdp_price_lessons, lessonCount, price), style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted)
        if (canWrite) SecondaryButton(text = stringResource(R.string.pdp_enter), onClick = { onEnter(r.courseId, r.studentId) }, icon = R.drawable.ic_plus, fill = false, compact = true)
    }
}

/** "06.12.2026", as the web writes the day of a lesson. */
private fun shortDay(iso: String): String = runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)) }.getOrDefault(iso)

@Composable
private fun PaymentCard(r: DuesRecord, onOpenCourse: (String) -> Unit, onOpenStudent: (String) -> Unit, onOpenPayment: (String, String) -> Unit) {
    val colors = KursbulTheme.colors
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            NameLink(r.name, Modifier.weight(1f)) { onOpenStudent(r.studentId) }
            Text(DuesRules.lira(r.amount), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        }
        CourseLink(r.courseName) { onOpenCourse(r.courseId) }
        Text(
            periodWords(r.billingPeriod, r.periodStart, r.periodLabel, r.periodEnd), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.primaryText,
            modifier = Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.pdu_open)) { onOpenPayment(r.courseId, r.id) }.padding(vertical = KursbulSpacing.s1),
        )
        Line(R.string.pdu_paid_on, day(r.paidOn))
        when {
            r.cancelled -> QuietPill(stringResource(R.string.pdu_status_cancelled), PillKind.NEUTRAL)
            r.paidLate == true -> QuietPill(stringResource(R.string.pdp_late), PillKind.WARNING)
            r.paidLate == false -> QuietPill(stringResource(R.string.pdp_on_time), PillKind.SUCCESS)
            else -> Line(R.string.pdp_timing, "–")
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(KursbulTheme.colors.surface, KursbulShapes.card).padding(KursbulSpacing.s4), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) { content() }
}

@Composable
private fun NameLink(name: String, modifier: Modifier, onClick: () -> Unit) {
    Text(
        name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = KursbulSpacing.s1),
    )
}

@Composable
private fun CourseLink(name: String, onClick: () -> Unit) {
    Text(
        name, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = KursbulSpacing.s1),
    )
}

/** "Son ödenen dönem   Kasım 2026": the label grey, the value after it. */
@Composable
private fun Line(label: Int, value: String, strong: Boolean = false) {
    val colors = KursbulTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal), color = colors.ink)
    }
}

/** "Hangi kurs için aidat gireceksiniz?" when the kurum has several paid courses. */
@Composable
private fun ChooseCourse(courses: List<PanelCourse>, onClose: () -> Unit, onPick: (String) -> Unit) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = colors.raised,
        title = { Text(stringResource(R.string.pdp_choose_course), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                for (c in courses) {
                    Text(
                        c.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.primaryText,
                        modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).clickable(role = Role.Button) { onPick(c.id) }.padding(KursbulSpacing.s4),
                    )
                }
            }
        },
        confirmButton = { QuietButton(text = stringResource(R.string.pm_cancel), onClick = onClose) },
    )
}

@StringRes
private fun DuesStatusSort.textRes(): Int = when (this) {
    DuesStatusSort.PAID_UNTIL_ASC -> R.string.pdp_sort_last_asc
    DuesStatusSort.PAID_UNTIL_DESC -> R.string.pdp_sort_last_desc
    DuesStatusSort.NAME_ASC -> R.string.peq_sort_student_asc
    DuesStatusSort.NAME_DESC -> R.string.peq_sort_student_desc
    DuesStatusSort.COURSE_ASC -> R.string.pstu_sort_course_asc
    DuesStatusSort.COURSE_DESC -> R.string.pstu_sort_course_desc
    DuesStatusSort.AMOUNT_ASC -> R.string.pdp_sort_price_asc
    DuesStatusSort.AMOUNT_DESC -> R.string.pdp_sort_price_desc
}

@StringRes
private fun DuesRecordSort.textRes(): Int = when (this) {
    DuesRecordSort.PAID_ON_DESC -> R.string.pdp_sort_paid_desc
    DuesRecordSort.PAID_ON_ASC -> R.string.pdp_sort_paid_asc
    DuesRecordSort.AMOUNT_ASC -> R.string.pdp_sort_amount_asc
    DuesRecordSort.AMOUNT_DESC -> R.string.pdp_sort_amount_desc
    DuesRecordSort.NAME_ASC -> R.string.peq_sort_student_asc
    DuesRecordSort.NAME_DESC -> R.string.peq_sort_student_desc
}
