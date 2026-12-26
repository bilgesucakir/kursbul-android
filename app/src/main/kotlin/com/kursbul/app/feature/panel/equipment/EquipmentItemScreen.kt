package com.kursbul.app.feature.panel.equipment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.panel.courses.LabeledSwitch
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.panel.students.Ask
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.EquipmentHistoryEntry
import com.kursbul.core.api.EquipmentItem
import kotlin.math.abs

/** One equipment item. Without the EQUIPMENT plan feature ([canWrite] false) it only reads. [onBack] says whether anything changed. */
@Composable
fun EquipmentItemScreen(providerId: String, itemId: String, canWrite: Boolean, returnLoan: String? = null, onBack: (changed: Boolean) -> Unit) {
    val vm = appViewModel(key = "equipment-item-$providerId-$itemId") { c, _ ->
        EquipmentItemViewModel(providerId, itemId, c.equipmentAdmin, c.studentAdmin, c.providers, returnLoan.takeIf { canWrite })
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LaunchedEffect(state.deleted) { if (state.deleted) onBack(true) }
    PageFrame(header = { BackTitleRow(state.item?.name ?: stringResource(R.string.panel_equipment), { onBack(vm.changed) }) }, quiet = true) {
        val item = state.item
        when {
            state.loading -> LoadingBlock()
            state.notFound -> EmptyState(title = stringResource(R.string.peq_not_found_title), text = stringResource(R.string.peq_not_found_text))
            state.failed || item == null -> ErrorState(title = stringResource(R.string.peq_load_error), detail = "", onRetry = vm::retry)
            else -> {
                if (!canWrite) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.peq_plan_notice))
                state.notice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text)) }
                NumbersCard(item, canWrite, state.working, vm)
                if (canWrite) {
                    if (state.giving != null) GiveCard(state, item, vm)
                    PanelGroupCard(title = stringResource(R.string.peq_edit_title), tone = PanelTone.EDUCATION) {
                        KursbulTextField(label = stringResource(R.string.peq_name), value = state.name, onValueChange = vm::name)
                        KursbulTextField(label = stringResource(R.string.peq_note), value = state.note, onValueChange = vm::note, hint = stringResource(R.string.peq_note_hint), singleLine = false)
                        PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::save, enabled = state.dirty && !state.working, busy = state.working && state.dirty)
                    }
                }
                LoansCard(state, canWrite, vm)
                HistoryCard(state, vm)
                if (canWrite) {
                    PanelGroupCard(title = stringResource(R.string.peq_remove_title), tone = PanelTone.CRAFTS) {
                        // While some are with students it surely has loans: say why instead of a button that can only fail. An item given
                        // and taken back can still be refused (EQUIPMENT_HAS_LOANS), and then the same text shows as the error.
                        if (item.outQuantity > 0) {
                            Text(stringResource(R.string.peq_has_loans), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                        } else {
                            Text(stringResource(R.string.peq_remove_rule), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                            DangerButton(text = stringResource(R.string.peq_remove), onClick = { vm.askDelete(true) }, enabled = !state.working, icon = R.drawable.ic_x_circle)
                        }
                    }
                }
            }
        }
    }

    state.dialog?.let { StockDialogView(state, it, vm) }
    state.returning?.let { ReturnDialog(state, vm) }
    if (state.askDelete) {
        Ask(
            title = stringResource(R.string.peq_remove_dialog_title, state.item?.name.orEmpty()),
            text = stringResource(R.string.peq_remove_dialog_text),
            confirm = stringResource(R.string.peq_remove),
            busy = state.working,
            onCancel = { vm.askDelete(false) },
            onConfirm = vm::confirmDelete,
        )
    }
}

@Composable
private fun NumbersCard(item: EquipmentItem, canWrite: Boolean, working: Boolean, vm: EquipmentItemViewModel) {
    val colors = KursbulTheme.colors
    PanelGroupCard(title = stringResource(R.string.peq_stock), tone = PanelTone.SPORTS) {
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), modifier = Modifier.fillMaxWidth()) {
            Number(stringResource(R.string.peq_total), item.totalQuantity, Modifier.weight(1f))
            Number(stringResource(R.string.peq_out), item.outQuantity, Modifier.weight(1f))
            Number(stringResource(R.string.peq_available), item.availableQuantity, Modifier.weight(1f))
        }
        item.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
        if (canWrite) {
            if (item.availableQuantity > 0) PrimaryButton(text = stringResource(R.string.peq_give), onClick = { vm.openGive(true) }, enabled = !working, icon = R.drawable.ic_send)
            else Text(stringResource(R.string.peq_none_available), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            SecondaryButton(text = stringResource(R.string.peq_increase), onClick = { vm.openDialog(StockDialog.INCREASE) }, enabled = !working, icon = R.drawable.ic_plus)
            QuietButton(text = stringResource(R.string.peq_adjust), onClick = { vm.openDialog(StockDialog.ADJUST) }, enabled = !working)
        }
    }
}

@Composable
private fun Number(label: String, value: Int, modifier: Modifier) {
    val colors = KursbulTheme.colors
    Column(modifier = modifier.background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s3), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GiveCard(state: EquipmentItemState, item: EquipmentItem, vm: EquipmentItemViewModel) {
    val colors = KursbulTheme.colors
    val f = state.giving ?: return
    PanelGroupCard(title = stringResource(R.string.peq_give), tone = PanelTone.ART) {
        Text(stringResource(R.string.peq_available_line, item.availableQuantity), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        LabeledSwitch(
            label = stringResource(R.string.peq_kind),
            options = listOf(true to stringResource(R.string.peq_returnable), false to stringResource(R.string.peq_not_returnable)),
            selected = f.returnable,
            onSelect = vm::returnable,
        )
        Text(stringResource(if (f.returnable) R.string.peq_returnable_hint else R.string.peq_not_returnable_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        LabeledSwitch(
            label = stringResource(R.string.peq_who),
            options = listOf(false to stringResource(R.string.peq_who_students), true to stringResource(R.string.peq_who_course)),
            selected = f.toCourse,
            onSelect = vm::toCourse,
        )
        if (f.toCourse) {
            LabeledDropdown(label = stringResource(R.string.pstu_course), options = state.courses.map { it.id to it.name }, selected = f.courseId, onSelect = vm::giveCourse)
            KursbulTextField(label = stringResource(R.string.peq_course_quantity), value = f.courseQuantity, onValueChange = vm::courseQuantity, keyboardType = KeyboardType.Number)
        } else {
            KursbulTextField(label = stringResource(R.string.peq_student_search), value = f.search, onValueChange = vm::giveSearch, imeAction = ImeAction.Search, onImeAction = vm::findStudents)
            SecondaryButton(text = stringResource(R.string.peq_find), onClick = vm::findStudents, enabled = !f.searching && f.search.isNotBlank())
            f.results?.let { found ->
                if (found.isEmpty()) Text(stringResource(R.string.peq_search_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                for (s in found) {
                    val inList = f.rows.any { it.student.id == s.id }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(s.name, style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
                        if (inList) Text(stringResource(R.string.peq_in_list), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        else QuietButton(text = stringResource(R.string.peq_add_student), onClick = { vm.addStudent(s) }, icon = R.drawable.ic_plus)
                    }
                }
            }
            Text(stringResource(R.string.peq_chosen), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            if (f.rows.isEmpty()) Text(stringResource(R.string.peq_chosen_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            for (r in f.rows) {
                Column(modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s3), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    Text(r.student.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                    KursbulTextField(label = stringResource(R.string.peq_quantity), value = r.quantity, onValueChange = { vm.rowQuantity(r.student.id, it) }, keyboardType = KeyboardType.Number)
                    QuietButton(text = stringResource(R.string.pteam_remove), onClick = { vm.removeStudent(r.student.id) }, danger = true)
                }
            }
        }
        DateField(label = stringResource(R.string.peq_given_on), value = f.givenOn, onChange = vm::givenOn)
        if (f.returnable) DateField(label = stringResource(R.string.peq_expected_on), value = f.expectedBackOn, onChange = vm::expectedBackOn, clearable = true)
        KursbulTextField(label = stringResource(R.string.peq_note), value = f.note, onValueChange = vm::giveNote, hint = stringResource(R.string.peq_note_hint), singleLine = false)
        Text(stringResource(R.string.peq_all_or_nothing), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        state.giveError?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = colors.error) }
        PrimaryButton(text = stringResource(R.string.peq_give), onClick = vm::confirmGive, busy = state.working)
        QuietButton(text = stringResource(R.string.pc_cancel), onClick = { vm.openGive(false) }, enabled = !state.working)
    }
}

@Composable
private fun LoansCard(state: EquipmentItemState, canWrite: Boolean, vm: EquipmentItemViewModel) {
    val colors = KursbulTheme.colors
    PanelGroupCard(title = stringResource(R.string.peq_out), tone = PanelTone.MUSIC, count = state.loans.size.takeIf { it > 0 }) {
        if (state.loans.isEmpty()) Text(stringResource(R.string.peq_open_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        for (l in state.loans) {
            Column(modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s4), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                Text(l.name.ifBlank { stringResource(R.string.pstu_unnamed) }, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                Text(stringResource(R.string.peq_outstanding, l.outstandingQuantity), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                Text(stringResource(R.string.peq_given_line, day(l.givenOn)), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                Text(
                    l.expectedBackOn?.let { stringResource(R.string.peq_expected, day(it)) } ?: stringResource(R.string.peq_no_expected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (l.overdue) colors.error else colors.muted,
                )
                if (canWrite && l.returnable) SecondaryButton(text = stringResource(R.string.peq_take_back), onClick = { vm.openReturn(l) }, enabled = !state.working, icon = R.drawable.ic_undo, fill = false)
                if (!l.returnable) Text(stringResource(R.string.peq_not_returnable), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
    }
}

@Composable
private fun HistoryCard(state: EquipmentItemState, vm: EquipmentItemViewModel) {
    val colors = KursbulTheme.colors
    PanelGroupCard(title = stringResource(R.string.psp_past), tone = PanelTone.EDUCATION) {
        when {
            state.historyFailed == true -> ErrorState(title = stringResource(R.string.phis_load_error), detail = "", onRetry = { vm.history(state.historyPage) })
            state.historyFailed == null -> LoadingBlock()
            state.history.isEmpty() -> Text(stringResource(R.string.peq_history_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            else -> {
                for (e in state.history) {
                    Column(modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s4), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                        Text(day(e.day), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                        Text(historyText(e), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                        val back = e.returnedQuantity ?: 0
                        if (!e.isAdjustment && e.returnable == true && back > 0) Text(returnedText(e, back), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                        e.byName?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.peq_history_by, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
                    }
                }
                if (state.historyPages > 1) PagerNav(current = state.historyPage + 1, total = state.historyPages, onPage = { vm.history(it - 1) })
            }
        }
    }
}

/** One line in words (web `describeHistory`): the reason, the signed change and the total after it, or who got how many. */
@Composable
private fun historyText(e: EquipmentHistoryEntry): String {
    if (!e.isAdjustment) {
        val text = if (e.returnable == true) R.string.peq_history_given else R.string.peq_history_given_away
        return stringResource(text, e.name.ifBlank { stringResource(R.string.pstu_unnamed) }, e.quantity ?: 0)
    }
    val reason = when (e.reason) {
        "PURCHASED" -> stringResource(R.string.peq_reason_purchased)
        "EXCEL_IMPORT" -> stringResource(R.string.peq_reason_import)
        "LOST" -> stringResource(R.string.peq_reason_lost)
        "DAMAGED" -> stringResource(R.string.peq_reason_damaged)
        "COUNT_CORRECTION" -> stringResource(R.string.peq_reason_count)
        else -> e.reason.orEmpty()
    }
    val delta = e.delta ?: 0
    return stringResource(R.string.peq_history_adjustment, reason, if (delta > 0) "+$delta" else "−${abs(delta)}", e.totalAfter ?: 0)
}

@Composable
private fun returnedText(e: EquipmentHistoryEntry, back: Int): String {
    val extra = listOfNotNull(
        e.damagedQuantity?.takeIf { it > 0 }?.let { stringResource(R.string.peq_history_damaged, it) },
        e.lostQuantity?.takeIf { it > 0 }?.let { stringResource(R.string.peq_history_lost, it) },
    )
    return stringResource(R.string.peq_history_returned, back) + if (extra.isEmpty()) "" else extra.joinToString(", ", " (", ")")
}

@Composable
private fun StockDialogView(state: EquipmentItemState, d: StockDialog, vm: EquipmentItemViewModel) {
    val colors = KursbulTheme.colors
    val item = state.item ?: return
    AlertDialog(
        onDismissRequest = { if (!state.working) vm.openDialog(null) },
        containerColor = colors.surface,
        title = {
            Text(
                stringResource(if (d == StockDialog.INCREASE) R.string.peq_increase else R.string.peq_adjust),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                if (d == StockDialog.INCREASE) {
                    Text(stringResource(R.string.peq_increase_question, item.name, item.totalQuantity), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                    KursbulTextField(label = stringResource(R.string.peq_increase_quantity), value = state.amount, onValueChange = vm::amount, keyboardType = KeyboardType.Number)
                } else {
                    Text(stringResource(R.string.peq_adjust_current, item.name, item.totalQuantity, item.outQuantity), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                    LabeledDropdown(
                        label = stringResource(R.string.peq_reason),
                        options = listOf(
                            "LOST" to stringResource(R.string.peq_reason_lost),
                            "DAMAGED" to stringResource(R.string.peq_reason_damaged),
                            "COUNT_CORRECTION" to stringResource(R.string.peq_reason_count),
                        ),
                        selected = state.reason,
                        onSelect = vm::reason,
                    )
                    val correction = state.reason == "COUNT_CORRECTION"
                    Text(stringResource(if (correction) R.string.peq_correction_hint else R.string.peq_lower_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    KursbulTextField(
                        label = stringResource(if (correction) R.string.peq_correct_total else R.string.peq_lower_amount),
                        value = state.amount,
                        onValueChange = vm::amount,
                        keyboardType = KeyboardType.Number,
                    )
                }
                state.dialogError?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = colors.error) }
            }
        },
        confirmButton = {
            DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = { vm.openDialog(null) }, cancelEnabled = !state.working) { m ->
                PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::confirmDialog, modifier = m, busy = state.working)
            }
        },
    )
}

@Composable
private fun ReturnDialog(state: EquipmentItemState, vm: EquipmentItemViewModel) {
    val colors = KursbulTheme.colors
    val l = state.returning ?: return
    AlertDialog(
        onDismissRequest = { if (!state.working) vm.openReturn(null) },
        containerColor = colors.surface,
        title = { Text(stringResource(R.string.peq_take_back), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                Text("${l.name} · ${stringResource(R.string.peq_outstanding, l.outstandingQuantity)}", style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                KursbulTextField(label = stringResource(R.string.peq_return_quantity), value = state.returnQuantity, onValueChange = vm::returnQuantity, keyboardType = KeyboardType.Number)
                LabeledDropdown(
                    label = stringResource(R.string.peq_condition),
                    options = listOf(
                        "SAGLAM" to stringResource(R.string.peq_condition_ok),
                        "HASARLI" to stringResource(R.string.peq_condition_damaged),
                        "KAYIP" to stringResource(R.string.peq_condition_lost),
                    ),
                    selected = state.condition,
                    onSelect = vm::condition,
                )
                Text(
                    stringResource(
                        when (state.condition) {
                            "HASARLI" -> R.string.peq_condition_damaged_hint
                            "KAYIP" -> R.string.peq_condition_lost_hint
                            else -> R.string.peq_condition_ok_hint
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                DateField(label = stringResource(R.string.peq_returned_on), value = state.returnedOn, onChange = vm::returnedOn)
                state.dialogError?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = colors.error) }
            }
        },
        confirmButton = {
            DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = { vm.openReturn(null) }, cancelEnabled = !state.working) { m ->
                PrimaryButton(text = stringResource(R.string.peq_take_back), onClick = vm::confirmReturn, modifier = m, busy = state.working)
            }
        },
    )
}
