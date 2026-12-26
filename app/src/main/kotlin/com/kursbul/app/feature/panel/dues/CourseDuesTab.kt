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
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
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
import com.kursbul.app.ui.components.StatusPill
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
internal fun periodWords(b: BillingPeriod?, start: String?, label: String? = null): String = when {
    b == BillingPeriod.ONE_TIME || start == null -> stringResource(R.string.pdu_one_time)
    b == BillingPeriod.MONTHLY -> month(start)
    b == BillingPeriod.YEARLY -> "${month(start)} – ${month(LocalDate.parse(start).plusMonths(11).toString())}"
    b == BillingPeriod.PER_TERM && !label.isNullOrBlank() -> "${label.trim()} (${day(start)})"
    else -> day(start)
}

/**
 * Course › Aidat (web CourseDuesTab and CourseDuesRecordTab, docs/tabs/panel-dues.md): the period (Önceki / Sonraki for months and
 * years, a day for terms and lessons, none for one-time prices), the summary, the students with no record ("Ödendi", or select and
 * record them together), the records of the period (a record opens to be corrected or cancelled; a record is never deleted) and
 * the monthly payment reminder. Kursbul only records. Several periods at once and the Excel file stay on the web.
 */
@Composable
fun ColumnScope.CourseDuesTab(providerId: String, course: ProviderCourse, canWrite: Boolean) {
    val vm = appViewModel(key = "course-dues-${course.id}-$canWrite") { c, _ ->
        CourseDuesViewModel(providerId, course.id, c.duesStaff, course.billingPeriod, course.priceAmount, canWrite)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    state.notice?.let { n ->
        val ok = n in setOf(DuesNotice.RECORDED, DuesNotice.BULK_DONE, DuesNotice.CORRECTED, DuesNotice.CANCELLED, DuesNotice.REMINDER_SAVED, DuesNotice.REMINDER_REMOVED)
        MessageBox(
            kind = if (ok) MessageKind.SUCCESS else if (n == DuesNotice.BULK_NONE) MessageKind.INFO else MessageKind.ERROR,
            text = if (n == DuesNotice.BULK_DONE) stringResource(R.string.pdu_bulk_done, state.bulkCount) else stringResource(n.text),
        )
    }
    if (state.skipped.isNotEmpty()) {
        SectionCard(title = stringResource(R.string.pdu_skipped_title), accent = colors.typeArt) {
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
    PeriodBar(state, vm)

    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = "", onRetry = vm::retry)
        else -> {
            val v = state.view ?: return
            if (v.courseFree) {
                SectionCard(title = stringResource(R.string.pdu_free_title), accent = colors.typeEducation) {
                    Text(stringResource(R.string.pdu_free_text), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                }
            } else {
                Text(
                    stringResource(R.string.pdu_summary, v.recordedCount, DuesRules.lira(v.recordedTotal)),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                )
                MissingSection(state, vm)
            }
            RecordedSection(v.records, vm)
            if (vm.billing == BillingPeriod.MONTHLY && !v.courseFree) ReminderSection(state, vm)
        }
    }

    state.quick?.let { QuickDialog(it, state.busy, vm) }
    state.open?.let { RecordDialog(it, state.busy, vm) }
}

private val DuesNotice.text: Int get() = when (this) {
    DuesNotice.RECORDED -> R.string.pdu_recorded
    DuesNotice.BULK_DONE, DuesNotice.BULK_NONE -> R.string.pdu_bulk_none
    DuesNotice.CORRECTED -> R.string.pdu_corrected
    DuesNotice.CANCELLED -> R.string.pdu_cancelled
    DuesNotice.REMINDER_SAVED -> R.string.pdu_reminder_saved
    DuesNotice.REMINDER_REMOVED -> R.string.pdu_reminder_removed
    DuesNotice.FAILED -> R.string.pdu_failed
    DuesNotice.ALREADY -> R.string.pdu_already
    DuesNotice.NOT_ENROLLED -> R.string.pdu_not_enrolled
    DuesNotice.STALE -> R.string.pdu_stale
    DuesNotice.PLAN -> R.string.pdu_plan
}

@Composable
private fun PeriodBar(state: CourseDuesState, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    when (DuesRules.picker(vm.billing)) {
        DuesRules.Picker.MONTH, DuesRules.Picker.YEAR -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.pdu_period), style = MaterialTheme.typography.labelMedium, color = colors.muted)
                Text(periodWords(vm.billing, state.period), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            }
            IconButton(onClick = { vm.step(-1) }, enabled = vm.canStep(-1)) {
                Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.pdu_previous), tint = colors.ink)
            }
            IconButton(onClick = { vm.step(1) }, enabled = vm.canStep(1)) {
                Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.pdu_next), tint = colors.ink)
            }
        }
        DuesRules.Picker.DATE -> DateField(
            label = stringResource(if (vm.billing == BillingPeriod.PER_TERM) R.string.pdu_term_date else R.string.pdu_lesson_date),
            value = state.period.orEmpty(),
            onChange = vm::pickDay,
        )
        DuesRules.Picker.NONE -> Text(stringResource(R.string.pdu_one_time_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun MissingSection(state: CourseDuesState, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    val rows = state.view?.notRecorded.orEmpty()
    SectionCard(title = stringResource(R.string.pdu_missing_title), accent = colors.typeCrafts) {
        if (rows.isEmpty()) {
            Text(
                stringResource(if (state.view?.records.isNullOrEmpty()) R.string.pdu_empty_text else R.string.pdu_empty_missing),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            return@SectionCard
        }
        if (vm.canWrite && rows.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                SecondaryButton(text = stringResource(R.string.pdu_select_all), onClick = { vm.selectAll(true) }, fill = false)
                if (state.selected.isNotEmpty()) QuietButton(text = stringResource(R.string.pdu_select_none), onClick = { vm.selectAll(false) })
            }
        }
        for (r in rows) {
            val price = DuesRules.quickAmount(r.prefillAmount, r.personalAmount, null)
            Row(
                Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(KursbulSpacing.s2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (vm.canWrite) {
                    Checkbox(
                        checked = r.studentId in state.selected,
                        onCheckedChange = { vm.toggle(r.studentId) },
                        colors = CheckboxDefaults.colors(checkedColor = colors.primary, uncheckedColor = colors.muted),
                    )
                }
                Column(Modifier.weight(1f).padding(start = KursbulSpacing.s1)) {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
                    Text(
                        if (price != null) stringResource(R.string.pdu_price, DuesRules.lira(price)) else stringResource(R.string.pdu_no_price),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                if (vm.canWrite) SecondaryButton(text = stringResource(R.string.pdu_mark_paid), onClick = { vm.startQuick(r) }, enabled = !state.busy, fill = false)
            }
        }
        if (vm.canWrite && state.selected.isNotEmpty()) {
            Text(stringResource(R.string.pdu_selected, state.selected.size), style = MaterialTheme.typography.labelLarge, color = colors.ink)
            DateField(label = stringResource(R.string.pdu_paid_on), value = state.bulkPaidOn, onChange = vm::editBulkPaidOn, invalid = DuesRules.checkPaidOn(state.bulkPaidOn, vm.today) != null)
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
                    if (r.cancelled) StatusPill(stringResource(R.string.pdu_status_cancelled), PillKind.NEUTRAL)
                    else if (r.differentAmountEntered) StatusPill(stringResource(R.string.pdu_different), PillKind.WARNING)
                }
                if (vm.billing == BillingPeriod.PER_TERM || vm.billing == BillingPeriod.PER_SESSION) {
                    Text(periodWords(r.billingPeriod, r.periodStart, r.periodLabel), style = MaterialTheme.typography.bodySmall, color = colors.muted)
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
        if (r?.enabled == true && from != null && to != null) {
            Text(stringResource(R.string.pdu_reminder_summary, from, to), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
        }
        if (vm.canWrite) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                PrimaryButton(text = stringResource(R.string.pdu_save), onClick = vm::saveReminder, busy = state.busy, enabled = !state.busy, icon = R.drawable.ic_check)
                if (r?.enabled == true) QuietButton(text = stringResource(R.string.pdu_reminder_off), onClick = vm::removeReminder, enabled = !state.busy, danger = true)
            }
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
    DateField(label = stringResource(R.string.pdu_paid_on), value = f.paidOn, onChange = { v -> onChange { it.copy(paidOn = v, paidOnProblem = null) } }, invalid = f.paidOnProblem != null)
    f.paidOnProblem?.let { Text(stringResource(it.text), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = KursbulTheme.colors.error) }
    KursbulTextField(
        label = stringResource(R.string.pdu_note),
        value = f.note,
        onValueChange = { v -> onChange { it.copy(note = v.take(DuesRules.NOTE_MAX + 50), noteTooLong = false) } },
        error = if (f.noteTooLong) stringResource(R.string.pdu_note_too_long, DuesRules.NOTE_MAX) else null,
        hint = stringResource(R.string.pdu_note_hint),
        singleLine = false,
    )
}

@Composable
private fun QuickDialog(q: QuickRecord, busy: Boolean, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = vm::cancelQuick,
        containerColor = colors.surface,
        title = { Text(stringResource(R.string.pdu_quick_title, q.student.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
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
                confirm = { m -> PrimaryButton(text = stringResource(R.string.pdu_save), onClick = vm::saveQuick, busy = busy, enabled = !busy, modifier = m) },
            )
        },
    )
}

@Composable
private fun RecordDialog(o: OpenRecord, busy: Boolean, vm: CourseDuesViewModel) {
    val colors = KursbulTheme.colors
    val r = o.record
    AlertDialog(
        onDismissRequest = vm::closeRecord,
        containerColor = colors.surface,
        title = { Text(stringResource(if (o.correcting != null) R.string.pdu_correct_title else if (o.cancelling) R.string.pdu_cancel_title else R.string.pdu_record_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Text(r.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                Text(periodWords(r.billingPeriod, r.periodStart, r.periodLabel), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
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
                        Fact(R.string.pdu_amount, DuesRules.lira(r.amount))
                        val was = r.prefillAmount
                        if (r.differentAmountEntered && was != null) {
                            Text(stringResource(R.string.pdu_prefill_was, DuesRules.lira(was)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        }
                        Fact(R.string.pdu_paid_on, day(r.paidOn))
                        Fact(R.string.pdu_note, r.note?.takeIf { it.isNotBlank() } ?: stringResource(R.string.pdu_no_note))
                        r.recordedByName?.let { Fact(R.string.pdu_recorded_by, it) }
                        r.updatedByName?.let { Fact(R.string.pdu_updated_by, it) }
                        if (r.cancelled) {
                            Fact(R.string.pdu_cancel_reason, r.cancelReason.orEmpty())
                            r.cancelledByName?.let { Fact(R.string.pdu_cancelled_by, it) }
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
                            QuietButton(text = stringResource(R.string.pdu_cancel_button), onClick = vm::startCancel, danger = true)
                            SecondaryButton(text = stringResource(R.string.pdu_correct), onClick = vm::startCorrect, icon = R.drawable.ic_pencil, fill = false)
                        }
                    }
                    QuietButton(text = stringResource(R.string.pdu_close), onClick = vm::closeRecord)
                }
            }
        },
    )
}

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
