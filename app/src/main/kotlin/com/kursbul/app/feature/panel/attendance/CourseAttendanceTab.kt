package com.kursbul.app.feature.panel.attendance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.ToneTile
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.TimeField
import com.kursbul.app.feature.panel.leftBar
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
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
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.AttendanceSummary
import com.kursbul.core.model.ScheduleSlot
import com.kursbul.core.panel.AttendanceRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val TR = Locale.forLanguageTag("tr")
private fun day(iso: String): String = runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)) }.getOrDefault(iso)

/**
 * Course › Yoklama (web CourseAttendanceTab and CourseAttendanceFormTab, docs/tabs/panel-attendance.md): the yoklamas, newest first,
 * 10 a page, with a student filter (then each row says whether that student came, and a summary shows). "Yoklama al" opens the form in
 * place: date and time (with the course's lesson times as quick picks), the roster of that day with a tick and a note per student.
 * A row opens the same form to fix or delete it. The whole tab is hidden on plans without Yoklama; an archived course is read only.
 */
@Composable
fun ColumnScope.CourseAttendanceTab(providerId: String, courseId: String, courseName: String, slots: List<ScheduleSlot>, canWrite: Boolean, openSession: String? = null, onOpenMembers: () -> Unit = {}) {
    val vm = appViewModel(key = "course-att-$courseId-$canWrite") { c, _ ->
        CourseAttendanceViewModel(providerId, courseId, c.attendance, c.courseMembers, slots, canWrite, openSession)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    state.notice?.let { n ->
        val kind = when (n) {
            AttendanceNotice.SAVED, AttendanceNotice.DELETED -> MessageKind.SUCCESS
            AttendanceNotice.STALE -> MessageKind.WARNING
            AttendanceNotice.NOT_FOUND -> MessageKind.ERROR
        }
        MessageBox(kind = kind, text = stringResource(n.text), onClose = vm::clearNotice)
    }
    state.error?.let { MessageBox(kind = MessageKind.ERROR, text = it.text(), onClose = vm::clearError) }

    val form = state.form
    if (form != null) {
        AttendanceFormView(state, form, vm, onOpenMembers)
        return
    }

    if (state.students.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pat_student), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted, modifier = Modifier.weight(1f))
            PillDropdown(
                options = listOf<Pair<String?, String>>(null to stringResource(R.string.pat_all_students)) + state.students.map { it.id to it.name },
                selected = state.student,
                onSelect = vm::pickStudent,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        val from = runCatching { LocalDate.parse(state.from) }.getOrNull()
        val to = runCatching { LocalDate.parse(state.to) }.getOrNull()
        Column(Modifier.weight(1f)) { DateField(label = stringResource(R.string.pat_from), value = state.from, onChange = { vm.pickDates(it, state.to) }, clearable = true, max = to) }
        Column(Modifier.weight(1f)) { DateField(label = stringResource(R.string.pat_to), value = state.to, onChange = { vm.pickDates(state.from, it) }, clearable = true, min = from) }
    }
    ExportSection(key = "attendance-$courseId", name = stringResource(R.string.pxl_file_attendance), courseName = courseName) { c -> attendance(providerId, courseId, c.from, c.to.ifEmpty { null }) }
    if (canWrite) {
        PrimaryButton(text = stringResource(R.string.pat_take), onClick = vm::newYoklama, icon = R.drawable.ic_check_double, modifier = Modifier.fillMaxWidth())
    }
    state.summary?.let { s ->
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            ToneTile(stringResource(R.string.pat_sessions), s.sessionCount.toString(), PanelTone.EDUCATION, Modifier.weight(1f))
            ToneTile(stringResource(R.string.pat_came), s.presentCount.toString(), PanelTone.SPORTS, Modifier.weight(1f))
            ToneTile(stringResource(R.string.pat_missed), s.absentCount.toString(), PanelTone.ART, Modifier.weight(1f))
        }
    }
    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pat_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
        state.items.isEmpty() -> {
            EmptyState(
                title = stringResource(if (state.filtered) R.string.pat_empty_filter_title else R.string.pat_empty_title),
                text = stringResource(if (state.filtered) R.string.pat_empty_filter_text else if (canWrite) R.string.pat_empty_text else R.string.pat_empty_read_only),
            )
            if (state.filtered) SecondaryButton(text = stringResource(R.string.pstu_clear), onClick = vm::clearFilters)
        }
        else -> {
            for (item in state.items) AttendanceRow(item, state.student != null) { vm.open(item) }
            LoadMore(hasMore = state.page + 1 < state.totalPages, loaded = state.page, state = state.more, onMore = vm::loadMore)
        }
    }
}

private val AttendanceNotice.text: Int get() = when (this) {
    AttendanceNotice.SAVED -> R.string.pat_saved
    AttendanceNotice.DELETED -> R.string.pat_deleted
    AttendanceNotice.STALE -> R.string.pat_stale
    AttendanceNotice.NOT_FOUND -> R.string.pat_not_found
}

@Composable
private fun AttendanceRow(item: AttendanceSummary, withStudent: Boolean, onOpen: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, KursbulShapes.card)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Text(
                "${day(item.heldDate)} · ${AttendanceRules.shortTime(item.heldTime)}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            if (withStudent) item.studentPresent?.let {
                QuietPill(stringResource(if (it) R.string.pat_came else R.string.pat_missed), if (it) PillKind.SUCCESS else PillKind.DANGER)
            }
        }
        Counts(item.presentCount, item.absentCount)
        val gone = stringResource(R.string.pdu_deleted_account)
        Text(stringResource(R.string.pat_created_by, item.createdByName ?: gone), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        if (item.edited) Text(stringResource(R.string.pat_updated_by, item.updatedByName ?: gone), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

/** "Gelen 12 · Gelmeyen 3" with a green and a red dot: the colours say which count is which (web `.cnt .tdot`). */
@Composable
private fun Counts(present: Int, absent: Int) {
    val colors = KursbulTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
        for ((text, tone) in listOf(stringResource(R.string.pat_present_n, present) to colors.typeSports, stringResource(R.string.pat_absent_n, absent) to colors.typeArt)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Box(Modifier.size(KursbulSpacing.s2).background(tone, KursbulShapes.pill))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttendanceFormView(state: CourseAttendanceState, form: AttendanceForm, vm: CourseAttendanceViewModel, onOpenMembers: () -> Unit) {
    val colors = KursbulTheme.colors
    val editable = vm.canWrite
    QuietButton(text = stringResource(R.string.pat_back), onClick = vm::close, icon = R.drawable.ic_chevron_left)
    Text(
        stringResource(if (form.session == null) R.string.pat_new_title else R.string.pat_edit_title),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colors.ink,
    )

    Column(
        Modifier.fillMaxWidth().background(colors.surface, KursbulShapes.card).padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        DateField(label = stringResource(R.string.pat_date), value = form.date, onChange = vm::editDate, invalid = form.timeProblem != null, min = AttendanceRules.FIRST_DAY, max = AttendanceRules.lastDay())
        TimeField(label = stringResource(R.string.pat_time), value = form.time, onChange = vm::editTime, invalid = form.timeProblem != null || form.timeTaken)
        val problem = form.timeProblem
        if (problem != null || form.timeTaken) {
            Text(
                stringResource(if (form.timeTaken) R.string.pat_exists else problem!!.text),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.error,
            )
            form.existing?.let { there -> QuietButton(text = stringResource(R.string.pat_open_existing), onClick = { vm.open(there) }) }
        }
        if (form.session == null && editable) {
            val picks = AttendanceRules.suggestions(vm.slots)
            if (picks.isNotEmpty()) {
                Text(stringResource(R.string.pat_suggestions), style = MaterialTheme.typography.labelLarge, color = colors.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    val today = AttendanceRules.now().first
                    for (p in picks) {
                        val label = if (p.date == today) stringResource(R.string.pat_today_at, p.time)
                        else "${java.time.DayOfWeek.of(p.dayOfWeek).getDisplayName(TextStyle.FULL, TR)} ${p.time}"
                        SecondaryButton(text = label, onClick = { vm.pickSuggestion(p) }, fill = false)
                    }
                }
            }
        }
    }

    Text(stringResource(R.string.pat_roster), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
    when {
        form.loading -> LoadingBlock()
        form.rosterError != null -> ErrorState(title = stringResource(R.string.pat_roster_error), detail = form.rosterError.text(), onRetry = vm::retryRoster)
        form.rows.isEmpty() -> {
            EmptyState(title = stringResource(R.string.pat_roster_empty_title), text = stringResource(R.string.pat_roster_empty_text))
            SecondaryButton(text = stringResource(R.string.pdu_members_link), onClick = onOpenMembers, icon = R.drawable.ic_user)
        }
        else -> {
            if (editable) {
                Text(stringResource(R.string.pat_tick_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    SecondaryButton(text = stringResource(R.string.pat_mark_all), onClick = { vm.setAll(true) }, fill = false, icon = R.drawable.ic_check_double)
                    QuietButton(text = stringResource(R.string.pat_mark_none), onClick = { vm.setAll(false) }, icon = R.drawable.ic_x_circle)
                }
            }
            for (r in form.rows) {
                Column(
                    Modifier.fillMaxWidth().background(colors.surface, KursbulShapes.card).leftBar(colors.typeSports.takeIf { r.present }).padding(KursbulSpacing.s3),
                    verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                ) {
                    if (editable) {
                        CheckRow(text = r.name, checked = r.present, onChange = { vm.toggle(r.studentId, it) })
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.name, style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
                            QuietPill(stringResource(if (r.present) R.string.pat_came else R.string.pat_missed), if (r.present) PillKind.SUCCESS else PillKind.DANGER)
                        }
                    }
                    if (r.passive) Text(stringResource(R.string.pat_passive), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    if (editable) {
                        KursbulTextField(
                            label = stringResource(R.string.pat_note),
                            value = r.note,
                            onValueChange = { vm.editNote(r.studentId, it) },
                            error = if (r.studentId in form.notesTooLong) stringResource(R.string.pat_note_too_long, AttendanceRules.NOTE_MAX) else null,
                            hint = stringResource(R.string.pat_note_hint),
                            singleLine = false,
                        )
                    } else if (r.note.isNotBlank()) {
                        Text(r.note, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                }
            }
            val present = form.rows.count { it.present }
            Counts(present, form.rows.size - present)
        }
    }
    form.session?.let { s ->
        listOfNotNull(
            stringResource(R.string.pat_created_by, s.createdByName ?: stringResource(R.string.pdu_deleted_account)),
            s.updatedByName?.let { stringResource(R.string.pat_updated_by, it) },
        ).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
    }
    if (editable) {
        PrimaryButton(
            text = stringResource(R.string.pat_save),
            onClick = vm::save,
            busy = state.busy,
            enabled = !state.busy && !form.loading && form.rows.isNotEmpty(),
            icon = R.drawable.ic_check,
            modifier = Modifier.fillMaxWidth(),
        )
        if (form.session != null) DangerButton(text = stringResource(R.string.pat_delete), onClick = vm::askDelete, enabled = !state.busy, icon = R.drawable.ic_x_circle, soft = true, wide = false)
    }

    if (form.askDelete && form.session != null) {
        val s = form.session
        AlertDialog(
            onDismissRequest = vm::cancelDelete,
            containerColor = colors.raised,
            title = { Text(stringResource(R.string.pat_delete_title)) },
            text = { Text(stringResource(R.string.pat_delete_text, "${day(s.heldDate)} ${AttendanceRules.shortTime(s.heldTime)}") + " " + stringResource(R.string.cannot_undo)) },
            confirmButton = {
                DialogButtons(
                    cancelText = stringResource(R.string.pm_cancel),
                    onCancel = vm::cancelDelete,
                    cancelEnabled = !state.busy,
                    confirm = { m -> DangerButton(text = stringResource(R.string.pat_delete), onClick = vm::confirmDelete, enabled = !state.busy, modifier = m) },
                )
            },
        )
    }
}

private val AttendanceRules.TimeProblem.text: Int get() = when (this) {
    AttendanceRules.TimeProblem.REQUIRED -> R.string.pat_t_required
    AttendanceRules.TimeProblem.INVALID -> R.string.pat_t_invalid
    AttendanceRules.TimeProblem.FUTURE -> R.string.pat_t_future
    AttendanceRules.TimeProblem.PAST -> R.string.pat_t_past
}
