package com.kursbul.app.feature.panel.applications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.applications.ApplicationCards
import com.kursbul.app.feature.applications.pillKind
import com.kursbul.app.feature.applications.textRes
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.panel.courses.TimeField
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.GoButton
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.optional
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.ApplicationDetail
import com.kursbul.core.model.RejectionReason
import com.kursbul.core.panel.PanelApplicationRules
import com.kursbul.core.panel.TryoutProblem
import java.time.LocalDate

/**
 * One application for the kurum (web panel ApplicationView): name, course and status, the notice, the actions that fit the status
 * (Kabul et, Seçmeye çağır, İncelemeye al, Kabul etme, Kurstan çıkar) with their small forms, then the answers as the applicant sent them.
 */
@Composable
fun PanelApplicationScreen(providerId: String, applicationId: String, starter: Boolean, onBack: () -> Unit, onOpenCourse: (String) -> Unit, onOpenConversation: (String) -> Unit) {
    val vm = appViewModel(key = "panel-app-$applicationId") { c, _ -> PanelApplicationViewModel(providerId, applicationId, c.providerApplications, c.providers, starter) }
    val state by vm.state.collectAsStateWithLifecycle()
    val ready = state.ready
    var composing by rememberSaveable { mutableStateOf(false) }
    PageFrame(
        header = { BackTitleRow(ready?.app?.let { fullName(it) } ?: stringResource(R.string.panel_applications), onBack) },
        quiet = true,
        refreshing = state.refreshing,
        onRefresh = vm::refresh,
    ) {
        when (val load = state.load) {
            AppLoad.Loading -> LoadingBlock()
            is AppLoad.Failed -> ErrorState(title = stringResource(R.string.appdetail_load_error), detail = load.error.text(), onRetry = vm::retry)
            AppLoad.NotFound -> {
                EmptyState(title = stringResource(R.string.appdetail_not_found_title), text = stringResource(R.string.appdetail_not_found_text))
                PrimaryButton(text = stringResource(R.string.pap_back), onClick = onBack)
            }
            is AppLoad.Ready -> {
                val app = load.app
                // In a card: plain text first would run into the header band (quiet mode).
                com.kursbul.app.ui.components.D3Card {
                    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(com.kursbul.app.ui.theme.KursbulSpacing.s2)) {
                        val courseId = app.courseId
                        Text(
                            text = app.courseName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (courseId != null) KursbulTheme.colors.primaryText else KursbulTheme.colors.ink,
                            modifier = if (courseId != null) Modifier.clickable(role = Role.Button) { onOpenCourse(courseId) }.padding(vertical = KursbulSpacing.s2) else Modifier,
                        )
                        QuietPill(text = stringResource(app.status.textRes()), kind = app.status.pillKind())
                        val conversation = app.conversationId
                        if (conversation != null) SecondaryButton(text = stringResource(R.string.pmsg_open), onClick = { onOpenConversation(conversation) }, icon = R.drawable.ic_send)
                        else if (app.status in PanelApplicationRules.MESSAGE_STATUSES) SecondaryButton(text = stringResource(R.string.pmsg_send_to), onClick = { composing = true }, icon = R.drawable.ic_send)
                    }
                }
                state.notice?.let { MessageBox(if (it.success) MessageKind.SUCCESS else MessageKind.ERROR, it.text.text(), onClose = vm::clearNotice) }
                Actions(state, vm)
                ApplicationCards(app, forKurum = true)
            }
        }
    }
    if (composing) {
        MessageApplicantDialog(providerId, applicationId, onClose = { composing = false }) { id ->
            composing = false
            vm.messaged(id)
            onOpenConversation(id)
        }
    }
    if (state.forms.confirmRemove && ready != null) RemoveDialog(ready.app, state.busy, vm)
}

private fun fullName(app: ApplicationDetail): String = listOf(app.applicant.firstName, app.applicant.lastName).filter { it.isNotBlank() }.joinToString(" ")

@Composable
private fun Actions(state: PanelApplicationState, vm: PanelApplicationViewModel) {
    val actions = state.actions ?: return
    val colors = KursbulTheme.colors
    SectionCard(title = stringResource(R.string.pap_actions), accent = colors.typeEducation) {
        if (!actions.any) {
            Text(text = stringResource(R.string.pap_no_actions), style = MaterialTheme.typography.bodyLarge, color = colors.muted)
            return@SectionCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
            if (actions.accept) GoButton(text = stringResource(R.string.pap_accept), onClick = vm::accept, enabled = !state.busy)
            if (actions.tryout) {
                val open = { vm.toggle(AppForm.TRYOUT) }
                if (actions.accept) SecondaryButton(text = stringResource(R.string.pap_tryout_open), onClick = open, enabled = !state.busy, icon = R.drawable.ic_calendar)
                else PrimaryButton(text = stringResource(R.string.pap_tryout_open), onClick = open, enabled = !state.busy, icon = R.drawable.ic_calendar)
            }
            if (actions.review) SecondaryButton(text = stringResource(R.string.pap_review), onClick = vm::review, enabled = !state.busy, icon = R.drawable.ic_clock)
            if (actions.reject) DangerButton(text = stringResource(R.string.pap_reject_open), onClick = { vm.toggle(AppForm.REJECT) }, enabled = !state.busy, icon = R.drawable.ic_x_circle, soft = true)
            if (actions.remove) DangerButton(text = stringResource(R.string.pap_remove_open), onClick = { vm.toggle(AppForm.REMOVE) }, enabled = !state.busy, icon = R.drawable.ic_leave, soft = true)
        }
        when (state.forms.open) {
            AppForm.TRYOUT -> if (actions.tryout) TryoutForm(state, vm)
            AppForm.REJECT -> if (actions.reject) RejectForm(state, vm)
            AppForm.REMOVE -> if (actions.remove) RemoveForm(state, vm)
            null -> Unit
        }
    }
}

@Composable
private fun FormTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
}

@Composable
private fun Seen(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
}

@Composable
private fun FormButtons(sendText: String, busy: Boolean, onSend: () -> Unit, onCancel: () -> Unit, danger: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
        if (danger) DangerButton(text = sendText, onClick = onSend, enabled = !busy, icon = R.drawable.ic_x_circle, soft = true, modifier = Modifier.weight(1f))
        else PrimaryButton(text = sendText, onClick = onSend, enabled = !busy, busy = busy, icon = R.drawable.ic_check, modifier = Modifier.weight(1f))
        QuietButton(text = stringResource(R.string.pap_cancel), onClick = onCancel, enabled = !busy)
    }
}

@Composable
private fun TryoutForm(state: PanelApplicationState, vm: PanelApplicationViewModel) {
    val f = state.forms
    val p = f.problems
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), modifier = Modifier.fillMaxWidth()) {
        FormTitle(stringResource(R.string.pap_tryout_open))
        DateField(label = stringResource(R.string.pap_tryout_date), value = f.date, onChange = { v -> vm.edit { it.copy(date = v, problems = it.problems - TryoutProblem.DATE - TryoutProblem.PAST) } }, invalid = TryoutProblem.DATE in p || TryoutProblem.PAST in p, min = LocalDate.now(PanelApplicationRules.TURKEY))
        if (TryoutProblem.DATE in p) Problem(stringResource(R.string.pap_tryout_err_date))
        if (TryoutProblem.PAST in p) Problem(stringResource(R.string.pap_tryout_err_past))
        TimeField(label = stringResource(R.string.pap_tryout_time), value = f.time, onChange = { v -> vm.edit { it.copy(time = v, problems = it.problems - TryoutProblem.TIME - TryoutProblem.PAST) } }, invalid = TryoutProblem.TIME in p)
        if (TryoutProblem.TIME in p) Problem(stringResource(R.string.pap_tryout_err_time))
        KursbulTextField(
            label = stringResource(R.string.pap_tryout_place),
            value = f.place,
            onValueChange = { v -> vm.edit { it.copy(place = v.take(PanelApplicationRules.PLACE_MAX), problems = it.problems - TryoutProblem.PLACE) } },
            error = if (TryoutProblem.PLACE in p) stringResource(R.string.pap_tryout_err_place) else null,
        )
        KursbulTextField(
            label = optional(stringResource(R.string.pap_tryout_notes)),
            value = f.notes,
            onValueChange = { v -> vm.edit { it.copy(notes = v.take(PanelApplicationRules.TRYOUT_NOTES_MAX)) } },
            singleLine = false,
        )
        Seen(stringResource(R.string.pap_tryout_seen))
        FormButtons(stringResource(R.string.pap_tryout_send), state.busy, vm::sendTryout, vm::closeForms)
    }
}

@Composable
private fun Problem(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.error)
}

@Composable
private fun RejectForm(state: PanelApplicationState, vm: PanelApplicationViewModel) {
    val f = state.forms
    val none: RejectionReason? = null
    val options = listOf(none to stringResource(R.string.pap_reason_none)) + PanelApplicationRules.REJECTION_REASONS.map { it to stringResource(it.textRes()) }
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), modifier = Modifier.fillMaxWidth()) {
        FormTitle(stringResource(R.string.pap_reject_title))
        LabeledDropdown(label = optional(stringResource(R.string.pap_reason)), options = options, selected = f.reason, onSelect = { r -> vm.edit { it.copy(reason = r) } })
        NoteField(state, vm)
        Seen(stringResource(R.string.pap_reject_seen))
        FormButtons(stringResource(R.string.pap_reject_send), state.busy, vm::sendReject, vm::closeForms, danger = true)
    }
}

@Composable
private fun RemoveForm(state: PanelApplicationState, vm: PanelApplicationViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), modifier = Modifier.fillMaxWidth()) {
        FormTitle(stringResource(R.string.pap_remove_open))
        NoteField(state, vm)
        Seen(stringResource(R.string.pap_remove_seen))
        FormButtons(stringResource(R.string.pap_remove_open), state.busy, vm::askRemove, vm::closeForms, danger = true)
    }
}

@Composable
private fun NoteField(state: PanelApplicationState, vm: PanelApplicationViewModel) {
    KursbulTextField(
        label = optional(stringResource(R.string.pap_note)),
        value = state.forms.note,
        onValueChange = { v -> vm.edit { it.copy(note = v.take(PanelApplicationRules.NOTE_MAX), noteLong = false) } },
        error = if (state.forms.noteLong) stringResource(R.string.pap_too_long) else null,
        singleLine = false,
    )
}

/** Kurstan çıkar ends the enrolment, so it asks once more. */
@Composable
private fun RemoveDialog(app: ApplicationDetail, busy: Boolean, vm: PanelApplicationViewModel) {
    AlertDialog(
        onDismissRequest = vm::cancelRemove,
        containerColor = KursbulTheme.colors.raised,
        title = { Text(stringResource(R.string.pap_remove_title, fullName(app))) },
        text = { Text(stringResource(if (vm.starter) R.string.pap_remove_text_starter else R.string.pap_remove_text) + " " + stringResource(R.string.cannot_undo)) },
        confirmButton = {
            DialogButtons(
                cancelText = stringResource(R.string.pap_cancel),
                onCancel = vm::cancelRemove,
                cancelEnabled = !busy,
                confirm = { m -> DangerButton(text = stringResource(R.string.pap_remove_open), onClick = vm::sendRemove, enabled = !busy, modifier = m) },
            )
        },
    )
}
