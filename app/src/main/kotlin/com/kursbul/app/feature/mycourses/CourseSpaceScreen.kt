package com.kursbul.app.feature.mycourses

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading

import androidx.compose.ui.semantics.semantics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.FieldBlock
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.iconRes
import com.kursbul.app.ui.components.typeColor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.formatMoment
import com.kursbul.app.feature.search.BackChip
import com.kursbul.app.feature.search.CourseText
import com.kursbul.app.feature.search.PriceFormat
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandLead
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType
import com.kursbul.core.model.Account
import com.kursbul.core.model.CourseDues
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.DuesDue
import com.kursbul.core.model.DuesPayment
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * The kurs alanı of one course (web MyCourseSpaceView): the band with the course, its kurum and who it is for; the parts as chips (Duyurular,
 * Etkinlikler with Yaklaşan / Geçmiş, Program, Yoklama, Aidat) with "Daha fazla göster" on the lists; then the actions (Kursa git, Kuruma mesaj,
 * Kurstan ayrıl). Pull to refresh. After leaving, [onLeft] goes back to Kurslarım.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseSpaceScreen(
    account: Account,
    courseId: String,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenProvider: (String) -> Unit,
    onMessage: (String) -> Unit,
    onLeft: () -> Unit,
    initialView: SpaceView = SpaceView.PROGRAM,
) {
    val vm = appViewModel(key = "space-${account.id}-$courseId") { c, _ ->
        CourseSpaceViewModel(account.id, courseId, c.myCourses, c.catalog, c.applications, initialView)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LaunchedEffect(state.left) { if (state.left) onLeft() }
    val lift = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)
    val side = Modifier.padding(horizontal = KursbulSpacing.s4)
    val head = state.head

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize().background(colors.bg)) {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            item(key = "band") {
                Band {
                    BackChip(onBack)
                    if (head != null) {
                        // As on the web: the type pill, the course name (opens the course page) and the kurum (opens its page)
                        // "Kurs alanı" is the main title (owner 2026-12-23), then the course name, then the kurum; web the same
                        BandTitle(stringResource(R.string.space_label))
                        Text(
                            text = head.courseName,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                            color = colors.onBand,
                            modifier = Modifier.semantics { heading() }.clickable(role = Role.Button, onClickLabel = stringResource(R.string.space_open_course)) { onOpenCourse(courseId) },
                        )
                        val providerId = state.providerId
                        Text(
                            text = head.providerName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.onBand,
                            modifier = if (providerId != null) Modifier.clickable(role = Role.Button) { onOpenProvider(providerId) } else Modifier,
                        )
                        val others = state.rows.orEmpty().filter { it.isForOther(account.firstName, account.lastName) }
                        if (others.isNotEmpty()) BandLead(stringResource(R.string.mycourses_for_other, others.joinToString(", ") { it.applicantName }))
                        // The type pill under the kurum and the "için" line (owner 2026-12-23), web the same
                        SpaceTypePill(head.courseType)
                        // Ages (or grades), lesson format and level, as the web `audience` line
                        val resources = androidx.compose.ui.platform.LocalResources.current
                        val card = state.courseCard
                        val audience = listOfNotNull(
                            card?.takeIf { it.type != com.kursbul.core.model.CourseType.UNKNOWN }?.let { com.kursbul.app.feature.search.agesText(it, resources) },
                            com.kursbul.app.feature.search.EnumTexts.format(head.lessonFormat)?.let { stringResource(it) },
                            card?.level?.let { l -> com.kursbul.app.feature.search.EnumTexts.level(l)?.let { stringResource(it) } },
                        ).filter { it.isNotBlank() }.joinToString(", ")
                        if (audience.isNotEmpty()) Text(audience, style = MaterialTheme.typography.bodyMedium, color = colors.onBandSoft)
                    }
                }
            }
            // The parts rise over the band, the chosen one blue (web .seg)
            if (head != null) item(key = "tabs") { ViewChips(selected = state.view, onSelect = vm::show, modifier = Modifier.pullUp(KursbulSpacing.overlap)) }
            when {
                state.headError != null -> item(key = "error") {
                    D3Card(modifier = lift) { ErrorState(title = stringResource(R.string.space_load_error), detail = state.headError?.text().orEmpty(), onRetry = vm::retry) }
                }
                state.notFound -> item(key = "notfound") {
                    D3Card(modifier = lift) {
                        EmptyState(
                            title = stringResource(R.string.space_not_found_title),
                            text = stringResource(R.string.space_not_found_text),
                            actionText = stringResource(R.string.space_back),
                            onAction = onBack,
                        )
                    }
                }
                head == null -> item(key = "loading") { D3Card(modifier = lift) { LoadingBlock() } }
                else -> {
                    item(key = "part") {
                        Column(modifier = side, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                            when (state.view) {
                                SpaceView.ANNOUNCEMENTS -> PartView(state.announcements, vm::retryPart) { list ->
                                    if (list.isEmpty()) {
                                        EmptyCard(R.string.space_no_announcements)
                                    } else {
                                        for (a in list) {
                                            D3Card {
                                                if (a.pinned) StatusPill(stringResource(R.string.space_pinned), PillKind.WARNING)
                                                Text(a.title, style = MaterialTheme.typography.titleLarge.copy(fontSize = KursbulType.cardTitle, fontWeight = FontWeight.Black), color = colors.ink)
                                                Text(a.body, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.padding(top = KursbulSpacing.s1))
                                                formatMoment(a.createdAt, LocalConfiguration.current.locales[0])?.let {
                                                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted, modifier = Modifier.padding(top = KursbulSpacing.s1))
                                                }
                                            }
                                        }
                                        LoadMore(hasMore = state.announcementsMore, loaded = list.size, state = state.more, onMore = vm::loadMore)
                                    }
                                }
                                SpaceView.EVENTS -> {
                                    WhenSwitch(past = state.pastEvents, onPast = vm::showPast)
                                    PartView(state.events, vm::retryPart) { list ->
                                        if (list.isEmpty()) {
                                            EmptyCard(if (state.pastEvents) R.string.space_no_past else R.string.space_no_upcoming)
                                        } else {
                                            for (e in list) EventCard(e)
                                            LoadMore(hasMore = state.eventsMore, loaded = list.size, state = state.more, onMore = vm::loadMore)
                                        }
                                    }
                                }
                                SpaceView.PROGRAM -> PartView(state.schedule, vm::retryPart) { data ->
                                    ProgramWeek(
                                        data = data,
                                        attendance = (state.attendance as? Part.Ready)?.value,
                                        courseType = head.courseType,
                                        monday = state.monday,
                                        today = state.today,
                                        onWeek = vm::goWeek,
                                    )
                                }
                                SpaceView.ATTENDANCE -> PartView(state.attendance, vm::retryPart) { a ->
                                    if (a.students.isEmpty()) {
                                        EmptyCard(R.string.space_no_student)
                                    } else {
                                        for (s in a.students) {
                                            val title = if (a.students.size > 1) listOf(s.firstName, s.lastName).joinToString(" ").trim() else stringResource(R.string.space_att_title)
                                            SectionCard(title = title) {
                                                val held = s.summary.sessionCount
                                                val rate = if (held > 0) s.summary.presentCount * 100 / held else 0
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                                                    verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                                                    itemVerticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    StatusPill(stringResource(R.string.space_att_present, s.summary.presentCount), PillKind.SUCCESS)
                                                    StatusPill(stringResource(R.string.space_att_absent, s.summary.absentCount), PillKind.DANGER)
                                                    if (held > 0) Text(stringResource(R.string.space_att_rate, rate), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Black), color = colors.ink)
                                                }
                                                if (held > 0) {
                                                    // The green meter (its number is written above it)
                                                    Box(Modifier.fillMaxWidth().height(10.dp).background(colors.field, KursbulShapes.pill)) {
                                                        Box(Modifier.fillMaxWidth(rate / 100f).height(10.dp).background(colors.typeSports, KursbulShapes.pill))
                                                    }
                                                }
                                                if (s.sessions.isEmpty()) {
                                                    Text(stringResource(R.string.space_att_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                                                }
                                                for (session in s.sessions) FieldBlock(shape = KursbulShapes.control) {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            "${day(session.heldDate)} ${CourseText.hhmm(session.heldTime)}".trim(),
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold),
                                                            color = colors.ink,
                                                        )
                                                        StatusPill(
                                                            stringResource(if (session.present) R.string.space_present else R.string.space_absent),
                                                            if (session.present) PillKind.SUCCESS else PillKind.DANGER,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                SpaceView.DUES -> PartView(state.dues, vm::retryPart) { d -> DuesView(d) }
                            }
                        }
                    }
                    item(key = "actions") {
                        SectionCard(title = stringResource(R.string.space_actions), accent = colors.typeSports, modifier = side) {
                            // Web side card: Mesaj gönder full width in the Spor green; Kurstan ayrıl a coral-tinted pill; the note for a kurum-entered row
                            PillAction(
                                text = stringResource(R.string.space_message),
                                icon = R.drawable.ic_send,
                                fill = colors.typeSports,
                                ink = colors.onType,
                                onClick = { onMessage(courseId) },
                            )
                            if (state.leavable.isNotEmpty()) {
                                PillAction(
                                    text = stringResource(R.string.space_leave),
                                    icon = R.drawable.ic_leave,
                                    fill = colors.typeArt.copy(alpha = 0.16f),
                                    ink = colors.saved,
                                    enabled = !state.busy,
                                    onClick = vm::askLeave,
                                )
                            }
                            if (state.hasEnrolment) {
                                Text(stringResource(R.string.space_leave_contact), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                            }
                        }
                    }
                    item(key = "end") { Box(Modifier.padding(bottom = KursbulSpacing.s4)) }
                }
            }
        }
    }

    if (state.leaving) {
        AlertDialog(
            onDismissRequest = vm::dismissLeave,
            containerColor = colors.raised,
            titleContentColor = colors.ink,
            textContentColor = colors.muted,
            shape = KursbulShapes.card,
            title = { Text(stringResource(R.string.space_leave_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    Text(stringResource(R.string.space_leave_text, head?.courseName.orEmpty()), style = MaterialTheme.typography.bodyLarge)
                    if (state.leavable.size > 1) {
                        Text(stringResource(R.string.space_leave_who), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                        Column(Modifier.selectableGroup()) {
                            for (row in state.leavable) {
                                val id = row.applicationId ?: continue
                                Row(
                                    modifier = Modifier.fillMaxWidth().selectable(selected = state.leaveFor == id, role = Role.RadioButton, onClick = { vm.chooseLeave(id) }),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = state.leaveFor == id, onClick = null)
                                    Text(row.applicantName, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                                }
                            }
                        }
                    }
                    state.leaveError?.let { MessageBox(MessageKind.ERROR, it.text()) }
                }
            },
            confirmButton = {
                DialogButtons(stringResource(R.string.action_cancel), vm::dismissLeave, cancelEnabled = !state.busy) {
                    DangerButton(
                        text = stringResource(if (state.busy) R.string.action_working else R.string.space_leave_confirm),
                        onClick = vm::leave,
                        enabled = !state.busy && state.leaveFor != null,
                        icon = R.drawable.ic_leave,
                        modifier = it,
                    )
                }
            },
        )
    }
}

/** The parts as pills under the band, sideways; the chosen one is blue. */
@Composable
private fun ViewChips(selected: SpaceView, onSelect: (SpaceView) -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val names = mapOf(
        SpaceView.ANNOUNCEMENTS to R.string.space_announcements,
        SpaceView.EVENTS to R.string.space_events,
        SpaceView.PROGRAM to R.string.space_program,
        SpaceView.ATTENDANCE to R.string.space_attendance,
        SpaceView.DUES to R.string.space_dues,
    )
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = KursbulSpacing.s4),
        modifier = modifier.selectableGroup(),
    ) {
        items(SpaceView.entries, key = { it.name }) { v ->
            val on = v == selected
            Text(
                text = stringResource(names.getValue(v)),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (on) colors.onPrimary else colors.ink,
                modifier = Modifier
                    .background(if (on) colors.primary else colors.surface, KursbulShapes.pill)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(v) })
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
            )
        }
    }
}

/** Yaklaşan / Geçmiş for the events. */
@Composable
private fun WhenSwitch(past: Boolean, onPast: (Boolean) -> Unit) {
    val colors = KursbulTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.selectableGroup()) {
        for ((value, label) in listOf(false to R.string.space_upcoming, true to R.string.space_past)) {
            val on = value == past
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (on) colors.onPrimary else colors.ink,
                modifier = Modifier
                    .background(if (on) colors.primary else colors.surface, KursbulShapes.pill)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onPast(value) })
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
            )
        }
    }
}

@Composable
private fun <T> PartView(part: Part<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when (part) {
        Part.Loading -> D3Card { LoadingBlock() }
        is Part.Failed -> D3Card { ErrorState(title = stringResource(R.string.space_part_error), detail = part.error.text(), onRetry = onRetry) }
        is Part.Ready -> content(part.value)
    }
}

@Composable
private fun EmptyCard(text: Int) {
    D3Card { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted) }
}

@Composable
private fun EventCard(e: CourseEvent) {
    val istanbul = java.time.ZoneId.of("Europe/Istanbul")
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val context = androidx.compose.ui.platform.LocalContext.current
    D3Card {
      Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
        // The date block on the left (web `.date`): the day big, the short month under it, in Istanbul time
        DateBlock(e.startsAt, locale)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Text(e.title, style = MaterialTheme.typography.titleLarge.copy(fontSize = KursbulType.cardTitle, fontWeight = FontWeight.Black), color = colors.ink)
        // As the web formatEventRange: the same day shows only the end time
        val start = formatMoment(e.startsAt, locale, istanbul)
        val startDay = e.startsAt?.atZone(istanbul)?.toLocalDate()
        val sameDay = startDay != null && startDay == e.endsAt?.atZone(istanbul)?.toLocalDate()
        val end = if (sameDay) e.endsAt?.atZone(istanbul)?.toLocalTime()?.let { java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(locale).format(it) } else formatMoment(e.endsAt, locale, istanbul)
        start?.let { Text(if (end != null) "$it – $end" else it, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink) }
        e.place?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.mycourses_place, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
        e.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.padding(top = KursbulSpacing.s1)) }
        // Only http(s) links open (the kurum writes them)
        e.linkUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }?.let { link ->
            QuietButton(text = stringResource(R.string.space_open_link), onClick = { openInBrowser(context, link) })
        }
      }
      }
    }
}

/** The navy date block of an event (web `.date`): the day big, the short month under it, in Istanbul time. The words beside it hold the date for screen readers. */
@Composable
internal fun DateBlock(at: java.time.Instant?, locale: Locale) {
    val colors = KursbulTheme.colors
    val day = at?.atZone(java.time.ZoneId.of("Europe/Istanbul")) ?: return
    Column(
        modifier = Modifier.size(52.dp).background(colors.band, KursbulShapes.control).clearAndSetSemantics { },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = colors.onBand)
        Text(
            day.month.getDisplayName(java.time.format.TextStyle.SHORT, locale),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.onBand,
        )
    }
}

@Composable
private fun DuesView(d: CourseDues) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    SectionCard(title = stringResource(R.string.space_dues_period)) {
        val price = d.priceAmount
        Text(
            when {
                d.courseFree -> stringResource(R.string.space_dues_free)
                price == null -> stringResource(R.string.space_dues_no_price)
                else -> PriceFormat.money(price, d.currency, locale)
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.ink,
        )
        val from = d.reminder.startDay
        val to = d.reminder.endDay
        if (d.reminder.enabled && from != null && to != null) {
            Text(stringResource(R.string.space_dues_reminder, from, to), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
    }
    if (d.students.isEmpty() && !d.courseFree) EmptyCard(R.string.space_no_student)
    for (s in d.students) {
        val name = listOf(s.firstName, s.lastName).joinToString(" ").trim()
        // One card per student, its parts under small headings (web dues-student)
        val parts: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            s.paidUntil?.let { Text(stringResource(R.string.space_dues_paid_until, day(it)), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) }
            if (d.billingPeriod !in NO_DUE_LIST) {
                SubTitle(stringResource(R.string.space_dues_due))
                if (s.due.isEmpty()) StatusPill(stringResource(R.string.space_dues_none), PillKind.SUCCESS)
                for (due in s.due) DueRow(due, d.currency, locale)
            }
            SubTitle(stringResource(R.string.space_dues_history))
            if (s.payments.isEmpty()) Text(stringResource(R.string.space_dues_history_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            for (p in s.payments) PaymentRow(p, d.currency, locale)
        }
        if (d.students.size > 1) SectionCard(title = name, content = parts) else D3Card { Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), content = parts) }
    }
    if (d.students.isNotEmpty()) Text(stringResource(R.string.space_dues_note), style = MaterialTheme.typography.bodySmall, color = colors.muted, modifier = Modifier.padding(horizontal = KursbulSpacing.s2))
}

/** A course paid per term or per lesson has no list of what is due (web `showDueList`). */
private val NO_DUE_LIST = setOf("PER_TERM", "PER_SESSION")

@Composable
private fun SubTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = KursbulTheme.colors.ink, modifier = Modifier.padding(top = KursbulSpacing.s1).semantics { heading() })
}

/** What is still to pay stands out: a yellow tint and bar, coral when late (web `.row.due`). */
@Composable
private fun DueRow(due: DuesDue, currency: String?, locale: Locale) {
    val colors = KursbulTheme.colors
    val bar = if (due.overdue) colors.typeArt else colors.typeMusic
    val tint = bar.copy(alpha = if (due.overdue) 0.16f else 0.14f).compositeOver(colors.field)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KursbulShapes.control)
            .background(tint)
            .drawBehind { drawRect(bar, size = androidx.compose.ui.geometry.Size(5.dp.toPx(), size.height)) }
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(period(due.periodStart, due.periodEnd), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink)
            due.dueDate?.let { Text(stringResource(R.string.space_dues_due_by, day(it)), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(PriceFormat.money(due.amount, currency, locale), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = if (due.overdue) colors.saved else colors.ink)
            if (due.overdue) StatusPill(stringResource(R.string.space_dues_overdue), PillKind.DANGER)
        }
    }
}

/** Whole months by their names ("Mart 2026 – Mayıs 2026"), other periods by their days. */
@Composable
private fun paidPeriod(p: DuesPayment): String {
    val start = p.periodStart
    val end = p.periodEnd
    if (start == null || end == null || !com.kursbul.core.panel.DuesRules.wholeMonths(start, end)) return period(start, end)
    val format = DateTimeFormatter.ofPattern("LLLL yyyy", LocalConfiguration.current.locales[0])
    return listOf(start, end).map { LocalDate.parse(it).format(format) }.distinct().joinToString(" – ")
}

@Composable
private fun PaymentRow(p: DuesPayment, currency: String?, locale: Locale) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.control).padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.periodLabel ?: paidPeriod(p), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            Text(stringResource(R.string.space_dues_paid_on, day(p.paidOn)), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Text(PriceFormat.money(p.amount, currency, locale), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Black), color = colors.ink)
    }
}

/** "2026-12-23" as the person's medium date; anything else as it is. */
@Composable
private fun day(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    val locale = LocalConfiguration.current.locales[0]
    return runCatching { LocalDate.parse(iso.take(10)).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }.getOrDefault(iso)
}

@Composable
private fun period(start: String?, end: String?): String = listOf(day(start), day(end)).filter { it.isNotBlank() }.joinToString(" – ")

/** The type pill above the course name on the band (web `.type-pill`): the type colour, its icon and its name. */
@Composable
private fun SpaceTypePill(type: com.kursbul.core.model.CourseType) {
    val colors = KursbulTheme.colors
    val name = com.kursbul.app.feature.search.EnumTexts.type(type) ?: return
    Row(
        modifier = Modifier.background(colors.typeColor(type), KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        type.iconRes()?.let { Icon(painterResource(it), contentDescription = null, tint = colors.onType, modifier = Modifier.size(KursbulSpacing.typeDotIcon)) }
        Text(stringResource(name), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.onType)
    }
}

/** A full-width round button of the side card, in its own colours (web `.acts .btn`, `.act-list .btn`). */
@Composable
internal fun PillAction(text: String, @androidx.annotation.DrawableRes icon: Int, fill: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color, onClick: () -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(fill, KursbulShapes.pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = KursbulSpacing.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2, Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = ink)
    }
}
