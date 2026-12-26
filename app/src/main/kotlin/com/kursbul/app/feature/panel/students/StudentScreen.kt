package com.kursbul.app.feature.panel.students

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.search.PriceFormat
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.Enrolment
import com.kursbul.core.panel.StudentForms
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SHOWN: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr"))
private fun shown(iso: String?): String = iso?.let { runCatching { LocalDate.parse(it).format(SHOWN) }.getOrNull() } ?: "–"

/**
 * One student (web StudentView): the form, Durum (Pasife al / Aktif yap), the course enrolments (end, edit, add) and, for a student the
 * kurum added by hand, Öğrenciyi sil. Without STUDENT_MANAGEMENT ([canWrite] false) everything is read only.
 * [onBack] says whether anything was saved, so the list can reload.
 */
@Composable
fun StudentScreen(providerId: String, studentId: String, canWrite: Boolean, equipmentWrite: Boolean, created: Boolean, equipmentRefresh: Int, links: StudentLinks, onBack: (changed: Boolean) -> Unit) {
    val history = appViewModel(key = "student-history-$providerId-$studentId") { c, _ -> StudentHistoryViewModel(providerId, studentId, c.studentAdmin) }
    val past by history.state.collectAsStateWithLifecycle()
    LaunchedEffect(equipmentRefresh) { if (equipmentRefresh > 0) history.loadEquipment() }
    val vm = appViewModel(key = "student-$providerId-$studentId") { c, _ -> StudentViewModel(providerId, studentId, c.studentAdmin, c.providers, created) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = state.dirty && canWrite && !leaving) { leaving = true }
    val back = { if (state.dirty && canWrite) leaving = true else onBack(vm.changed) }
    LaunchedEffect(state.deleted) { if (state.deleted) onBack(true) }

    PageFrame(header = { BackTitleRow(state.student?.name?.ifBlank { null } ?: stringResource(R.string.pstu_page_title), back) }, quiet = true) {
        val s = state.student
        when {
            state.loading -> LoadingBlock()
            state.notFound -> EmptyState(title = stringResource(R.string.pstu_not_found_title), text = stringResource(R.string.pstu_not_found_text))
            state.failed || s == null -> ErrorState(title = stringResource(R.string.pstu_load_error), detail = "", onRetry = vm::retry)
            else -> {
                if (!canWrite) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.pstu_plan_notice))
                state.notice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text)) }
                StudentFormFields(state.form, state.errors, state.apiField, state.apiText, enabled = canWrite && !state.saving, onChange = vm::change)
                if (state.stale) {
                    MessageBox(kind = MessageKind.ERROR, text = stringResource(R.string.pstu_stale))
                    SecondaryButton(text = stringResource(R.string.pinfo_reload), onClick = vm::reloadStale)
                }
                if (canWrite) {
                    PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::save, busy = state.saving, enabled = state.dirty)
                    if (state.dirty) QuietButton(text = stringResource(R.string.pstu_discard), onClick = vm::discard)
                }
                StatusCard(
                    status = s.status,
                    origin = stringResource(R.string.pstu_source_line, stringResource(sourceRes(s.source)), stringResource(if (s.linkedToAccount) R.string.pstu_in_app_yes else R.string.pstu_in_app_no)),
                    canWrite = canWrite,
                    working = state.working,
                    onToggle = vm::toggleStatus,
                )
                EnrolmentsCard(state, canWrite, vm)
                AttendanceCard(past, s.enrolments.map { it.courseId to it.courseName }.distinctBy { it.first }, history, links)
                DuesHistoryCard(past, history, links)
                EquipmentHistoryCard(past, equipmentWrite, history, links)
                if (canWrite && StudentForms.canDelete(s.source)) {
                    PanelGroupCard(title = stringResource(R.string.pstu_remove_title), tone = PanelTone.CRAFTS) {
                        Text(stringResource(R.string.pstu_remove_rule), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                        DangerButton(text = stringResource(R.string.pstu_remove_button), onClick = { vm.askDelete(true) }, enabled = !state.working, icon = R.drawable.ic_x_circle)
                    }
                }
            }
        }
    }

    if (leaving) {
        Ask(
            title = stringResource(R.string.pcf_unsaved_title),
            text = stringResource(R.string.pcf_unsaved_text),
            confirm = stringResource(R.string.pcf_leave),
            busy = false,
            onCancel = { leaving = false },
            onConfirm = { leaving = false; onBack(vm.changed) },
        )
    }
    if (state.askDelete) {
        Ask(
            title = stringResource(R.string.pstu_remove_dialog_title, state.student?.name.orEmpty()),
            text = stringResource(R.string.pstu_remove_dialog_text),
            confirm = stringResource(R.string.pstu_remove_button),
            busy = state.working,
            onCancel = { vm.askDelete(false) },
            onConfirm = vm::confirmDelete,
        )
    }
    state.ending?.let { e ->
        AlertDialog(
            onDismissRequest = { if (!state.working) vm.askEnd(null) },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.pstu_end_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                    Text(e.courseName, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                    DateField(label = stringResource(R.string.pstu_end_date), value = state.endDate, onChange = vm::endDate, clearable = true)
                    Text(stringResource(R.string.pstu_end_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            },
            confirmButton = {
                DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = { vm.askEnd(null) }, cancelEnabled = !state.working) { m ->
                    DangerButton(text = stringResource(R.string.pstu_end_title), onClick = vm::confirmEnd, modifier = m, enabled = !state.working)
                }
            },
        )
    }
}

@Composable
private fun StatusCard(status: String, origin: String, canWrite: Boolean, working: Boolean, onToggle: () -> Unit) {
    val active = status == "ACTIVE"
    PanelGroupCard(title = stringResource(R.string.pstu_status_title), tone = PanelTone.EDUCATION) {
        StatusPill(text = stringResource(if (active) R.string.pstu_status_active else R.string.pstu_status_passive), kind = if (active) PillKind.SUCCESS else PillKind.WARNING)
        Text(origin, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
        if (canWrite) {
            Text(stringResource(R.string.pstu_passive_hint), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            SecondaryButton(text = stringResource(if (active) R.string.pstu_make_passive else R.string.pstu_make_active), onClick = onToggle, enabled = !working, warn = active)
        }
    }
}

@Composable
private fun EnrolmentsCard(state: StudentState, canWrite: Boolean, vm: StudentViewModel) {
    val colors = KursbulTheme.colors
    val s = state.student ?: return
    PanelGroupCard(title = stringResource(R.string.pstu_courses), tone = PanelTone.SPORTS, count = s.enrolments.count { it.open }) {
        if (s.enrolments.isEmpty()) Text(stringResource(R.string.pstu_enrol_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        for (e in s.enrolments.sortedByDescending { it.open }) {
            if (state.edit?.id == e.id) EditEnrolment(state, e, vm) else EnrolmentRow(e, canWrite, state.working, vm)
        }
        if (canWrite) {
            val taken = s.enrolments.filter { it.open }.map { it.courseId }.toSet()
            val choices = state.courses.filter { it.id !in taken }
            Text(stringResource(R.string.pstu_add_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            when {
                s.status != "ACTIVE" -> Text(stringResource(R.string.pstu_err_passive), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                choices.isEmpty() -> Text(stringResource(R.string.pstu_no_other), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                else -> {
                    LabeledDropdown(label = stringResource(R.string.pstu_course), options = choices.map { it.id to it.name }, selected = state.addCourse, onSelect = vm::pickCourse)
                    DateField(label = stringResource(R.string.pstu_start_date), value = state.addStart, onChange = vm::addStart, clearable = true)
                    Text(stringResource(R.string.pstu_start_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    choices.firstOrNull { it.id == state.addCourse && it.hasActiveDiscount }?.let { KeepDiscountRow(it, state.addKeep, vm::addKeep) }
                    PrimaryButton(text = stringResource(R.string.pstu_enrol), onClick = vm::enrol, enabled = state.addCourse != null && !state.working, busy = state.working && state.addCourse != null)
                }
            }
        }
    }
}

@Composable
private fun price(e: Enrolment): String {
    val locale = LocalConfiguration.current.locales[0]
    return when {
        e.personalAmount != null -> stringResource(R.string.pstu_personal_amount_value, PriceFormat.money(e.personalAmount!!, e.courseCurrency, locale))
        e.courseFree -> stringResource(R.string.pstu_course_free)
        e.coursePriceAmount != null -> stringResource(R.string.pstu_course_price, PriceFormat.money(e.coursePriceAmount!!, e.courseCurrency, locale))
        else -> stringResource(R.string.pstu_course_unknown)
    }
}

@Composable
private fun EnrolmentRow(e: Enrolment, canWrite: Boolean, working: Boolean, vm: StudentViewModel) {
    val colors = KursbulTheme.colors
    D3Card {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Text(e.courseName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink, modifier = Modifier.weight(1f, fill = false))
                StatusPill(text = stringResource(if (e.open) R.string.pstu_open else R.string.pstu_ended_pill), kind = if (e.open) PillKind.SUCCESS else PillKind.NEUTRAL)
            }
            Text(
                if (e.endDate == null) stringResource(R.string.pstu_from, shown(e.startDate)) else stringResource(R.string.pstu_from_to, shown(e.startDate), shown(e.endDate)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Text(price(e), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            Text(stringResource(sourceRes(e.source)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            if (canWrite && e.open) {
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    SecondaryButton(text = stringResource(R.string.pstu_edit), onClick = { vm.openEdit(e) }, enabled = !working, icon = R.drawable.ic_pencil, fill = false)
                    if (StudentForms.canEndHere(e.open, e.applicationId)) {
                        QuietButton(text = stringResource(R.string.pstu_end_title), onClick = { vm.askEnd(e) }, enabled = !working, danger = true)
                    }
                }
                if (e.applicationId != null) Text(stringResource(R.string.pstu_from_application), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
    }
}

@Composable
private fun EditEnrolment(state: StudentState, e: Enrolment, vm: StudentViewModel) {
    val colors = KursbulTheme.colors
    val ed = state.edit ?: return
    D3Card {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            Text(e.courseName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            DateField(label = stringResource(R.string.pstu_start_date), value = ed.startDate, onChange = { vm.edit(ed.copy(startDate = it)) })
            DateField(label = stringResource(R.string.pstu_first_dues), value = ed.firstDues, onChange = { vm.edit(ed.copy(firstDues = it)) }, clearable = true)
            Text(stringResource(R.string.pstu_first_dues_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            if (!e.courseFree) {
                KursbulTextField(
                    label = stringResource(R.string.pstu_personal_amount),
                    value = ed.amount,
                    onValueChange = { vm.edit(ed.copy(amount = it.take(20))) },
                    hint = stringResource(R.string.pstu_personal_amount_hint),
                    keyboardType = KeyboardType.Decimal,
                )
            } else {
                Text(stringResource(R.string.pstu_err_amount_free), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            ed.error?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = colors.error) }
            PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::saveEdit, busy = state.working)
            QuietButton(text = stringResource(R.string.pc_cancel), onClick = { vm.openEdit(null) }, enabled = !state.working)
        }
    }
}

@Composable
internal fun Ask(title: String, text: String, confirm: String, busy: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        containerColor = colors.surface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.ink) },
        confirmButton = {
            DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = onCancel, cancelEnabled = !busy) { m ->
                DangerButton(text = confirm, onClick = onConfirm, modifier = m, enabled = !busy)
            }
        },
    )
}
