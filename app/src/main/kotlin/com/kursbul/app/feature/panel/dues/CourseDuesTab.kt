package com.kursbul.app.feature.panel.dues

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.panel.courses.CourseTab
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.FieldErrorText
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.excel.anyPayment
import com.kursbul.app.feature.panel.excel.rememberHasData
import com.kursbul.app.feature.profile.SwitchRow
import com.kursbul.app.feature.profile.formatMoment
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.DropdownField
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.DuesStudent
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.ProviderCourse
import com.kursbul.core.panel.DuesEntry
import com.kursbul.core.panel.DuesRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TR = Locale.forLanguageTag("tr")
internal fun day(iso: String?): String = iso?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("d MMMM yyyy", TR)) }.getOrDefault(it) }.orEmpty()
private fun month(iso: String): String = runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("LLLL yyyy", TR)).replaceFirstChar { it.titlecase(TR) } }.getOrDefault(iso)

@Composable
internal fun periodWords(b: BillingPeriod?, start: String?, label: String? = null, end: String? = null): String = when {
    b == BillingPeriod.ONE_TIME || start == null -> stringResource(R.string.pdu_one_time)
    b == BillingPeriod.MONTHLY -> month(start)
    b == BillingPeriod.YEARLY -> "${month(start)} – ${month(LocalDate.parse(start).plusMonths(11).toString())}"
    b == BillingPeriod.PER_TERM && !label.isNullOrBlank() -> "${label.trim()} (${termWords(start, end)})"
    b == BillingPeriod.PER_TERM -> termWords(start, end)
    else -> day(start)
}

/** "Mart – Mayıs 2026", "Eylül 2026 – Ocak 2027"; an old term without an end is only its first day. */
internal fun termWords(start: String, end: String?): String {
    if (end == null || end == start) return day(start)
    if (!DuesRules.wholeMonths(start, end)) return "${day(start)} – ${day(end)}"
    val from = month(start)
    val to = month(end)
    return when {
        from == to -> from
        start.take(4) == end.take(4) -> "${from.substringBeforeLast(' ')} – $to"
        else -> "$from – $to"
    }
}

/**
 * Course › Aidat (web CourseDuesTab, docs/tabs/panel-dues.md): one card per student with their own periods, six at a time with arrows to the
 * others. Tick what was paid, change the amount or the day, add a note, and one Kaydet at the bottom saves everything ([saveBar]). A term
 * course first picks its months, a lesson course the day. A paid period opens its payment to be corrected or cancelled; it is never deleted.
 * A free course only lists its old payments. Kursbul only keeps the list.
 */
@Composable
fun ColumnScope.CourseDuesTab(
    providerId: String,
    course: ProviderCourse,
    canWrite: Boolean,
    onOpenTab: (CourseTab) -> Unit,
    onOpenStudent: (String) -> Unit,
    saveBar: MutableState<(@Composable () -> Unit)?>,
    openRecord: String? = null,
    wanted: String? = null,
) {
    val vm = appViewModel(key = "course-dues-${course.id}-$canWrite-$openRecord-$wanted") { c, _ ->
        CourseDuesViewModel(providerId, course.id, c.duesStaff, course.billingPeriod, canWrite, openRecord, wanted)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    DisposableEffect(vm) {
        saveBar.value = { SaveBar(vm) }
        onDispose { saveBar.value = null }
    }

    Messages(state, vm)
    // The list is read again after every save
    val hasPayments = rememberHasData("dues-${course.id}", refresh = state.view) { anyPayment(providerId, course.id) }
    ExportSection(key = "dues-${course.id}", name = stringResource(R.string.pxl_file_dues), courseName = course.name, hasData = hasPayments) { c -> dues(providerId, course.id, c.from, c.to.ifEmpty { null }) }
    val free = course.free || course.billingPeriod == null || state.view?.courseFree == true
    if (free) {
        InfoBlock(title = stringResource(R.string.pdu_free_title), text = stringResource(R.string.pdu_free_text), more = stringResource(R.string.pdu_free_old)) {
            SecondaryButton(text = stringResource(R.string.pdu_free_link), onClick = { onOpenTab(CourseTab.SCHEDULE) })
        }
    } else {
        if (vm.billing == BillingPeriod.MONTHLY && state.view != null) ReminderSection(state, vm)
        if (vm.billing == BillingPeriod.ONE_TIME && state.view != null) WindowSection(state, vm)
        // Without a student there is nothing to pay for, so no day or months either; a chosen day can be changed back (owner 2026-12-27)
        if (state.students.isNotEmpty() || state.periodPicked) PeriodPicker(state, vm)
    }

    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
        free -> OldPayments(state.old, vm)
        state.students.isEmpty() -> EmptyState(
            title = stringResource(R.string.pdu_empty_title),
            text = stringResource(R.string.pdu_empty_text),
            actionText = stringResource(R.string.pdu_members_link),
            onAction = { onOpenTab(CourseTab.MEMBERS) },
        )
        else -> Students(state, vm, onOpenStudent)
    }

    state.open?.let { RecordDialog(it, course.name, state.busy, state.error?.text(), vm, onOpenStudent = { id -> vm.closeRecord(); onOpenStudent(id) }) }
}

@Composable
private fun Messages(state: CourseDuesState, vm: CourseDuesViewModel) {
    state.notice?.let { n ->
        val text = when (n) {
            DuesNotice.SAVED -> stringResource(R.string.pdu_saved, state.savedStudents, state.savedPeriods)
            DuesNotice.CORRECTED -> stringResource(R.string.pdu_corrected)
            DuesNotice.CANCELLED -> stringResource(R.string.pdu_cancelled)
            DuesNotice.REMINDER_SAVED -> stringResource(R.string.pdu_reminder_saved)
            DuesNotice.REMINDER_REMOVED -> stringResource(R.string.pdu_reminder_removed)
            DuesNotice.WINDOW_SAVED -> stringResource(R.string.pdu_window_saved)
            DuesNotice.WINDOW_REMOVED -> stringResource(R.string.pdu_window_removed)
        }
        MessageBox(MessageKind.SUCCESS, text, onClose = vm::clearNotice)
    }
    val error = state.error
    val problem = when {
        state.open != null -> null
        error != null -> error.text()
        state.fixFirst -> stringResource(R.string.pdu_fix_first)
        state.refused > 0 -> stringResource(R.string.pdu_some_failed, state.refused)
        else -> null
    }
    if (problem != null) MessageBox(MessageKind.ERROR, problem, onClose = vm::clearError)
}

@Composable
private fun PeriodPicker(state: CourseDuesState, vm: CourseDuesViewModel) {
    when (vm.billing) {
        BillingPeriod.PER_TERM -> {
            TermFields(state.period.orEmpty(), state.periodEnd.orEmpty(), vm.today.year, vm::pickTermStart, vm::pickTermEnd)
            if (state.periodProblem) FieldErrorText(stringResource(R.string.pdu_period_not_allowed))
        }
        BillingPeriod.PER_SESSION -> DateField(
            label = stringResource(R.string.pdu_lesson_date),
            value = state.period.orEmpty(),
            onChange = vm::pickDay,
            min = DuesRules.EARLIEST,
            max = DuesRules.latest(vm.today),
            error = if (state.periodProblem) stringResource(R.string.pdu_period_not_allowed) else null,
        )
        else -> Unit
    }
}

@Composable
private fun ColumnScope.Students(state: CourseDuesState, vm: CourseDuesViewModel, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    if (vm.canWrite) Text(stringResource(R.string.pdu_intro), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
    Text(
        stringResource(R.string.pdu_status, state.status.first, state.status.second),
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colors.ink,
    )
    ListTools(
        sorts = listOf(false to stringResource(R.string.sort_name_asc), true to stringResource(R.string.sort_name_desc)),
        sort = state.nameDesc,
        onSort = vm::sort,
        searchLabel = stringResource(R.string.pstu_search),
        search = state.search,
        onType = vm::search,
        onSearch = {},
        narrowed = state.narrowed,
        onClear = vm::clearFilters,
    ) {
        PillDropdown(
            options = listOf(false to stringResource(R.string.pdu_all_students), true to stringResource(R.string.pdu_only_unpaid)),
            selected = state.onlyUnpaid,
            onSelect = vm::showOnlyUnpaid,
        )
    }
    if (state.groups.size > 1) Arrows(state, vm)
    if (state.earlierUnpaid > 0) Text(stringResource(R.string.pdu_earlier_unpaid, state.earlierUnpaid), style = MaterialTheme.typography.bodySmall, color = colors.error)
    if (vm.canWrite && state.selectable.isNotEmpty()) CheckRow(text = stringResource(R.string.pdu_select_all), checked = state.allPicked, onChange = vm::selectAll, enabled = !state.busy)
    if (state.rows.isEmpty()) Text(stringResource(R.string.pdu_empty_filter), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        for (s in state.rows) key(s.studentId) { StudentCard(s, state, vm, onOpenStudent) }
    }
    LoadMore(hasMore = state.shown < state.matching.size, loaded = state.shown, state = MoreState.IDLE, onMore = vm::showMore)
}

/** "‹ Temmuz 2026 – Aralık 2026 ›": the periods on screen. */
@Composable
private fun Arrows(state: CourseDuesState, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val back = state.group > 0
        val on = state.group < state.groups.size - 1
        IconButton(onClick = { vm.moveGroup(-1) }, enabled = back) {
            Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.pdu_earlier), tint = if (back) colors.ink else colors.faint)
        }
        val ends = listOfNotNull(state.columns.firstOrNull(), state.columns.lastOrNull()).distinct()
        Text(
            ends.map { columnWords(it, state) }.joinToString(" – "),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { vm.moveGroup(1) }, enabled = on) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.pdu_later), tint = if (on) colors.ink else colors.faint)
        }
    }
}

/** The name of a column; a year is only its number, because everyone's twelve months start on another day. */
@Composable
private fun columnWords(key: String, state: CourseDuesState): String {
    if (state.billing == BillingPeriod.YEARLY) return key
    val end = state.students.firstNotNullOfOrNull { s -> s.periods.find { it.start == key }?.end }
    return periodWords(state.billing, key.takeIf { it != "once" }, end = end)
}

@Composable
private fun StudentCard(s: DuesStudent, state: CourseDuesState, vm: CourseDuesViewModel, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val draft = state.drafts[s.studentId]
    // The student somebody came for stands first and softly blue
    val surface = if (s.studentId == state.wanted) colors.primarySoft.compositeOver(colors.surface) else colors.surface
    Column(Modifier.fillMaxWidth().background(surface, KursbulShapes.card).padding(KursbulSpacing.s4), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Text(
                s.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.primaryText,
                modifier = Modifier.weight(1f).clickable(role = Role.Button) { onOpenStudent(s.studentId) },
            )
            if (s.passive) QuietPill(stringResource(R.string.pdu_passive), PillKind.NEUTRAL)
        }
        val price = s.amount?.let { stringResource(R.string.pdu_price, DuesRules.lira(it)) } ?: stringResource(R.string.pdu_no_price)
        Text(if (s.personalAmount != null) stringResource(R.string.pdu_personal, price) else price, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        // Months stand two in a row; a year, a term and a one-time price have longer words
        val across = if (state.billing == BillingPeriod.MONTHLY || state.billing == BillingPeriod.PER_SESSION) 2 else 1
        for (line in state.columns.chunked(across)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                for (column in line) PeriodCell(s, column, draft, state, vm, Modifier.weight(1f).fillMaxHeight())
                if (line.size < across) Spacer(Modifier.weight(1f))
            }
        }
        if (draft != null) {
            val many = draft.periods.size > 1
            FieldsBlock(draft.fields, { change -> vm.editDraft(s.studentId, change) }, amountLabel = if (many) R.string.pdu_amount_each else R.string.pdu_amount, noteLabel = if (many) R.string.pdu_note_each else R.string.pdu_note)
            if (draft.tooMany) FieldErrorText(stringResource(R.string.pdu_too_many, DuesRules.MAX_PERIODS))
            draft.error?.let { FieldErrorText(it.text()) }
        }
    }
}

/** One period of one student: paid opens the payment, unpaid or still ahead is ticked, "–" when the student was not in the course. */
@Composable
private fun PeriodCell(s: DuesStudent, column: String, draft: DuesDraft?, state: CourseDuesState, vm: CourseDuesViewModel, modifier: Modifier) {
    val colors = KursbulTheme.colors
    val p = s.periods.find { DuesEntry.columnKey(state.billing, it) == column }
    val key = p?.let(DuesEntry::key)
    val picked = key != null && key in draft?.periods.orEmpty()
    val paid = p?.paid
    val canTick = p != null && paid == null && vm.canWrite
    val action = when {
        paid != null -> Modifier.clickable(role = Role.Button) { vm.openPayment(paid.duesId) }
        canTick && key != null -> Modifier.toggleable(value = picked, enabled = !state.busy, role = Role.Checkbox) { vm.toggle(s, key) }
        else -> Modifier.semantics(mergeDescendants = true) {}
    }
    Row(
        modifier.background(if (picked) colors.primarySoft else colors.field, KursbulShapes.quiet).then(action).heightIn(min = KursbulSpacing.target).padding(KursbulSpacing.s2),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        if (canTick) Checkbox(checked = picked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = colors.primary, uncheckedColor = colors.control, checkmarkColor = colors.onPrimary))
        Column(Modifier.weight(1f)) {
            Text(
                if (p == null) columnWords(column, state) else periodWords(state.billing, p.start, paid?.periodLabel, p.end),
                style = MaterialTheme.typography.bodySmall, color = colors.ink,
            )
            val (word, tone) = when {
                p == null -> R.string.pdu_no_period to colors.muted
                paid != null -> R.string.pdu_paid to colors.success
                picked -> R.string.pdu_picked to colors.primaryText
                DuesEntry.isFuture(p, state.today) -> R.string.pdu_coming to colors.muted
                else -> R.string.pdu_unpaid to colors.error
            }
            Text(stringResource(word), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = tone)
        }
        if (paid != null) Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.pdu_open), tint = colors.muted)
    }
}

/** What is ticked, its sum, Kaydet and Vazgeç; stays at the foot of the page while something is ticked. */
@Composable
private fun SaveBar(vm: CourseDuesViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.drafts.isEmpty()) return
    val colors = KursbulTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.raised).padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Text(
            stringResource(R.string.pdu_selected, state.drafts.size, state.draftPeriods, DuesRules.lira(state.draftTotal)),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            QuietButton(text = stringResource(R.string.pm_cancel), onClick = vm::dropDrafts, enabled = !state.busy)
            PrimaryButton(text = stringResource(R.string.pdu_save), onClick = vm::save, busy = state.busy, enabled = !state.busy, icon = R.drawable.ic_check, modifier = Modifier.weight(1f))
        }
    }
}

/** The old payments of a course that became free; each opens. */
@Composable
private fun OldPayments(records: List<DuesRecord>, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    if (records.isEmpty()) {
        Text(stringResource(R.string.pdu_free_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        for (r in records) {
            Column(
                Modifier.fillMaxWidth().background(colors.surface, KursbulShapes.card).clickable(role = Role.Button) { vm.openPayment(r.id) }.padding(KursbulSpacing.s4),
                verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.primaryText, modifier = Modifier.weight(1f))
                    Text(DuesRules.lira(r.amount), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                }
                Text(periodWords(r.billingPeriod, r.periodStart, r.periodLabel, r.periodEnd), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                Text(stringResource(R.string.pdu_paid_on_day, day(r.paidOn)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                if (r.cancelled) QuietPill(stringResource(R.string.pdu_status_cancelled), PillKind.NEUTRAL)
            }
        }
    }
}

/** Ödeme tarihleri of a one-time price: the switch opens the two days, off takes them away at once. */
@Composable
private fun WindowSection(state: CourseDuesState, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    val w = state.view?.paymentWindow
    SectionCard(title = stringResource(R.string.pdu_window_title), accent = colors.typeMusic) {
        val on = w?.enabled == true || state.windowOpen
        SwitchRow(label = stringResource(R.string.pdu_window_title), checked = on, enabled = vm.canWrite && !state.busy, onChange = vm::toggleWindow)
        if (w?.enabled == true) Text("${day(w.startDate)} – ${day(w.endDate)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
        if (vm.canWrite && on) {
            DateField(
                label = stringResource(R.string.pdu_window_start), value = state.windowStart, onChange = { vm.editWindow(start = it) }, invalid = state.windowMissing,
                min = DuesRules.EARLIEST, max = DuesRules.latest(vm.today),
            )
            DateField(
                label = stringResource(R.string.pdu_window_end), value = state.windowEnd, onChange = { vm.editWindow(end = it) }, invalid = state.windowMissing,
                min = runCatching { LocalDate.parse(state.windowStart) }.getOrDefault(DuesRules.EARLIEST), max = DuesRules.latest(vm.today),
            )
            if (state.windowMissing) FieldErrorText(stringResource(R.string.pdu_window_required))
            PrimaryButton(text = stringResource(R.string.pdu_save), onClick = vm::saveWindow, busy = state.busy, enabled = !state.busy, icon = R.drawable.ic_check)
        }
        Text(stringResource(R.string.pdu_window_help), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

/** A blue note with a title, a line or two and an action (web `.alert.info`). */
@Composable
private fun InfoBlock(title: String, text: String, more: String, action: @Composable () -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        Modifier.fillMaxWidth().background(colors.primarySoft.compositeOver(colors.surface), KursbulShapes.card).padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        Text(more, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        action()
    }
}

/** Month and year as two lists (web MonthSelect), "yyyy-MM-01" in and out. */
@Composable
private fun MonthFields(value: String, thisYear: Int, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val d = runCatching { LocalDate.parse(value) }.getOrNull() ?: return
    val months = (1..12).map { it to LocalDate.of(2000, it, 1).format(DateTimeFormatter.ofPattern("LLLL", TR)).replaceFirstChar { c -> c.titlecase(TR) } }
    val years = (thisYear + 2 downTo DuesRules.EARLIEST.year).map { it to it.toString() }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        DropdownField(placeholder = "", options = months, selected = d.monthValue, onSelect = { onChange(d.withMonth(it).withDayOfMonth(1).toString()) }, modifier = Modifier.weight(1.2f))
        DropdownField(placeholder = "", options = years, selected = d.year, onSelect = { onChange(d.withYear(it).withDayOfMonth(1).toString()) }, modifier = Modifier.weight(1f))
    }
}

/** The first and the last month of a term. */
@Composable
private fun TermFields(start: String, end: String, thisYear: Int, onStart: (String) -> Unit, onEnd: (String) -> Unit) {
    val colors = KursbulTheme.colors
    for ((label, value, pick) in listOf(Triple(R.string.pdu_term_start, start, onStart), Triple(R.string.pdu_term_end, end, onEnd))) {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = colors.ink)
            MonthFields(value, thisYear, pick)
        }
    }
}

@Composable
private fun ReminderSection(state: CourseDuesState, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    val r = state.view?.reminder
    val days = (1..31).map { it to it.toString() }
    SectionCard(title = stringResource(R.string.pdu_reminder_title), accent = colors.typeMusic) {
        val from = r?.startDay
        val to = r?.endDay
        val on = r?.enabled == true || state.reminderOpen
        SwitchRow(label = stringResource(R.string.pdu_reminder_title), checked = on, enabled = vm.canWrite && !state.busy, onChange = vm::toggleReminder)
        if (r?.enabled == true && from != null && to != null) {
            Text(stringResource(R.string.pdu_reminder_summary, from, to), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
        }
        if (vm.canWrite && on) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Text(stringResource(R.string.pdu_every_month), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                PillDropdown(options = days, selected = state.reminderStart, onSelect = { vm.editReminder(start = it) })
                Text("–", color = colors.ink)
                PillDropdown(options = days, selected = state.reminderEnd, onSelect = { vm.editReminder(end = it) })
                Text(stringResource(R.string.pdu_between), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            }
            if (state.reminderOrder) {
                Text(stringResource(R.string.pdu_reminder_order), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = colors.error)
            }
            PrimaryButton(text = stringResource(R.string.pdu_save), onClick = vm::saveReminder, busy = state.busy, enabled = !state.busy, icon = R.drawable.ic_check)
        }
        Text(stringResource(R.string.pdu_reminder_help), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun FieldsBlock(f: DuesFields, onChange: ((DuesFields) -> DuesFields) -> Unit, amountLabel: Int = R.string.pdu_amount, noteLabel: Int = R.string.pdu_note) {
    KursbulTextField(
        label = stringResource(amountLabel),
        value = f.amount,
        onValueChange = { v -> onChange { it.copy(amount = v, amountProblem = null) } },
        error = f.amountProblem?.let { stringResource(it.text) },
        keyboardType = KeyboardType.Decimal,
    )
    DateField(label = stringResource(R.string.pdu_paid_on), value = f.paidOn, onChange = { v -> onChange { it.copy(paidOn = v, paidOnProblem = null) } }, min = DuesRules.EARLIEST, max = DuesRules.today(), error = f.paidOnProblem?.let { stringResource(it.text) })
    KursbulTextField(
        label = stringResource(noteLabel),
        value = f.note,
        onValueChange = { v -> onChange { it.copy(note = v.take(DuesRules.NOTE_MAX), noteTooLong = false) } },
        error = if (f.noteTooLong) stringResource(R.string.pdu_note_too_long, DuesRules.NOTE_MAX) else null,
        singleLine = false,
    )
}

@Composable
private fun RecordDialog(o: OpenRecord, courseName: String, busy: Boolean, error: String?, vm: CourseDuesViewModel, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val r = o.record
    AlertDialog(
        onDismissRequest = vm::closeRecord,
        containerColor = colors.raised,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (o.correcting != null) R.string.pdu_correct_title else if (o.cancelling) R.string.pdu_cancel_title else R.string.pdu_record_title),
                    modifier = Modifier.weight(1f),
                )
                // Looking at a payment: the cross closes it (owner 2026-12-29). While correcting or cancelling, Vazgeç goes back.
                if (o.correcting == null && !o.cancelling) {
                    IconButton(onClick = vm::closeRecord, modifier = Modifier.offset(x = KursbulSpacing.s3)) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.action_close), tint = colors.muted)
                    }
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                if (error != null) MessageBox(MessageKind.ERROR, error)
                Text(
                    r.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primaryText,
                    modifier = Modifier.clickable(role = Role.Button) { onOpenStudent(r.studentId) },
                )
                Text(r.courseName.ifBlank { courseName }, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                Text(periodWords(r.billingPeriod, r.periodStart, r.periodLabel, r.periodEnd), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                when {
                    o.correcting != null -> FieldsBlock(o.correcting, vm::editCorrect)
                    o.cancelling -> {
                        Text(stringResource(R.string.pdu_cancel_intro), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        KursbulTextField(
                            label = stringResource(R.string.pdu_reason),
                            value = o.reason,
                            onValueChange = vm::editReason,
                            error = if (o.reasonMissing) stringResource(R.string.pdu_reason_required) else null,
                            hint = stringResource(R.string.pdu_reason_hint),
                            singleLine = false,
                        )
                    }
                    else -> {
                        QuietPill(stringResource(if (r.cancelled) R.string.pdu_status_cancelled else R.string.pdu_paid), if (r.cancelled) PillKind.NEUTRAL else PillKind.SUCCESS)
                        Fact(R.string.pdu_amount, DuesRules.lira(r.amount))
                        val was = r.prefillAmount
                        if (r.differentAmountEntered && was != null) {
                            Text(stringResource(R.string.pdu_prefill_was, DuesRules.lira(was)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        }
                        Fact(R.string.pdu_paid_on, day(r.paidOn))
                        Fact(R.string.pdu_note, r.note?.takeIf { it.isNotBlank() } ?: stringResource(R.string.pdu_no_note))
                        Fact(R.string.pdu_recorded_by, who(r.recordedByName, r.createdAt))
                        if (r.updatedByName != null && r.updatedAt != r.createdAt) Fact(R.string.pdu_updated_by, who(r.updatedByName, r.updatedAt))
                        if (r.cancelled) {
                            Fact(R.string.pdu_cancel_reason, r.cancelReason.orEmpty())
                            Fact(R.string.pdu_cancelled_by, who(r.cancelledByName, r.cancelledAt))
                            Text(stringResource(R.string.pdu_cancelled_note), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                o.correcting != null -> DialogButtons(
                    cancelText = stringResource(R.string.pm_cancel),
                    onCancel = vm::stopEditing,
                    cancelEnabled = !busy,
                    confirm = { m -> PrimaryButton(text = stringResource(R.string.pdu_correct), onClick = vm::saveCorrect, busy = busy, enabled = !busy, modifier = m) },
                )
                o.cancelling -> DialogButtons(
                    cancelText = stringResource(R.string.pm_cancel),
                    onCancel = vm::stopEditing,
                    cancelEnabled = !busy,
                    confirm = { m -> DangerButton(text = stringResource(R.string.pdu_cancel_button), onClick = vm::confirmCancel, enabled = !busy, modifier = m) },
                )
                vm.canWrite && !r.cancelled -> Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    DangerButton(text = stringResource(R.string.pdu_cancel_button), onClick = vm::startCancel, icon = R.drawable.ic_x_circle, soft = true, wide = false)
                    SecondaryButton(text = stringResource(R.string.pdu_correct), onClick = vm::startCorrect, icon = R.drawable.ic_pencil, fill = false)
                }
            }
        },
    )
}

/** "Ayşe Yılmaz, 26 Ara 2026 14:30"; an account that is gone says so. */
@Composable
private fun who(name: String?, at: java.time.Instant?): String =
    listOfNotNull(
        name ?: stringResource(R.string.pdu_deleted_account),
        formatMoment(at, com.kursbul.app.feature.search.currentLocale(), java.time.ZoneId.of("Europe/Istanbul")),
    ).joinToString(", ")

@Composable
private fun Fact(label: Int, value: String) {
    val colors = KursbulTheme.colors
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = colors.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
    }
}

private val DuesRules.AmountProblem.text: Int get() = when (this) {
    DuesRules.AmountProblem.EMPTY -> R.string.pdu_amount_empty
    DuesRules.AmountProblem.INVALID -> R.string.pdu_amount_invalid
    DuesRules.AmountProblem.RANGE -> R.string.pdu_amount_range
}
private val DuesRules.PaidOnProblem.text: Int get() = when (this) {
    DuesRules.PaidOnProblem.REQUIRED -> R.string.pdu_paid_on_required
    DuesRules.PaidOnProblem.INVALID -> R.string.pdu_paid_on_invalid
    DuesRules.PaidOnProblem.FUTURE -> R.string.pdu_paid_on_future
    DuesRules.PaidOnProblem.PAST -> R.string.pdu_paid_on_past
}
