package com.kursbul.app.feature.panel.dues

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.courses.FieldErrorText
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.profile.SwitchRow
import com.kursbul.app.feature.profile.formatMoment
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.DropdownField
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.WarningBox
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.ProviderCourse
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
 * Course › Aidat (web CourseDuesTab and CourseDuesRecordTab, docs/tabs/panel-dues.md): the period (Önceki / Sonraki for months and
 * years, a day for terms and lessons, none for one-time prices), the summary, the students with no record ("Ödendi", or select and
 * record them together, or several periods of one student), the records of the period (a record opens to be corrected or cancelled; a record is never deleted) and
 * the monthly payment reminder. Kursbul only records.
 */
@Composable
fun ColumnScope.CourseDuesTab(
    providerId: String,
    course: ProviderCourse,
    canWrite: Boolean,
    onOpenTab: (com.kursbul.app.feature.panel.courses.CourseTab) -> Unit,
    onOpenStudent: (String) -> Unit,
    openRecord: String? = null,
) {
    val vm = appViewModel(key = "course-dues-${course.id}-$canWrite-$openRecord") { c, _ ->
        CourseDuesViewModel(providerId, course.id, c.duesStaff, course.billingPeriod, course.priceAmount, canWrite, openRecord)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    state.notice?.let { n ->
        MessageBox(
            kind = if (n == DuesNotice.BULK_NONE) MessageKind.INFO else MessageKind.SUCCESS,
            text = if (n == DuesNotice.BULK_DONE || n == DuesNotice.SEVERAL_DONE) stringResource(n.text, state.bulkCount) else stringResource(n.text),
            onClose = vm::clearNotice,
        )
    }
    val inWindow = state.quick != null || state.several != null || state.open != null
    if (!inWindow) state.error?.let { MessageBox(MessageKind.ERROR, it.text(), onClose = vm::clearError) }
    if (state.skipped.isNotEmpty()) {
        WarningBox {
            Text(stringResource(R.string.pdu_skipped_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            Text(stringResource(R.string.pdu_skipped_intro), style = MaterialTheme.typography.bodySmall, color = colors.ink)
            for (s in state.skipped) {
                Text(
                    "${listOf(s.firstName, s.lastName).joinToString(" ").trim()}: " +
                        stringResource(if (s.reason == "ALREADY_RECORDED") R.string.pdu_skip_already else R.string.pdu_skip_other),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink,
                )
            }
            QuietButton(text = stringResource(R.string.pdu_dismiss), onClick = vm::dismissSkipped)
        }
    }

    ExportSection(key = "dues-${course.id}", name = stringResource(R.string.pxl_file_dues), courseName = course.name) { c -> dues(providerId, course.id, c.from, c.to.ifEmpty { null }) }
    val free = course.free || course.billingPeriod == null || state.view?.courseFree == true
    if (free) {
        InfoBlock(title = stringResource(R.string.pdu_free_title), text = stringResource(R.string.pdu_free_text), more = stringResource(R.string.pdu_free_old)) {
            SecondaryButton(text = stringResource(R.string.pdu_free_link), onClick = { onOpenTab(com.kursbul.app.feature.panel.courses.CourseTab.SCHEDULE) })
        }
    } else {
        if (vm.billing == BillingPeriod.MONTHLY && state.view != null) ReminderSection(state, vm)
        PeriodBar(state, vm)
    }

    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
        else -> {
            val v = state.view ?: return
            if (free) {
                if (v.records.isEmpty()) Text(stringResource(R.string.pdu_free_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            } else {
                Text(
                    stringResource(R.string.pdu_summary, v.recordedCount, DuesRules.lira(v.recordedTotal)),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                )
                if (v.notRecorded.isNotEmpty()) {
                    com.kursbul.app.feature.search.FilterSwitch(stringResource(R.string.pdu_only_missing), state.onlyMissing, vm::showOnlyMissing)
                }
                MissingSection(state, vm, onOpenMembers = { onOpenTab(com.kursbul.app.feature.panel.courses.CourseTab.MEMBERS) })
            }
            if (!state.onlyMissing || v.notRecorded.isEmpty()) RecordedSection(v.records, vm)
        }
    }

    val error = state.error?.text()
    state.quick?.let { QuickDialog(it, state.busy, error, vm) }
    state.several?.let { SeveralDialog(it, state.busy, error, vm) }
    state.open?.let { RecordDialog(it, course.name, state.busy, error, vm, onOpenStudent = { id -> vm.closeRecord(); onOpenStudent(id) }) }
}

private val DuesNotice.text: Int get() = when (this) {
    DuesNotice.RECORDED -> R.string.pdu_recorded
    DuesNotice.BULK_DONE -> R.string.pdu_bulk_done
    DuesNotice.SEVERAL_DONE -> R.string.pdu_several_done
    DuesNotice.BULK_NONE -> R.string.pdu_bulk_none
    DuesNotice.CORRECTED -> R.string.pdu_corrected
    DuesNotice.CANCELLED -> R.string.pdu_cancelled
    DuesNotice.REMINDER_SAVED -> R.string.pdu_reminder_saved
    DuesNotice.REMINDER_REMOVED -> R.string.pdu_reminder_removed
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
private fun PeriodBar(state: CourseDuesState, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    when (DuesRules.picker(vm.billing)) {
        DuesRules.Picker.MONTH, DuesRules.Picker.YEAR -> Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
          Text(
              stringResource(if (vm.billing == BillingPeriod.YEARLY) R.string.pdu_year_start else R.string.pdu_period),
              style = MaterialTheme.typography.labelLarge, color = colors.ink,
          )
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.step(-1) }, enabled = vm.canStep(-1)) {
                Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.pdu_previous), tint = colors.ink)
            }
            MonthFields(state.period.orEmpty(), vm.today.year, vm::pickDay, Modifier.weight(1f))
            IconButton(onClick = { vm.step(1) }, enabled = vm.canStep(1)) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.pdu_next), tint = colors.ink)
            }
          }
          if (state.periodProblem) FieldErrorText(stringResource(R.string.pdu_period_not_allowed))
          if (vm.billing == BillingPeriod.YEARLY) Text(periodWords(vm.billing, state.period), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        }
        DuesRules.Picker.DATE -> if (vm.billing == BillingPeriod.PER_TERM) {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                TermFields(state.period.orEmpty(), state.periodEnd.orEmpty(), vm.today.year, vm::pickTermStart, vm::pickTermEnd)
                if (state.periodProblem) FieldErrorText(stringResource(R.string.pdu_period_not_allowed))
            }
        } else {
            DateField(
                label = stringResource(R.string.pdu_lesson_date),
                value = state.period.orEmpty(),
                onChange = vm::pickDay,
                min = DuesRules.EARLIEST,
                max = DuesRules.latest(vm.today),
                error = if (state.periodProblem) stringResource(R.string.pdu_period_not_allowed) else null,
            )
        }
        DuesRules.Picker.NONE -> Text(stringResource(R.string.pdu_one_time_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun MissingSection(state: CourseDuesState, vm: CourseDuesViewModel, onOpenMembers: () -> Unit) {
    val colors = KursbulTheme.colors
    val rows = state.view?.notRecorded.orEmpty()
    SectionCard(title = stringResource(R.string.pdu_missing_title), accent = colors.typeArt) {
        if (rows.isEmpty()) {
            Text(
                stringResource(if (state.view?.records.isNullOrEmpty()) R.string.pdu_empty_text else R.string.pdu_empty_missing),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            if (state.view?.records.isNullOrEmpty()) SecondaryButton(text = stringResource(R.string.pdu_members_link), onClick = onOpenMembers)
            return@SectionCard
        }
        if (vm.canWrite && rows.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                SecondaryButton(text = stringResource(R.string.pdu_select_all), onClick = { vm.selectAll(true) }, fill = false)
                if (state.selected.isNotEmpty()) QuietButton(text = stringResource(R.string.pdu_select_none), onClick = { vm.selectAll(false) })
            }
        }
        for (r in rows) {
            val price = vm.priceOf(r)
          Column(Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(KursbulSpacing.s2)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (vm.canWrite) {
                    Checkbox(
                        checked = r.studentId in state.selected,
                        onCheckedChange = { vm.toggle(r.studentId) },
                        colors = CheckboxDefaults.colors(checkedColor = colors.primary, uncheckedColor = colors.muted),
                    )
                }
                Column(Modifier.weight(1f).padding(start = KursbulSpacing.s1)) {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
                    val amount = if (price != null) stringResource(R.string.pdu_price, DuesRules.lira(price)) else stringResource(R.string.pdu_no_price)
                    Text(
                        if (price != null && r.personalAmount != null) stringResource(R.string.pdu_personal, amount) else amount,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    if (vm.billing == BillingPeriod.YEARLY && r.periodStart != null) {
                        Text(periodWords(vm.billing, r.periodStart), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                    QuietPill(stringResource(R.string.pdu_not_recorded), PillKind.WARNING)
                    if (r.passive) QuietPill(stringResource(R.string.pdu_passive), PillKind.NEUTRAL)
                }
            }
            if (vm.canWrite) {
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.padding(top = KursbulSpacing.s1)) {
                    SecondaryButton(text = stringResource(R.string.pdu_mark_paid), onClick = { vm.startQuick(r) }, enabled = !state.busy, fill = false, icon = R.drawable.ic_check)
                    if (vm.billing != BillingPeriod.ONE_TIME) QuietButton(text = stringResource(R.string.pdu_several), onClick = { vm.startSeveral(r) }, enabled = !state.busy)
                }
            }
          }
        }
        if (vm.canWrite && state.selected.isNotEmpty()) {
            Text(stringResource(R.string.pdu_selected, state.selected.size), style = MaterialTheme.typography.labelLarge, color = colors.ink)
            DateField(label = stringResource(R.string.pdu_paid_on), value = state.bulkPaidOn, onChange = vm::editBulkPaidOn, min = DuesRules.EARLIEST, max = vm.today, error = state.bulkPaidOnProblem?.let { stringResource(it.text) })
            PrimaryButton(
                text = stringResource(R.string.pdu_bulk_record),
                onClick = vm::saveBulk,
                busy = state.busy,
                enabled = !state.busy,
                icon = R.drawable.ic_check,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RecordedSection(records: List<DuesRecord>, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    if (records.isEmpty()) return
    SectionCard(title = stringResource(R.string.pdu_recorded_title), accent = colors.typeSports) {
        for (r in records) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.field, KursbulShapes.quiet)
                    .clickable(role = Role.Button) { vm.openRecord(r) }
                    .padding(KursbulSpacing.s3),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.ink, modifier = Modifier.weight(1f))
                    Text(DuesRules.lira(r.amount), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pdu_paid_on_day, day(r.paidOn)), style = MaterialTheme.typography.bodySmall, color = colors.muted, modifier = Modifier.weight(1f))
                    if (r.cancelled) QuietPill(stringResource(R.string.pdu_status_cancelled), PillKind.NEUTRAL)
                    else {
                        if (r.differentAmountEntered) QuietPill(stringResource(R.string.pdu_different), PillKind.WARNING)
                        QuietPill(stringResource(R.string.pdu_mark_paid), PillKind.SUCCESS)
                    }
                }
                r.note?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.pdu_row_note, it), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
                if (r.billingPeriod == BillingPeriod.YEARLY || vm.billing == BillingPeriod.PER_TERM || vm.billing == BillingPeriod.PER_SESSION) {
                    Text(periodWords(r.billingPeriod, r.periodStart, r.periodLabel, r.periodEnd), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }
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
private fun FieldsBlock(f: DuesFields, onChange: ((DuesFields) -> DuesFields) -> Unit) {
    KursbulTextField(
        label = stringResource(R.string.pdu_amount),
        value = f.amount,
        onValueChange = { v -> onChange { it.copy(amount = v, amountProblem = null) } },
        error = f.amountProblem?.let { stringResource(it.text) },
        keyboardType = KeyboardType.Decimal,
    )
    DateField(label = stringResource(R.string.pdu_paid_on), value = f.paidOn, onChange = { v -> onChange { it.copy(paidOn = v, paidOnProblem = null) } }, min = DuesRules.EARLIEST, max = DuesRules.today(), error = f.paidOnProblem?.let { stringResource(it.text) })
    KursbulTextField(
        label = stringResource(R.string.pdu_note),
        value = f.note,
        onValueChange = { v -> onChange { it.copy(note = v.take(DuesRules.NOTE_MAX), noteTooLong = false) } },
        error = if (f.noteTooLong) stringResource(R.string.pdu_note_too_long, DuesRules.NOTE_MAX) else null,
        singleLine = false,
    )
}

@Composable
private fun SeveralDialog(m: SeveralRecord, busy: Boolean, error: String?, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    val months = DuesRules.canStep(vm.billing)
    AlertDialog(
        onDismissRequest = vm::cancelSeveral,
        containerColor = colors.raised,
        title = { Text(stringResource(R.string.pdu_several_title, m.student.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                if (error != null) MessageBox(MessageKind.ERROR, error)
                Text(stringResource(R.string.pdu_several_intro), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                if (months) {
                    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                        Text(stringResource(if (vm.billing == BillingPeriod.YEARLY) R.string.pdu_year_start else R.string.pdu_several_first), style = MaterialTheme.typography.labelLarge, color = colors.ink)
                        MonthFields(m.first, vm.today.year, { v -> vm.editSeveral { it.copy(first = v, problem = null) } })
                    }
                    KursbulTextField(
                        label = stringResource(R.string.pdu_several_count),
                        value = m.count,
                        onValueChange = { v -> vm.editSeveral { it.copy(count = v.filter(Char::isDigit).take(2)) } },
                        keyboardType = KeyboardType.Number,
                    )
                    SecondaryButton(text = stringResource(R.string.pdu_several_run), onClick = vm::addRun, icon = R.drawable.ic_plus)
                } else if (vm.billing == BillingPeriod.PER_TERM) {
                    TermFields(m.first, m.end, vm.today.year, vm::pickSeveralStart, vm::pickSeveralEnd)
                } else {
                    DateField(
                        label = stringResource(R.string.pdu_several_day), value = m.day, onChange = { v -> vm.editSeveral { it.copy(day = v, problem = null) } },
                        min = DuesRules.EARLIEST, max = DuesRules.latest(vm.today),
                    )
                }
                SecondaryButton(text = stringResource(R.string.pdu_several_one), onClick = if (vm.billing == BillingPeriod.PER_TERM) vm::addTerm else vm::addOne, icon = R.drawable.ic_plus)
                m.problem?.let {
                    FieldErrorText(
                        when (it) {
                            SeveralProblem.FULL -> stringResource(R.string.pdu_several_full, DuesRules.MAX_PERIODS)
                            SeveralProblem.NOT_ALLOWED -> stringResource(R.string.pdu_period_not_allowed)
                            SeveralProblem.NEED_ONE -> stringResource(R.string.pdu_several_need_one)
                        },
                    )
                }
                Text(stringResource(R.string.pdu_several_periods), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                if (m.periods.isEmpty()) Text(stringResource(R.string.pdu_several_none), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                for (p in m.periods) {
                    Column(Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(start = KursbulSpacing.s3)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(periodWords(vm.billing, p, end = m.ends[p]), style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                            QuietButton(text = stringResource(R.string.pdu_several_remove), onClick = { vm.removePeriod(p) }, icon = R.drawable.ic_x_circle)
                        }
                    }
                }
                Text(stringResource(R.string.pdu_several_amount_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                FieldsBlock(m.fields, vm::editSeveralFields)
            }
        },
        confirmButton = {
            DialogButtons(
                cancelText = stringResource(R.string.pm_cancel),
                onCancel = vm::cancelSeveral,
                cancelEnabled = !busy,
                confirm = { b -> PrimaryButton(text = stringResource(R.string.pdu_save), onClick = vm::saveSeveral, busy = busy, enabled = !busy, icon = R.drawable.ic_check, modifier = b) },
            )
        },
    )
}

@Composable
private fun QuickDialog(q: QuickRecord, busy: Boolean, error: String?, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = vm::cancelQuick,
        containerColor = colors.raised,
        title = { Text(stringResource(R.string.pdu_quick_title, q.student.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                if (error != null) MessageBox(MessageKind.ERROR, error)
                if (q.prefill == null) Text(stringResource(R.string.pdu_quick_no_price), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                FieldsBlock(q.fields, vm::editQuick)
                val typed = (DuesRules.parseAmount(q.fields.amount) as? DuesRules.Result.Ok)?.value
                if (typed != null && q.prefill != null && typed != q.prefill) {
                    Text(stringResource(R.string.pdu_different_note), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }
        },
        confirmButton = {
            DialogButtons(
                cancelText = stringResource(R.string.pm_cancel),
                onCancel = vm::cancelQuick,
                cancelEnabled = !busy,
                confirm = { m -> PrimaryButton(text = stringResource(R.string.pdu_save), onClick = vm::saveQuick, busy = busy, enabled = !busy, icon = R.drawable.ic_check, modifier = m) },
            )
        },
    )
}

@Composable
private fun RecordDialog(o: OpenRecord, courseName: String, busy: Boolean, error: String?, vm: CourseDuesViewModel, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val r = o.record
    AlertDialog(
        onDismissRequest = vm::closeRecord,
        containerColor = colors.raised,
        title = { Text(stringResource(if (o.correcting != null) R.string.pdu_correct_title else if (o.cancelling) R.string.pdu_cancel_title else R.string.pdu_record_title)) },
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
                        QuietPill(stringResource(if (r.cancelled) R.string.pdu_status_cancelled else R.string.pdu_mark_paid), if (r.cancelled) PillKind.NEUTRAL else PillKind.SUCCESS)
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
                else -> Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    if (vm.canWrite && !r.cancelled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                            DangerButton(text = stringResource(R.string.pdu_cancel_button), onClick = vm::startCancel, icon = R.drawable.ic_x_circle, soft = true, wide = false)
                            SecondaryButton(text = stringResource(R.string.pdu_correct), onClick = vm::startCorrect, icon = R.drawable.ic_pencil, fill = false)
                        }
                    }
                    QuietButton(text = stringResource(R.string.pdu_close), onClick = vm::closeRecord)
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
