package com.kursbul.app.feature.panel.members

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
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
import com.kursbul.core.api.CourseJoin
import com.kursbul.core.api.JoinCode
import com.kursbul.core.panel.JoinCodeRules
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TR = Locale.forLanguageTag("tr")
private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)
private fun day(at: Instant): String = at.atZone(ZoneId.of("Europe/Istanbul")).format(DAY)
private fun day(iso: String): String = runCatching { LocalDate.parse(iso).format(DAY) }.getOrDefault(iso)

/**
 * Course › Üyeler (web CourseMembersTab): "Bu kursun öğrencileri", the katılım kodu (create with an end date up to 180 days, copy,
 * on / off, renew) and the joins waiting for an answer (accept as a new student or matched to a suggested one, or reject with a
 * reason). The tab itself is hidden on Başlangıç (STUDENT_MANAGEMENT). Call inside the course page's column.
 */
@Composable
fun ColumnScope.CourseMembersTab(providerId: String, courseId: String, archived: Boolean) {
    val vm = appViewModel(key = "course-members-$courseId-$archived") { c, _ -> CourseMembersViewModel(providerId, courseId, c.courseMembers, archived) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    state.notice?.let { n -> MessageBox(kind = if (n == MembersNotice.FAILED) MessageKind.ERROR else MessageKind.SUCCESS, text = stringResource(n.text)) }
    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pm_load_error), detail = "", onRetry = vm::retry)
        else -> {
            if (!archived) PendingSection(state, vm)
            StudentsSection(state)
            CodeSection(state, vm)
        }
    }

    if (state.renewAsked) {
        AlertDialog(
            onDismissRequest = vm::cancelRenew,
            containerColor = KursbulTheme.colors.surface,
            title = { Text(stringResource(R.string.pm_renew_title)) },
            text = { Text(stringResource(R.string.pm_renew_text)) },
            confirmButton = {
                DialogButtons(
                    cancelText = stringResource(R.string.pm_cancel),
                    onCancel = vm::cancelRenew,
                    cancelEnabled = !state.busy,
                    confirm = { m -> PrimaryButton(text = stringResource(R.string.pm_renew_confirm), onClick = vm::renew, enabled = !state.busy, modifier = m) },
                )
            },
        )
    }
    state.rejecting?.let { j ->
        AlertDialog(
            onDismissRequest = vm::cancelReject,
            containerColor = KursbulTheme.colors.surface,
            title = { Text(stringResource(R.string.pm_reject_title, j.studentName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                    Text(stringResource(R.string.pm_reject_text))
                    KursbulTextField(
                        label = stringResource(R.string.pm_reject_reason),
                        value = state.rejectReason,
                        onValueChange = vm::editReason,
                        hint = stringResource(R.string.pm_reject_reason_hint),
                        singleLine = false,
                    )
                }
            },
            confirmButton = {
                DialogButtons(
                    cancelText = stringResource(R.string.pm_cancel),
                    onCancel = vm::cancelReject,
                    cancelEnabled = !state.busy,
                    confirm = { m -> DangerButton(text = stringResource(R.string.pm_reject), onClick = vm::reject, enabled = !state.busy, modifier = m) },
                )
            },
        )
    }
}

private val MembersNotice.text: Int get() = when (this) {
    MembersNotice.CREATED -> R.string.pm_created
    MembersNotice.SAVED -> R.string.pm_saved
    MembersNotice.TURNED_ON -> R.string.pm_turned_on
    MembersNotice.TURNED_OFF -> R.string.pm_turned_off
    MembersNotice.RENEWED -> R.string.pm_renewed
    MembersNotice.ACCEPTED -> R.string.pm_accepted
    MembersNotice.REJECTED -> R.string.pm_rejected
    MembersNotice.FAILED -> R.string.pm_failed
}

@Composable
private fun StudentsSection(state: CourseMembersState) {
    val colors = KursbulTheme.colors
    SectionCard(title = stringResource(R.string.pm_students_title), accent = colors.typeEducation) {
        if (state.students.isEmpty()) {
            Text(stringResource(R.string.pm_students_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        for (s in state.students) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Text(s.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.ink, modifier = Modifier.weight(1f))
                s.age?.let { Text(stringResource(R.string.pm_age, it), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
                if (s.status == "PASSIVE") StatusPill(stringResource(R.string.pm_passive), PillKind.NEUTRAL)
            }
        }
        if (state.studentsMore) Text(stringResource(R.string.pm_students_more), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun CodeSection(state: CourseMembersState, vm: CourseMembersViewModel) {
    val colors = KursbulTheme.colors
    val context = LocalContext.current
    val code = state.code
    SectionCard(title = stringResource(R.string.pm_code_title), accent = colors.primary) {
        if (vm.archived) {
            Text(stringResource(R.string.pm_code_archived), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            return@SectionCard
        }
        Text(stringResource(R.string.pm_code_intro), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        if (code != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                Text(
                    code.code,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp),
                    color = colors.ink,
                    modifier = Modifier.background(colors.field, KursbulShapes.quiet).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
                )
                StatusPill(stringResource(code.stateText()), code.stateKind())
            }
            code.expiresAt?.let { Text(stringResource(R.string.pm_ends, day(it)), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
            SecondaryButton(
                text = stringResource(R.string.pm_copy),
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("code", code.code))
                },
                fill = false,
            )
        } else {
            Text(stringResource(R.string.pm_code_none), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        }
        DateField(
            label = stringResource(R.string.pm_expiry),
            value = state.expiry,
            onChange = vm::editExpiry,
            invalid = state.expiryProblem != null,
        )
        Text(stringResource(R.string.pm_expiry_hint, JoinCodeRules.maxDate(vm.today).format(DAY)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        state.expiryProblem?.let {
            Text(stringResource(it.text), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = colors.error)
        }
        if (code == null) {
            PrimaryButton(text = stringResource(R.string.pm_create), onClick = vm::create, busy = state.busy, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                SecondaryButton(text = stringResource(R.string.pm_save_expiry), onClick = vm::saveExpiry, enabled = !state.busy, fill = false)
                if (code.enabled) QuietButton(text = stringResource(R.string.pm_turn_off), onClick = vm::turnOff, enabled = !state.busy)
                else SecondaryButton(text = stringResource(R.string.pm_turn_on), onClick = vm::turnOn, enabled = !state.busy, fill = false)
            }
            QuietButton(text = stringResource(R.string.pm_renew), onClick = vm::askRenew, enabled = !state.busy)
        }
    }
}

private fun JoinCode.stateText(): Int = when {
    !enabled -> R.string.pm_state_off
    !usable -> R.string.pm_state_expired
    else -> R.string.pm_state_on
}
private fun JoinCode.stateKind(): PillKind = when {
    !enabled -> PillKind.NEUTRAL
    !usable -> PillKind.WARNING
    else -> PillKind.SUCCESS
}
private val JoinCodeRules.Problem.text: Int get() = when (this) {
    JoinCodeRules.Problem.REQUIRED -> R.string.pm_v_expiry_required
    JoinCodeRules.Problem.INVALID -> R.string.pm_v_expiry_invalid
    JoinCodeRules.Problem.PAST -> R.string.pm_v_expiry_past
    JoinCodeRules.Problem.TOO_FAR -> R.string.pm_v_expiry_too_far
}

@Composable
private fun PendingSection(state: CourseMembersState, vm: CourseMembersViewModel) {
    val colors = KursbulTheme.colors
    SectionCard(title = stringResource(R.string.pm_pending_title), accent = colors.typeCrafts) {
        if (state.pending.isEmpty()) {
            Text(stringResource(R.string.pm_pending_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        } else {
            Text(stringResource(R.string.pm_pending_expire), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        for (j in state.pending) PendingJoin(j, state, vm)
        if (state.pendingMore) Text(stringResource(R.string.pm_pending_more), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun PendingJoin(j: CourseJoin, state: CourseMembersState, vm: CourseMembersViewModel) {
    val colors = KursbulTheme.colors
    Column(
        Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(KursbulSpacing.s3),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Text(j.studentName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        val facts = listOfNotNull(
            j.studentBirthDate.takeIf { it.isNotBlank() }?.let { stringResource(R.string.pm_birth, day(it)) },
            j.guardian?.let { g -> listOfNotNull(g.firstName, g.lastName).joinToString(" ").takeIf { it.isNotBlank() }?.let { stringResource(R.string.pm_guardian, it) } },
            j.requesterName.takeIf { it.isNotBlank() }?.let { stringResource(R.string.pm_requested_by, it) },
            j.expiresAt?.let { stringResource(R.string.pm_answer_by, day(it)) },
        )
        for (f in facts) Text(f, style = MaterialTheme.typography.bodySmall, color = colors.muted)

        val choice = state.accepting?.takeIf { it.joinId == j.id }
        if (choice == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                PrimaryButton(text = stringResource(R.string.pm_accept), onClick = { vm.startAccept(j) }, enabled = !state.busy, icon = R.drawable.ic_check)
                QuietButton(text = stringResource(R.string.pm_reject), onClick = { vm.startReject(j) }, enabled = !state.busy, danger = true)
            }
        } else {
            Text(stringResource(R.string.pm_accept_how), style = MaterialTheme.typography.labelLarge, color = colors.ink)
            ChoiceRow(text = stringResource(R.string.pm_mode_new), selected = choice.studentId == null, onClick = { vm.chooseMatch(null) })
            val matches = j.suggestedMatches
            if (matches.isEmpty()) {
                Text(stringResource(R.string.pm_no_matches), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            } else {
                Text(stringResource(R.string.pm_matches_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                for (m in matches) {
                    val name = listOf(m.firstName, m.lastName).filter { it.isNotBlank() }.joinToString(" ")
                    if (m.matchable) {
                        ChoiceRow(text = stringResource(R.string.pm_match, name), selected = choice.studentId == m.studentId, onClick = { vm.chooseMatch(m.studentId) })
                    } else {
                        Text(
                            "$name · " + stringResource(if (m.status == "PASSIVE") R.string.pm_not_passive else R.string.pm_not_linked),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                PrimaryButton(text = stringResource(R.string.pm_accept), onClick = vm::accept, busy = state.busy, enabled = !state.busy, icon = R.drawable.ic_check)
                QuietButton(text = stringResource(R.string.pm_cancel), onClick = vm::cancelAccept, enabled = !state.busy)
            }
        }
    }
}

@Composable
private fun ChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = colors.primary, unselectedColor = colors.muted))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.padding(start = KursbulSpacing.s2))
    }
}
