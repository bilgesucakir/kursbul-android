package com.kursbul.app.feature.panel.members

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.applications.gradeText
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.students.KeepDiscountRow
import com.kursbul.app.feature.panel.students.sourceRes
import com.kursbul.app.feature.search.formatPhone
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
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
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.optional
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.CourseJoin
import com.kursbul.core.api.JoinCode
import com.kursbul.core.model.ProviderCourse
import com.kursbul.core.panel.JoinCodeRules
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TR = Locale.forLanguageTag("tr")
private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)
private fun day(at: Instant): String = at.atZone(ZoneId.of("Europe/Istanbul")).format(DAY)
private val MOMENT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy HH:mm", TR)
private fun moment(at: Instant): String = at.atZone(ZoneId.of("Europe/Istanbul")).format(MOMENT)
private fun day(iso: String): String = runCatching { LocalDate.parse(iso).format(DAY) }.getOrDefault(iso)

/**
 * Course › Üyeler (web CourseMembersTab): the katılım kodu (create with an end date up to 180 days, copy,
 * on / off, renew) and the joins waiting for an answer (accept as a new student or matched to a suggested one, or reject with a
 * reason), then "Bu kursun öğrencileri". The tab itself is hidden on Başlangıç (STUDENT_MANAGEMENT). Call inside the course page's column.
 */
@Composable
fun ColumnScope.CourseMembersTab(providerId: String, courseId: String, archived: Boolean, course: ProviderCourse, onOpenStudent: (String) -> Unit) {
    val vm = appViewModel(key = "course-members-$courseId-$archived") { c, _ -> CourseMembersViewModel(providerId, courseId, c.courseMembers, archived) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    state.notice?.let { n -> MessageBox(kind = MessageKind.SUCCESS, text = stringResource(n.text), onClose = vm::clearNotice) }
    state.error?.let { MessageBox(kind = MessageKind.ERROR, text = it.text(), onClose = vm::clearError) }
    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pm_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
        else -> {
            if (!archived) PendingSection(state, vm, course, onOpenStudent)
            CodeSection(state, vm)
            // Last, because the list grows while scrolling
            StudentsSection(providerId, courseId, state.accepted, onOpenStudent)
        }
    }

    if (state.renewAsked) {
        AlertDialog(
            onDismissRequest = vm::cancelRenew,
            containerColor = KursbulTheme.colors.raised,
            title = { Text(stringResource(R.string.pm_renew_title)) },
            text = { Text(stringResource(R.string.pm_renew_text) + " " + stringResource(R.string.cannot_undo)) },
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
            containerColor = KursbulTheme.colors.raised,
            title = { Text(stringResource(R.string.pm_reject_title, j.studentName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                    Text(stringResource(R.string.pm_reject_text) + " " + stringResource(R.string.cannot_undo))
                    KursbulTextField(
                        label = optional(stringResource(R.string.pm_reject_reason)),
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
                    confirm = { m -> DangerButton(text = stringResource(R.string.pm_reject), onClick = vm::reject, enabled = !state.busy, icon = R.drawable.ic_x_circle, modifier = m) },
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
    MembersNotice.COPIED -> R.string.pm_copied
}

@Composable
private fun StudentsSection(providerId: String, courseId: String, refreshKey: Int, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val vm = appViewModel(key = "course-students-$courseId") { c, _ -> CourseStudentsViewModel(providerId, courseId, c.studentAdmin) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(refreshKey) { if (refreshKey > 0) vm.refresh() }
    SectionCard(title = stringResource(R.string.pm_students_title), accent = colors.typeSports) {
        // Nothing in the list, nothing to filter (owner 2026-12-27)
        if (state.loading || state.items.isNotEmpty() || state.narrowed) ListTools(
            sorts = listOf("NAME_ASC" to R.string.sort_name_asc, "NAME_DESC" to R.string.sort_name_desc, "AGE_ASC" to R.string.pstu_sort_age_asc, "AGE_DESC" to R.string.pstu_sort_age_desc)
                .map { (key, label) -> key to stringResource(label) },
            sort = state.query.sort,
            onSort = vm::sort,
            searchLabel = stringResource(R.string.pstu_search),
            search = state.search,
            onType = vm::typing,
            onSearch = vm::search,
            narrowed = state.narrowed,
            onClear = vm::clear,
            active = listOf(state.query.status != null, state.query.source != null).count { it },
        ) {
            PillDropdown(
                options = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_status_all), "ACTIVE" to stringResource(R.string.pstu_status_active), "PASSIVE" to stringResource(R.string.pstu_status_passive)),
                selected = state.query.status,
                onSelect = vm::status,
            )
            PillDropdown(
                options = listOf<Pair<String?, String>>(null to stringResource(R.string.pstu_all_sources)) + listOf("APPLICATION", "MANUAL", "JOIN_CODE").map { it to stringResource(sourceRes(it)) },
                selected = state.query.source,
                onSelect = vm::source,
            )
        }
        val error = state.error
        when {
            state.loading -> LoadingBlock()
            error != null -> ErrorState(title = stringResource(R.string.pstu_load_error), detail = error.text(), onRetry = vm::refresh)
            state.items.isEmpty() -> Text(stringResource(if (state.narrowed) R.string.pstu_empty_filter_title else R.string.pm_students_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            else -> {
                for (s in state.items) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                        StudentLink(s.name, Modifier.weight(1f)) { onOpenStudent(s.id) }
                        s.age?.let { Text(stringResource(R.string.pm_age, it), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
                        if (s.status == "PASSIVE") QuietPill(stringResource(R.string.pm_passive), PillKind.NEUTRAL)
                    }
                }
                LoadMore(hasMore = state.query.page + 1 < state.totalPages, loaded = state.query.page, state = state.more, onMore = vm::loadMore)
            }
        }
    }
}

@Composable
private fun CodeSection(state: CourseMembersState, vm: CourseMembersViewModel) {
    val colors = KursbulTheme.colors
    val context = LocalContext.current
    val code = state.code
    SectionCard(title = stringResource(R.string.pm_code_title), accent = colors.typeEducation) {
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
                QuietPill(stringResource(code.stateText()), code.stateKind())
            }
            code.expiresAt?.let { Text(stringResource(R.string.pm_ends, day(it)), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
            SecondaryButton(
                text = stringResource(R.string.pm_copy),
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("code", code.code))
                    vm.copied()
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
            min = vm.today,
            max = JoinCodeRules.maxDate(vm.today),
        )
        Text(stringResource(R.string.pm_expiry_hint, JoinCodeRules.maxDate(vm.today).format(DAY)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        state.expiryProblem?.let {
            Text(stringResource(it.text), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = colors.error)
        }
        if (code == null) {
            PrimaryButton(text = stringResource(R.string.pm_create), onClick = vm::create, busy = state.busy, enabled = !state.busy, icon = R.drawable.ic_plus, modifier = Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                SecondaryButton(text = stringResource(R.string.pm_save_expiry), onClick = vm::saveExpiry, enabled = !state.busy, fill = false, icon = R.drawable.ic_check)
                if (code.enabled) SecondaryButton(text = stringResource(R.string.pm_turn_off), onClick = vm::turnOff, enabled = !state.busy, fill = false)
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
private fun PendingSection(state: CourseMembersState, vm: CourseMembersViewModel, course: ProviderCourse, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    SectionCard(title = stringResource(R.string.pm_pending_title), accent = colors.typeMusic) {
        if (state.pending.isEmpty()) {
            Text(stringResource(R.string.pm_pending_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        } else {
            Text(stringResource(R.string.pm_pending_expire), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        for (j in state.pending) PendingJoin(j, state, vm, course, onOpenStudent)
        if (state.pendingMore) Text(stringResource(R.string.pm_pending_more), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun PendingJoin(j: CourseJoin, state: CourseMembersState, vm: CourseMembersViewModel, course: ProviderCourse, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(KursbulSpacing.s3),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Text(j.studentName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        val facts = listOfNotNull(
            j.requesterName.takeIf { it.isNotBlank() }?.let { stringResource(R.string.pm_requested_by, it) },
            j.studentBirthDate.takeIf { it.isNotBlank() }?.let { b -> stringResource(R.string.pm_birth, day(b)) + (j.studentAge?.let { " (" + stringResource(R.string.pm_age, it) + ")" }.orEmpty()) },
            when (j.studentGender) {
                "FEMALE" -> R.string.apply_gender_female
                "MALE" -> R.string.apply_gender_male
                else -> null
            }?.let { stringResource(R.string.pm_gender, stringResource(it)) },
            j.studentGrade?.let { stringResource(R.string.pm_grade, gradeText(it, LocalResources.current)) },
            j.guardian?.let { g ->
                val relation = when (g.relationship) {
                    "MOTHER" -> R.string.apply_relationship_mother
                    "FATHER" -> R.string.apply_relationship_father
                    "LEGAL_GUARDIAN" -> R.string.apply_relationship_legal_guardian
                    else -> null
                }?.let { stringResource(it) }
                val name = listOfNotNull(g.firstName, g.lastName).joinToString(" ").ifBlank { null }
                listOfNotNull(name, relation, g.phone?.ifBlank { null }?.let(::formatPhone)).takeIf { name != null || !g.phone.isNullOrBlank() }
                    ?.let { stringResource(R.string.pm_guardian, it.joinToString(", ")) }
            },
            j.createdAt?.let { stringResource(R.string.pm_requested_at, moment(it)) },
            j.expiresAt?.let { stringResource(R.string.pm_answer_by, day(it)) },
        )
        for (f in facts) Text(f, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        if (j.suggestedMatches.isNotEmpty()) Suggestions(j, onOpenStudent)

        val choice = state.accepting?.takeIf { it.joinId == j.id }
        if (choice == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                PrimaryButton(text = stringResource(R.string.pm_accept), onClick = { vm.startAccept(j) }, enabled = !state.busy, icon = R.drawable.ic_check)
                DangerButton(text = stringResource(R.string.pm_reject), onClick = { vm.startReject(j) }, enabled = !state.busy, icon = R.drawable.ic_x_circle, soft = true, wide = false)
            }
        } else {
            Text(stringResource(R.string.pm_accept_how), style = MaterialTheme.typography.labelLarge, color = colors.ink)
            ChoiceRow(text = stringResource(R.string.pm_mode_new), selected = choice.studentId == null, onClick = { vm.chooseMatch(null) })
            val matches = j.suggestedMatches.filter { it.matchable }
            if (matches.isEmpty()) {
                Text(stringResource(R.string.pm_no_matches), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            } else {
                for (m in matches) {
                    ChoiceRow(text = stringResource(R.string.pm_match, m.name + ", " + day(m.birthDate)), selected = choice.studentId == m.studentId, onClick = { vm.chooseMatch(m.studentId) })
                }
            }
            if (course.hasActiveDiscount) KeepDiscountRow(course.discountedPriceAmount, choice.keepDiscount, vm::keepDiscount)
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                PrimaryButton(text = stringResource(R.string.pm_accept), onClick = { vm.accept(course.hasActiveDiscount) }, busy = state.busy, enabled = !state.busy, icon = R.drawable.ic_check)
                QuietButton(text = stringResource(R.string.pm_cancel), onClick = vm::cancelAccept, enabled = !state.busy)
            }
        }
    }
}

/** The students of this kurum that look like the one asking: who, how old, and why the API thinks so. The name opens the student. */
@Composable
private fun Suggestions(j: CourseJoin, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    Text(stringResource(R.string.pm_matches), style = MaterialTheme.typography.labelLarge, color = colors.ink)
    Text(stringResource(R.string.pm_matches_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    for (m in j.suggestedMatches) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                StudentLink(m.name) { onOpenStudent(m.studentId) }
                if (m.birthDate.isNotBlank()) Text(day(m.birthDate), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            }
            val why = m.matchedBy.mapNotNull {
                when (it) {
                    "NAME_AND_BIRTH_DATE" -> R.string.pm_by_name
                    "GUARDIAN_PHONE" -> R.string.pm_by_phone
                    "ACCOUNT_EMAIL" -> R.string.pm_by_email
                    else -> null
                }
            }.map { stringResource(it) }
            if (why.isNotEmpty()) Text(why.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            if (!m.matchable) Text(stringResource(if (m.status == "PASSIVE") R.string.pm_not_passive else R.string.pm_not_linked), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

/** A student's name that opens the student. */
@Composable
private fun StudentLink(name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        name,
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        color = KursbulTheme.colors.primaryText,
        modifier = modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = KursbulSpacing.s2),
    )
}

@Composable
private fun ChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = colors.primary, unselectedColor = colors.muted))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.padding(start = KursbulSpacing.s2))
    }
}
