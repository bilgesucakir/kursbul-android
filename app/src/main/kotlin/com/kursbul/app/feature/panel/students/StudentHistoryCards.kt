package com.kursbul.app.feature.panel.students

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.R
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.ToneTile
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.panel.dues.periodWords
import com.kursbul.app.feature.search.PriceFormat
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.EquipmentLoan

/** Where a row of the student's history leads. */
class StudentLinks(
    val onCourse: (courseId: String) -> Unit,
    val onAttendance: (courseId: String, sessionId: String) -> Unit,
    val onDues: (courseId: String, recordId: String) -> Unit,
    /** [loanId] opens Geri al for that loan. */
    val onEquipment: (itemId: String, loanId: String?) -> Unit,
)

@Composable
private fun Muted(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)

@Composable
private fun Strong(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink, modifier = modifier)

@Composable
private fun RowBox(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    modifier = Modifier
        .fillMaxWidth()
        .background(KursbulTheme.colors.field, KursbulShapes.card)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(KursbulSpacing.s4),
    content = content,
)

@Composable
private fun TitleWithPill(title: String, pill: String, kind: PillKind) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    modifier = Modifier.fillMaxWidth(),
) {
    Strong(title, Modifier.weight(1f))
    QuietPill(text = pill, kind = kind)
}

@Composable
private fun <T> SectionBody(section: Section<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    val data = section.data
    when {
        section.failed -> ErrorState(title = stringResource(R.string.phis_load_error), detail = section.error?.text().orEmpty(), onRetry = onRetry)
        data == null -> LoadingBlock()
        else -> content(data)
    }
}

/** [courses] are the student's own courses, for the filter. */
@Composable
internal fun AttendanceCard(state: StudentHistoryState, courses: List<Pair<String, String>>, vm: StudentHistoryViewModel, links: StudentLinks) {
    PanelGroupCard(title = stringResource(R.string.space_attendance), tone = PanelTone.SPORTS) {
        if (courses.isNotEmpty()) {
            LabeledDropdown(
                label = stringResource(R.string.pstu_course),
                options = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + courses,
                selected = state.filter.courseId,
                onSelect = { id -> vm.filter { it.copy(courseId = id) } },
            )
            DateField(label = stringResource(R.string.phis_from), value = state.filter.from, onChange = { v -> vm.filter { it.copy(from = v) } }, invalid = state.rangeError != null, clearable = true, max = today())
            DateField(label = stringResource(R.string.phis_to), value = state.filter.to, onChange = { v -> vm.filter { it.copy(to = v) } }, clearable = true, max = today(), error = state.rangeError?.let { stringResource(it) })
        }
        SectionBody(state.attendance, onRetry = { vm.attendancePage(state.attendance.data?.page ?: 0) }) { d ->
            if (d.summary.sessionCount > 0) Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                ToneTile(stringResource(R.string.space_attendance), d.summary.sessionCount.toString(), PanelTone.EDUCATION, Modifier.weight(1f))
                ToneTile(stringResource(R.string.pat_came), d.summary.presentCount.toString(), PanelTone.SPORTS, Modifier.weight(1f))
                ToneTile(stringResource(R.string.pat_missed), d.summary.absentCount.toString(), PanelTone.ART, Modifier.weight(1f))
            }
            if (d.items.isEmpty()) {
                Muted(stringResource(if (state.applied.active) R.string.phis_attendance_empty_filter else R.string.phis_attendance_empty))
            } else {
                for (i in d.items) {
                    RowBox(onClick = { links.onAttendance(i.courseId, i.sessionId) }) {
                        TitleWithPill(
                            title = "${day(i.heldDate)} ${i.heldTime.take(5)}",
                            pill = stringResource(if (i.present) R.string.pat_came else R.string.pat_missed),
                            kind = if (i.present) PillKind.SUCCESS else PillKind.DANGER,
                        )
                        Muted(i.courseName)
                        i.note?.takeIf { it.isNotBlank() }?.let { Muted(stringResource(R.string.phis_note, it)) }
                    }
                }
                if (d.totalPages > 1) PagerNav(current = d.page + 1, total = d.totalPages, onPage = { vm.attendancePage(it - 1) })
            }
        }
    }
}

@Composable
internal fun DuesHistoryCard(state: StudentHistoryState, vm: StudentHistoryViewModel, links: StudentLinks) {
    val locale = LocalConfiguration.current.locales[0]
    PanelGroupCard(title = stringResource(R.string.panel_dues), tone = PanelTone.MUSIC) {
        Muted(stringResource(R.string.phis_dues_intro))
        SectionBody(state.dues, onRetry = { vm.duesPage(state.dues.data?.page ?: 0) }) { d ->
            if (d.items.isEmpty()) Muted(stringResource(R.string.phis_dues_empty))
            for (r in d.items) {
                val cancelled = r.status == "CANCELLED"
                RowBox(onClick = { links.onDues(r.courseId, r.id) }) {
                    TitleWithPill(
                        title = r.courseName,
                        pill = stringResource(if (cancelled) R.string.pdu_status_cancelled else R.string.pdp_paid),
                        kind = if (cancelled) PillKind.DANGER else PillKind.SUCCESS,
                    )
                    Muted(periodWords(r.billingPeriod, r.periodStart, r.periodLabel))
                    Text(PriceFormat.money(r.amount, "TRY", locale), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
                    Muted(stringResource(R.string.phis_paid_on, day(r.paidOn)))
                }
            }
            if (d.totalPages > 1) PagerNav(current = d.page + 1, total = d.totalPages, onPage = { vm.duesPage(it - 1) })
        }
    }
}

/** [canWrite] is the EQUIPMENT plan feature: Geri al. */
@Composable
internal fun EquipmentHistoryCard(state: StudentHistoryState, canWrite: Boolean, vm: StudentHistoryViewModel, links: StudentLinks) {
    PanelGroupCard(title = stringResource(R.string.panel_equipment), tone = PanelTone.CRAFTS) {
        SectionBody(state.equipment, onRetry = vm::loadEquipment) { e ->
            Strong(stringResource(R.string.phis_held_now, e.held))
            if (e.open.isEmpty() && e.past.isEmpty()) Muted(stringResource(R.string.phis_equipment_none))
            for (l in e.open) OpenLoan(l, canWrite, links)
            if (e.past.isNotEmpty()) Strong(stringResource(R.string.psp_past))
            for (l in e.past) {
                RowBox(onClick = { links.onEquipment(l.itemId, null) }) {
                    val gone = l.status == "GIVEN_AWAY"
                    TitleWithPill(l.itemName, stringResource(if (gone) R.string.phis_given_away else R.string.phis_returned), if (gone) PillKind.NEUTRAL else PillKind.SUCCESS)
                    Muted(stringResource(R.string.phis_quantity, l.quantity))
                    Muted(stringResource(R.string.peq_given_line, day(l.givenOn)))
                    l.returnedOn?.let { Muted(stringResource(R.string.phis_returned_on, day(it))) }
                }
            }
            if (e.hasMore) SecondaryButton(text = stringResource(R.string.phis_more), onClick = vm::moreEquipment, enabled = !state.moreBusy)
            Muted(stringResource(R.string.phis_give_hint))
        }
    }
}

@Composable
private fun OpenLoan(l: EquipmentLoan, canWrite: Boolean, links: StudentLinks) = RowBox(onClick = { links.onEquipment(l.itemId, null) }) {
    TitleWithPill(l.itemName, stringResource(if (l.overdue) R.string.peq_overdue else R.string.phis_with_student), if (l.overdue) PillKind.DANGER else PillKind.INFO)
    Muted(stringResource(R.string.peq_outstanding, l.outstandingQuantity))
    Muted(stringResource(R.string.peq_given_line, day(l.givenOn)))
    l.expectedBackOn?.let { Muted(stringResource(R.string.peq_expected, day(it))) }
    if (canWrite && l.returnable) SecondaryButton(text = stringResource(R.string.peq_take_back), onClick = { links.onEquipment(l.itemId, l.id) }, icon = R.drawable.ic_undo, fill = false)
}
