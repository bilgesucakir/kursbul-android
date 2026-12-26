package com.kursbul.app.feature.applications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.mycourses.PillAction
import com.kursbul.app.feature.profile.formatMoment
import com.kursbul.app.feature.search.BackChip
import com.kursbul.app.feature.search.FactRow
import com.kursbul.app.feature.search.LoadedPage
import com.kursbul.app.feature.search.PageColumn
import com.kursbul.app.feature.search.formatPhone
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.ContactButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.applications.ApplicationStatuses
import com.kursbul.core.model.ApplicationDetail
import com.kursbul.core.model.ApplicationRelationship
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One application (web MyApplicationView): the band with the course, the kurum and the status; after sending, a green "Başvurunuz gönderildi" card;
 * the tryout while it waits; the kurum's answer; every answer as sent; the dates; and the actions that fit the status. Each action asks first.
 * [sent] is true right after applying. "Mesaj gönder" under the status writes to the kurum (as on the course page).
 */
@Composable
fun ApplicationDetailScreen(
    accountId: String,
    applicationId: String,
    sent: Boolean,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenProvider: (String) -> Unit = {},
    onMessage: (courseId: String?, conversationId: String?) -> Unit = { _, _ -> },
) {
    val vm = appViewModel(key = "application-$applicationId") { c, _ -> ApplicationDetailViewModel(accountId, applicationId, c.applications) }
    val state by vm.state.collectAsStateWithLifecycle()
    LoadedPage(
        state = state.application,
        onBack = onBack,
        onRetry = vm::retry,
        fullScreen = false,
        refreshing = state.refreshing,
        onRefresh = vm::refresh,
        notFoundTitle = R.string.appdetail_not_found_title,
        notFoundText = R.string.appdetail_not_found_text,
        failedTitle = R.string.appdetail_load_error,
    ) { app ->
        DetailContent(app, state, sent, vm, onBack, onOpenCourse, onOpenProvider, onMessage)
    }
    state.pending?.let { action -> ConfirmDialog(action, state.application, state.busy, vm) }
}

@Composable
private fun DetailContent(
    app: ApplicationDetail,
    state: ApplicationDetailUiState,
    sent: Boolean,
    vm: ApplicationDetailViewModel,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenProvider: (String) -> Unit = {},
    onMessage: (courseId: String?, conversationId: String?) -> Unit,
) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    PageColumn(
        band = {
            BackChip(onBack)
            val courseId = app.courseId
            if (courseId == null) {
                BandTitle(app.courseName)
            } else {
                // The course name opens the course page; the arrow after it says so
                BandTitle(
                    app.courseName,
                    modifier = Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.appdetail_view_course), onClick = { onOpenCourse(courseId) }),
                    trailingIcon = R.drawable.ic_chevron_right,
                )
            }
            val providerId = app.providerId
            if (providerId == null) {
                Text(text = app.providerName, style = MaterialTheme.typography.titleMedium, color = colors.onBandSoft)
            } else {
                // The kurum name opens the kurum page; the chevron after it says so (owner 2026-12-20)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.appdetail_view_provider), onClick = { onOpenProvider(providerId) }),
                ) {
                    Text(text = app.providerName, style = MaterialTheme.typography.titleMedium, color = colors.onBandSoft, modifier = Modifier.weight(1f, fill = false))
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.onBandSoft, modifier = Modifier.size(KursbulSpacing.icon))
                }
            }
            // The status on the left and "Mesaj gönder" on the right, one row (owner 2026-12-20)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                StatusPill(text = stringResource(app.status.textRes()), kind = app.status.pillKind())
                Spacer(modifier = Modifier.weight(1f))
                if (app.courseId != null || app.conversationId != null) {
                    ContactButton(text = stringResource(R.string.course_message), onClick = { onMessage(app.courseId, app.conversationId) })
                }
            }
        },
    ) {
        state.notice?.let { notice ->
            when (notice) {
                is ApplicationNotice.Done -> MessageBox(MessageKind.SUCCESS, stringResource(notice.text))
                is ApplicationNotice.Failed -> MessageBox(MessageKind.ERROR, notice.error.text())
            }
        }
        if (sent) {
            // The web's full green card with a tick
            Column(modifier = Modifier.fillMaxWidth().background(colors.typeSports, KursbulShapes.card).padding(KursbulSpacing.s4)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                    Box(Modifier.size(KursbulSpacing.typeDot).background(colors.onType, KursbulShapes.pill), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.typeSports, modifier = Modifier.size(KursbulSpacing.typeDotIcon))
                    }
                    Text(
                        text = stringResource(R.string.appdetail_sent_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                        color = colors.onType,
                    )
                }
                Text(
                    text = stringResource(R.string.appdetail_sent_text, app.providerName),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onType,
                    modifier = Modifier.padding(top = KursbulSpacing.s2),
                )
            }
        }

        ApplicationCards(app)

        val canWithdraw = ApplicationStatuses.canWithdraw(app.status)
        val canLeave = ApplicationStatuses.canLeave(app.status)
        val canHealth = ApplicationStatuses.canWithdrawHealth(app)
        if (canWithdraw || canLeave || canHealth) {
            SectionCard(title = stringResource(R.string.appdetail_actions), accent = colors.typeSports) {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                    val coral = colors.typeArt.copy(alpha = 0.16f)
                    if (canWithdraw) PillAction(text = stringResource(R.string.appdetail_withdraw), icon = R.drawable.ic_undo, fill = coral, ink = colors.saved, enabled = !state.busy, onClick = { vm.ask(PendingAction.WITHDRAW) })
                    if (canLeave) PillAction(text = stringResource(R.string.appdetail_leave), icon = R.drawable.ic_leave, fill = coral, ink = colors.saved, enabled = !state.busy, onClick = { vm.ask(PendingAction.LEAVE) })
                    if (canHealth) {
                        PillAction(text = stringResource(R.string.appdetail_health_withdraw), icon = R.drawable.ic_x_circle, fill = colors.field, ink = colors.ink, enabled = !state.busy, onClick = { vm.ask(PendingAction.WITHDRAW_HEALTH) })
                    }
                }
            }
        }
    }
}

/** The cards both sides show (web ApplicationAnswers, Outcome, Timeline): the tryout while it waits, the decision, the answers, the health block and the steps. */
@Composable
internal fun ApplicationCards(app: ApplicationDetail, forKurum: Boolean = false) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    app.tryout?.let { tryout ->
        SectionCard(title = stringResource(R.string.appdetail_tryout)) {
            TintBox(colors.primarySoft) {
            FactRow(stringResource(R.string.appdetail_tryout_when), formatMoment(tryout.at, locale)?.let { stringResource(R.string.appdetail_tryout_time, it) })
            FactRow(stringResource(R.string.appdetail_tryout_place), tryout.place)
            FactRow(stringResource(R.string.appdetail_tryout_notes), tryout.notes)
            }
        }
    }
    if (app.rejectionReason != null || !app.rejectionNote.isNullOrBlank() || !app.removalNote.isNullOrBlank()) {
        SectionCard(title = stringResource(R.string.appdetail_decision)) {
            TintBox(colors.errorSoft) {
            FactRow(stringResource(R.string.appdetail_reason), app.rejectionReason?.let { stringResource(it.textRes()) })
            FactRow(stringResource(R.string.appdetail_reason_note), app.rejectionNote)
            FactRow(stringResource(R.string.appdetail_removal_note), app.removalNote)
            }
        }
    }

    SectionCard(title = stringResource(if (forKurum) R.string.pap_applicant else R.string.appdetail_details)) { Answers(app, forKurum) }
    app.health?.let { health ->
        SectionCard(title = stringResource(R.string.appdetail_health)) {
            TintBox(colors.primarySoft) {
            Text(text = stringResource(if (forKurum) R.string.pap_health_note else R.string.appdetail_health_note), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            FactRow(stringResource(R.string.appdetail_height), health.heightCm?.let { stringResource(R.string.appdetail_height_value, it) })
            FactRow(stringResource(R.string.appdetail_weight), health.weightKg?.let { stringResource(R.string.appdetail_weight_value, formatWeight(it)) })
            FactRow(stringResource(R.string.appdetail_support_needs), stringResource(if (health.hasSupportNeeds) R.string.appdetail_yes else R.string.appdetail_no))
            FactRow(stringResource(R.string.appdetail_support_text), health.supportNeedsText)
            }
        }
    }

    // Süreç: every step newest first, its status as the pill in the status colours at the left, the time at the right (owner 2026-12-23)
    val steps = ApplicationStatuses.steps(app)
    if (steps.isNotEmpty()) {
        SectionCard(title = stringResource(R.string.appdetail_history)) {
            for (step in steps) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(stringResource(step.status.textRes()), step.status.pillKind(), modifier = Modifier.weight(1f, fill = false))
                    Text(
                        text = formatMoment(step.at, locale).orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.muted,
                        softWrap = false,
                        modifier = Modifier.padding(start = KursbulSpacing.s3),
                    )
                }
            }
        }
    }
}

/** The facts of the tryout or the decision in a tinted block (web Outcome). */
@Composable
private fun TintBox(tint: androidx.compose.ui.graphics.Color, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().background(tint.compositeOver(KursbulTheme.colors.surface), KursbulShapes.control).padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
        content = content,
    )
}

@Composable
private fun Answers(app: ApplicationDetail, forKurum: Boolean) {
    val locale = LocalConfiguration.current.locales[0]
    val a = app.applicant
    val name = listOf(a.firstName, a.lastName).filter { it.isNotBlank() }.joinToString(" ")
    FactRow(stringResource(R.string.appdetail_name), name)
    val birth = a.birthDate?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(it) }
    FactRow(stringResource(R.string.appdetail_birth_date), birth?.let { stringResource(R.string.appdetail_age_years, it, a.age) })
    FactRow(stringResource(R.string.appdetail_gender), a.gender?.let { stringResource(it.textRes()) })
    FactRow(stringResource(R.string.appdetail_grade), a.grade?.let { gradeText(it, androidx.compose.ui.platform.LocalResources.current) })
    FactRow(stringResource(R.string.appdetail_phone), a.phone?.let(::formatPhone))
    FactRow(
        stringResource(R.string.appdetail_made_by),
        stringResource(
            when (app.relationship) {
                ApplicationRelationship.SELF -> if (forKurum) R.string.pap_made_self else R.string.appdetail_made_self
                ApplicationRelationship.CHILD -> if (forKurum) R.string.pap_made_child else R.string.appdetail_made_child
                else -> if (forKurum) R.string.pap_made_other else R.string.appdetail_made_other
            },
        ),
    )
    app.guardian?.let { g ->
        FactRow(stringResource(R.string.appdetail_guardian_name), listOf(g.firstName, g.lastName).filter { it.isNotBlank() }.joinToString(" "))
        FactRow(stringResource(R.string.appdetail_guardian_phone), formatPhone(g.phone))
        FactRow(stringResource(R.string.appdetail_guardian_relationship), stringResource(g.relationship.textRes()))
    }
    FactRow(stringResource(R.string.appdetail_notes), app.notes)
    if (app.healthWarningsAcknowledged) {
        Text(text = stringResource(R.string.appdetail_warnings_ack), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
    }
}

/** 35.0 → "35", 35.5 → "35,5" (the locale's separator). */
private fun formatWeight(kg: Double): String =
    if (kg % 1.0 == 0.0) kg.toLong().toString() else String.format(java.util.Locale.getDefault(), "%.1f", kg)

@Composable
private fun ConfirmDialog(
    action: PendingAction,
    application: com.kursbul.app.feature.search.LoadState<ApplicationDetail>,
    busy: Boolean,
    vm: ApplicationDetailViewModel,
) {
    val colors = KursbulTheme.colors
    val course = (application as? com.kursbul.app.feature.search.LoadState.Ready)?.value?.courseName.orEmpty()
    val icon = when (action) {
        PendingAction.WITHDRAW -> R.drawable.ic_undo
        PendingAction.LEAVE -> R.drawable.ic_leave
        PendingAction.WITHDRAW_HEALTH -> R.drawable.ic_x_circle
    }
    val (title, text, confirm) = when (action) {
        PendingAction.WITHDRAW -> Triple(
            R.string.appdetail_withdraw_title,
            stringResource(R.string.appdetail_withdraw_text, course),
            R.string.appdetail_withdraw_confirm,
        )
        PendingAction.LEAVE -> Triple(
            R.string.appdetail_leave_title,
            stringResource(R.string.appdetail_leave_text, course),
            R.string.appdetail_leave_confirm,
        )
        PendingAction.WITHDRAW_HEALTH -> Triple(
            R.string.appdetail_health_withdraw_title,
            stringResource(R.string.appdetail_health_withdraw_text),
            R.string.appdetail_health_withdraw_confirm,
        )
    }
    AlertDialog(
        onDismissRequest = { if (!busy) vm.cancel() },
        containerColor = colors.raised,
        shape = KursbulShapes.card,
        title = { Text(text = stringResource(title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
        text = { Text(text = text, style = MaterialTheme.typography.bodyLarge, color = colors.ink) },
        confirmButton = {
            DialogButtons(stringResource(R.string.action_cancel), vm::cancel, cancelEnabled = !busy) {
                DangerButton(text = stringResource(confirm), onClick = vm::confirm, enabled = !busy, icon = icon, modifier = it)
            }
        },
    )
}
