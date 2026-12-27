package com.kursbul.app.feature.panel.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.panel.applications.CourseApplicationsTab
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.search.CourseText
import com.kursbul.app.feature.search.EnumTexts
import com.kursbul.app.feature.search.PriceFormat
import com.kursbul.app.feature.search.ageRangeText
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.feature.search.gradesText
import com.kursbul.app.feature.search.priceUnits
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.GoButton
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.PanelLocation
import com.kursbul.core.model.CourseStatus
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.DiscountType
import com.kursbul.core.model.LocationMode
import com.kursbul.core.model.Membership
import com.kursbul.core.model.PeriodType
import com.kursbul.core.model.ProviderCourse
import com.kursbul.core.panel.PanelFeature
import com.kursbul.core.panel.PlanAccess
import com.kursbul.app.feature.panel.space.CourseCalendarTab
import com.kursbul.app.feature.panel.space.CourseSpaceTab
import com.kursbul.app.feature.panel.members.CourseMembersTab
import com.kursbul.app.feature.panel.attendance.CourseAttendanceTab
import com.kursbul.app.feature.panel.dues.CourseDuesTab
import com.kursbul.core.model.BillingPeriod
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The tabs of one course (web CourseShellView `tabItems`); Üyeler, Yoklama and Aidat follow the plan. */
enum class CourseTab(val label: Int, val feature: PanelFeature? = null) {
    INFO(R.string.pc_tab_info),
    SCHEDULE(R.string.pc_tab_schedule),
    CALENDAR(R.string.pc_tab_calendar),
    APPLICATIONS(R.string.pc_tab_applications),
    MEMBERS(R.string.pc_tab_members, PanelFeature.STUDENT_MANAGEMENT),
    ATTENDANCE(R.string.pc_tab_attendance, PanelFeature.ATTENDANCE),
    DUES(R.string.pc_tab_dues, PanelFeature.DUES),
    SPACE(R.string.pc_tab_space),
    ;

    companion object {
        fun shownFor(m: Membership?): List<CourseTab> = entries.filter { it.feature == null || !PlanAccess.hides(m, it.feature) }
    }
}

/**
 * One course of the kurum (web CourseShellView, docs/tabs/panel-courses.md section 2): the name, the status line, the one main action that
 * fits the status (Yayınla; Başvuruya kapat / aç), the ⋯ menu (Kopyala, Taslağa al, Arşivle, Sil) and the tabs. Bilgiler and Program ve
 * ücret show the saved values; editing and the other tabs come in the next steps (5b form, 5c, 6).
 */
@Composable
fun PanelCourseScreen(
    providerId: String,
    courseId: String,
    membership: Membership?,
    onBack: () -> Unit,
    onOpenCopy: (String) -> Unit,
    onEdit: () -> Unit,
    /** Opens one application from the Başvurular tab. */
    onOpenApplication: (String) -> Unit = {},
    /** Opens the conversation a message from the Başvurular tab started. */
    onOpenConversation: (String) -> Unit = {},
    /** Opens one student from Üyeler, Yoklama and Aidat. */
    onOpenStudent: (String) -> Unit = {},
    /** A line handed over by the previous page (see [PanelCourseViewModel.showIncoming]), cleared with [onIncomingShown]. */
    incoming: String? = null,
    onIncomingShown: () -> Unit = {},
    /** The tab to open on (a kurum notification opens a join request on Üyeler); a tab the plan hides falls back to Bilgiler. */
    startTab: CourseTab = CourseTab.INFO,
    /** The yoklama or aidat record to open on that tab (a row of the student page). */
    openRow: String? = null,
    /** The student a payment is entered for ("Aidat gir" on the Aidat page): first in the course's Aidat list. */
    openStudent: String? = null,
) {
    val starterLimit = if (PlanAccess.isStarter(membership)) PlanAccess.STARTER_MAX_COURSES else null
    val vm = appViewModel(key = "panel-course-$courseId") { c, _ -> PanelCourseViewModel(providerId, courseId, c.providers, starterLimit) }
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(if (startTab in CourseTab.shownFor(membership)) startTab else CourseTab.INFO) }
    var confirm by remember { mutableStateOf<CourseAction?>(null) }
    // The Aidat tab's Kaydet stands at the foot of the page while something is ticked
    val saveBar = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    LaunchedEffect(incoming) {
        if (incoming != null) {
            vm.showIncoming(incoming)
            onIncomingShown()
        }
    }

    LaunchedEffect(state.openCopy, state.deleted) {
        state.openCopy?.let { vm.handled(); onOpenCopy(it) }
        if (state.deleted) { vm.handled(); onBack() }
    }

    val course = state.course
    PageFrame(
        header = { BackTitleRow(course?.name?.ifBlank { null } ?: stringResource(R.string.pc_unnamed), onBack) },
        quiet = true,
        footer = { saveBar.value?.invoke() },
    ) {
        when {
            state.loading -> LoadingBlock()
            state.notFound -> EmptyState(title = stringResource(R.string.pc_not_found_title), text = stringResource(R.string.pc_not_found_text), actionText = stringResource(R.string.pc_back_to_list), onAction = onBack)
            course == null -> ErrorState(title = stringResource(R.string.pc_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
            else -> {
                Header(course, busy = state.busy, onAction = { a -> if (a == CourseAction.ARCHIVE || a == CourseAction.DELETE) confirm = a else vm.run(a) })
                state.notice?.let { n ->
                    val text = if (n.arg != null) stringResource(n.text, n.arg) else stringResource(n.text)
                    MessageBox(kind = if (n.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = text, onClose = vm::clearNotice) {
                        if (n.reload) SecondaryButton(text = stringResource(R.string.pcf_reload_latest), onClick = vm::reload, fill = false)
                    }
                }
                if (course.onAdminHold) {
                    val note = course.adminHoldNote?.ifBlank { null }?.let { "\n" + stringResource(R.string.pc_hold_note, it) }.orEmpty()
                    MessageBox(kind = MessageKind.WARNING, text = stringResource(R.string.pc_hold_banner) + note)
                }
                if (course.courseStatus == CourseStatus.ARCHIVED) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.pc_archived_note))
                Tabs(CourseTab.shownFor(membership), tab, counts = mapOf(CourseTab.APPLICATIONS to state.newApplications, CourseTab.MEMBERS to state.pendingJoins), onSelect = { tab = it })
                when (tab) {
                    CourseTab.INFO, CourseTab.SCHEDULE -> {
                        if (course.courseStatus != CourseStatus.ARCHIVED) {
                            SecondaryButton(text = stringResource(R.string.pc_edit), onClick = onEdit, icon = R.drawable.ic_pencil)
                        }
                        if (tab == CourseTab.INFO) InfoTab(course, state.place) else ScheduleTab(course)
                    }
                    CourseTab.APPLICATIONS -> CourseApplicationsTab(providerId, courseId, course.name, onOpenApplication, onOpenConversation)
                    CourseTab.MEMBERS -> CourseMembersTab(providerId, courseId, archived = course.courseStatus == CourseStatus.ARCHIVED, course = course, onOpenStudent = onOpenStudent)
                    CourseTab.ATTENDANCE -> CourseAttendanceTab(providerId, course, canWrite = course.courseStatus != CourseStatus.ARCHIVED, openSession = openRow.takeIf { startTab == CourseTab.ATTENDANCE }, onOpenMembers = { tab = CourseTab.MEMBERS })
                    CourseTab.DUES -> CourseDuesTab(providerId, course, canWrite = course.courseStatus != CourseStatus.ARCHIVED, onOpenTab = { tab = it }, onOpenStudent = onOpenStudent, saveBar = saveBar, openRecord = openRow.takeIf { startTab == CourseTab.DUES }, wanted = openStudent)
                    CourseTab.SPACE -> CourseSpaceTab(
                        providerId, courseId,
                        eventsShown = !PlanAccess.hides(membership, PanelFeature.COURSE_SPACE_EVENTS),
                        canWrite = course.courseStatus != CourseStatus.ARCHIVED,
                    )
                    CourseTab.CALENDAR -> CourseCalendarTab(
                        providerId, course,
                        eventsShown = !PlanAccess.hides(membership, PanelFeature.COURSE_SPACE_EVENTS),
                        // the dues period: a paid monthly course on a plan with Aidat
                        duesShown = !PlanAccess.hides(membership, PanelFeature.DUES) && !course.free && course.billingPeriod == BillingPeriod.MONTHLY,
                    )
                }
            }
        }
    }

    val asked = confirm
    if (asked != null && course != null) {
        val name = course.name.ifBlank { stringResource(R.string.pc_unnamed) }
        val colors = KursbulTheme.colors
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = colors.raised,
            title = {
                Text(
                    text = stringResource(if (asked == CourseAction.DELETE) R.string.pc_delete_title else R.string.pc_archive_title, name),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
            },
            text = {
                Text(
                    text = stringResource(if (asked == CourseAction.DELETE) R.string.pc_delete_text else R.string.pc_archive_text) + " " + stringResource(R.string.cannot_undo),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.ink,
                )
            },
            confirmButton = {
                DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = { confirm = null }) { m ->
                    DangerButton(
                        text = stringResource(if (asked == CourseAction.DELETE) R.string.pc_delete else R.string.pc_archive),
                        icon = R.drawable.ic_x_circle,
                        onClick = { confirm = null; vm.run(asked) },
                        modifier = m,
                    )
                }
            },
        )
    }
}

/** Status pill and "Spor › Voleybol · Grup", the main action at full width and the ⋯ menu beside the status line. */
@Composable
private fun Header(course: ProviderCourse, busy: Boolean, onAction: (CourseAction) -> Unit) {
    val colors = KursbulTheme.colors
    val status = course.courseStatus
    var menu by remember { mutableStateOf(false) }
    D3Card(padding = androidx.compose.foundation.layout.PaddingValues(start = KursbulSpacing.s4, end = KursbulSpacing.s2, top = KursbulSpacing.s3, bottom = KursbulSpacing.s4)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        if (status != null) QuietPill(text = stringResource(status.textRes()), kind = status.pill())
        if (course.onAdminHold) QuietPill(text = stringResource(R.string.pc_hold), kind = PillKind.DANGER)
        if (course.hasActiveDiscount) DiscountPill()
        Text(text = typeLine(course), style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.weight(1f))
        Box {
            val more = stringResource(R.string.pc_more)
            IconButton(onClick = { menu = true }, enabled = !busy, modifier = Modifier.semantics { contentDescription = more }) {
                Text(text = "⋯", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = colors.raised) {
                val items = buildList {
                    add(CourseAction.DUPLICATE to R.string.pc_duplicate)
                    if (status == CourseStatus.PUBLISHED) add(CourseAction.UNPUBLISH to R.string.pc_unpublish)
                    if (status != CourseStatus.ARCHIVED) add(CourseAction.ARCHIVE to R.string.pc_archive)
                    add(CourseAction.DELETE to R.string.pc_delete)
                }
                items.forEach { (action, label) ->
                    DropdownMenuItem(
                        text = { Text(text = stringResource(label), style = MaterialTheme.typography.bodyLarge, color = if (action == CourseAction.DELETE) colors.error else colors.primaryText) },
                        onClick = { menu = false; onAction(action) },
                    )
                }
            }
        }
    }
    // the card keeps a narrow right edge for the ⋯ button; the main button lines up with the left edge
    val action = Modifier.padding(top = KursbulSpacing.s3, end = KursbulSpacing.s2)
    when {
        status == CourseStatus.DRAFT && !course.onAdminHold ->
            GoButton(text = stringResource(R.string.pc_publish), onClick = { onAction(CourseAction.PUBLISH) }, busy = busy, modifier = action)
        status == CourseStatus.PUBLISHED && course.acceptingApplications ->
            DangerButton(text = stringResource(R.string.pc_close_apps), onClick = { onAction(CourseAction.CLOSE_APPS) }, enabled = !busy, icon = R.drawable.ic_x_circle, modifier = action)
        status == CourseStatus.PUBLISHED ->
            PrimaryButton(text = stringResource(R.string.pc_open_apps), onClick = { onAction(CourseAction.OPEN_APPS) }, busy = busy, icon = R.drawable.ic_apply, modifier = action)
        else -> Unit
    }
    }
}

@Composable
private fun Tabs(tabs: List<CourseTab>, selected: CourseTab, counts: Map<CourseTab, Int>, onSelect: (CourseTab) -> Unit) {
    val colors = KursbulTheme.colors
    val row = androidx.compose.foundation.lazy.rememberLazyListState()
    // The chosen tab is never half off the edge; the one before it stays in sight
    androidx.compose.runtime.LaunchedEffect(selected, tabs) { row.animateScrollToItem((tabs.indexOf(selected) - 1).coerceAtLeast(0)) }
    LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        items(tabs, key = { it.name }) { t ->
            val on = t == selected
            Text(
                text = stringResource(t.label) + counts[t]?.takeIf { it > 0 }?.let { " $it" }.orEmpty(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (on) colors.onPrimary else colors.muted,
                modifier = Modifier
                    .background(if (on) colors.primary else colors.field, KursbulShapes.pill)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(t) })
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
            )
        }
    }
}

@Composable
private fun typeLine(course: ProviderCourse): String = courseKindLine(course.type, course.branch, course.customBranchName, course.lessonFormat)

/** Bilgiler: the saved values, in the web form's sections (Kurs, Kimler için, Nerede yapılıyor, Erişilebilirlik ve sağlık). */
@Composable
private fun InfoTab(course: ProviderCourse, place: PanelLocation?) {
    val english = currentLocale().language == "en"
    val res = LocalResources.current
    val none = stringResource(R.string.pc_f_none)
    val yes = stringResource(R.string.pc_f_yes)
    PanelGroupCard(title = stringResource(R.string.pc_sec_course), tone = PanelTone.EDUCATION) {
        Field(stringResource(R.string.pc_f_type), typeLine(course))
        Field(stringResource(R.string.pc_f_description), course.description?.ifBlank { null } ?: none)
        if (course.subBranches.isNotEmpty()) Field("", course.subBranches.mapNotNull { if (english) it.nameEn ?: it.nameTr else it.nameTr ?: it.nameEn }.joinToString(", "))
    }
    PanelGroupCard(title = stringResource(R.string.pc_sec_who), tone = PanelTone.SPORTS) {
        if (course.type == CourseType.EDUCATION) {
            Field(stringResource(R.string.pc_f_grades), gradesText(course.allGradeLevels, course.gradeMin, course.gradeMax, res).ifBlank { none })
        } else {
            Field(stringResource(R.string.pc_f_ages), ageRangeText(course.ageMin, course.ageMax, res).ifBlank { none })
        }
        EnumTexts.gender(course.gender)?.let { Field(stringResource(R.string.pc_f_gender), stringResource(it)) }
        course.level?.let { l -> EnumTexts.level(l)?.let { Field(stringResource(R.string.pc_f_level), stringResource(it)) } }
        val trial = listOfNotNull(
            stringResource(R.string.pc_f_tryout_required).takeIf { course.tryoutRequired },
            stringResource(R.string.pc_f_free_trial).takeIf { course.freeTrial },
        )
        Field(stringResource(R.string.pc_f_tryout), trial.joinToString(" · ").ifBlank { none })
        if (course.para) Field(stringResource(R.string.pcf_para), yes)
        if (course.healthReportRequired) Field(stringResource(R.string.pc_f_health_report), yes)
    }
    PanelGroupCard(title = stringResource(R.string.pc_sec_place), tone = PanelTone.CRAFTS) {
        val mode = if (course.locationMode == LocationMode.VENUE) stringResource(R.string.pc_venue) else EnumTexts.placeMode(course.locationMode)?.let { stringResource(it) }
        Field(stringResource(R.string.pc_f_mode), mode ?: none)
        if (place != null) Field(stringResource(R.string.pcf_venue), listOf(place.label?.ifBlank { null } ?: stringResource(R.string.ploc_unnamed), place.districtName).filter { it.isNotBlank() }.joinToString(" · "))
    }
    PanelGroupCard(title = stringResource(R.string.pc_sec_access), tone = PanelTone.MUSIC) {
        EnumTexts.courseApproach(course.disabilityApproach)?.let { Field(stringResource(R.string.pc_f_approach), stringResource(it)) }
        if (course.disabilityTypes.isNotEmpty()) {
            Field("", course.disabilityTypes.mapNotNull { t -> EnumTexts.disability(t)?.let { res.getString(it) } }.joinToString(", "))
        }
        course.disabilityOtherText?.ifBlank { null }?.let { Field(stringResource(R.string.pcf_disability_other), it) }
        course.adaptationsText?.ifBlank { null }?.let { Field(stringResource(R.string.pcf_adaptations), it) }
        if (course.companionAllowed == true) Field(stringResource(R.string.pcf_companion), yes)
        course.healthWarnings?.ifBlank { null }?.let { Field(stringResource(R.string.pcf_health_warnings), it) }
        val instructors = listOfNotNull(course.instructorCount?.toString(), course.instructorNames?.ifBlank { null }).joinToString(" · ")
        Field(stringResource(R.string.pc_f_instructors), instructors.ifBlank { none })
    }
}

/** Program ve ücret: period and dates, the weekly lessons, capacity, the price with its discount, equipment and other fees. */
@Composable
private fun ScheduleTab(course: ProviderCourse) {
    val res = LocalResources.current
    val locale = currentLocale()
    val units = priceUnits()
    val none = stringResource(R.string.pc_f_none)
    fun date(d: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(d)
    PanelGroupCard(title = stringResource(R.string.pc_sec_period), tone = PanelTone.EDUCATION) {
        EnumTexts.period(course.periodType)?.let { Field(stringResource(R.string.pc_f_period), stringResource(it)) }
        if (course.periodType != PeriodType.ALL_YEAR && (course.startDate != null || course.endDate != null)) {
            Field(stringResource(R.string.pc_f_dates), listOfNotNull(course.startDate, course.endDate).joinToString(" – ") { date(it) })
        }
        val days = res.getStringArray(R.array.days_long)
        val lessons = CourseText.lessons(course.scheduleSlots).joinToString("\n") { (day, time) -> "${days.getOrElse(day - 1) { "" }} $time" }
        Field(stringResource(R.string.pc_f_slots), lessons.ifBlank { none })
        Field(stringResource(R.string.pc_f_capacity), course.capacity?.toString() ?: none)
    }
    PanelGroupCard(title = stringResource(R.string.pc_sec_price), tone = PanelTone.SPORTS) {
        val amount = course.priceAmount
        val price = when {
            course.free -> stringResource(R.string.pc_f_free)
            amount != null -> PriceFormat.withPeriod(amount, course.currency, course.billingPeriod, locale, units)
            else -> none
        }
        Field(stringResource(R.string.pc_f_price), price)
        val discounted = course.discountedPriceAmount
        if (!course.free && course.discountType != null && course.discountValue != null) {
            val value = course.discountValue ?: 0.0
            val what = if (course.discountType == DiscountType.PERCENT) "%" + java.text.NumberFormat.getNumberInstance(locale).format(value) else PriceFormat.money(value, course.currency, locale)
            val now = discounted?.let { " → " + PriceFormat.withPeriod(it, course.currency, course.billingPeriod, locale, units) }.orEmpty()
            val until = course.discountEndsAt?.let { " (${date(it)})" }.orEmpty()
            Field(stringResource(R.string.pc_f_discount), what + now + until)
        }
        course.priceNotes?.ifBlank { null }?.let { Field(stringResource(R.string.pc_f_price_notes), it) }
    }
    PanelGroupCard(title = stringResource(R.string.pc_sec_equipment), tone = PanelTone.CRAFTS) {
        val equipment = if (!course.equipmentNeeded) stringResource(R.string.pc_f_equipment_none) else listOfNotNull(course.equipmentDescription, course.equipmentCostNote).joinToString(" · ").ifBlank { stringResource(R.string.pc_f_yes) }
        Field(stringResource(R.string.pc_f_equipment), equipment)
        val how = listOfNotNull(
            stringResource(R.string.pcf_equipment_provided).takeIf { course.equipmentProvided },
            stringResource(R.string.pcf_equipment_buy).takeIf { course.equipmentBuy },
            stringResource(R.string.pcf_equipment_rent).takeIf { course.equipmentRent },
        )
        if (course.equipmentNeeded && how.isNotEmpty()) Field(stringResource(R.string.pcf_equipment_how), how.joinToString(" · "))
        Field(stringResource(R.string.pc_f_other_fees), if (course.hasOtherFees) course.otherFees.joinToString(", ").ifBlank { none } else none)
    }
}

/** A label and its value, one under the other (the web read view of a form field). An empty label shows the value alone. */
@Composable
private fun Field(label: String, value: String, valueColor: Color = KursbulTheme.colors.ink) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = KursbulSpacing.s1)) {
        if (label.isNotEmpty()) Text(text = label, style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = valueColor)
    }
}
