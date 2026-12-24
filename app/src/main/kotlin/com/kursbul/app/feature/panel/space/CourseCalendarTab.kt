package com.kursbul.app.feature.panel.space

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.SpaceStaff
import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.DuesReminder
import com.kursbul.core.model.ProviderCourse
import com.kursbul.core.panel.CourseCalendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class CalendarState(
    val month: YearMonth,
    val selected: LocalDate,
    val announcements: List<Announcement> = emptyList(),
    val events: List<CourseEvent> = emptyList(),
    val reminder: DuesReminder? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
)

/** Loads what Takvim shows once (the newest 100 of each); the month moves on the phone only. */
class CourseCalendarViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: SpaceStaff,
    private val eventsShown: Boolean,
    private val duesShown: Boolean,
) : ViewModel() {
    val today: LocalDate = LocalDate.now(ZoneId.of("Europe/Istanbul"))
    private val _state = MutableStateFlow(CalendarState(YearMonth.from(today), today))
    val state: StateFlow<CalendarState> = _state.asStateFlow()

    init { load() }

    fun retry() = load()

    private fun load() {
        _state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            try {
                val a = async { api.announcements(providerId, courseId, 0, MAX).items }
                val soon = async { if (eventsShown) api.events(providerId, courseId, false, 0, MAX).items else emptyList() }
                val past = async { if (eventsShown) api.events(providerId, courseId, true, 0, MAX).items else emptyList() }
                val r = async { if (duesShown) runCatching { api.duesReminder(providerId, courseId) }.getOrNull() else null }
                val events = soon.await() + past.await()
                _state.update { it.copy(announcements = a.await(), events = events, reminder = r.await(), loading = false) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun move(by: Long) = _state.update {
        val m = it.month.plusMonths(by)
        it.copy(month = m, selected = if (m == YearMonth.from(today)) today else m.atDay(1))
    }

    fun goToday() = _state.update { it.copy(month = YearMonth.from(today), selected = today) }
    fun pick(d: LocalDate) = _state.update { it.copy(selected = d, month = YearMonth.from(d)) }

    private companion object {
        const val MAX = 100
    }
}

@Composable
private fun kindColor(k: CourseCalendar.Kind): Color {
    val c = KursbulTheme.colors
    return when (k) {
        CourseCalendar.Kind.LESSON -> c.typeEducation
        CourseCalendar.Kind.DUES -> c.typeCrafts
        CourseCalendar.Kind.ANNOUNCEMENT -> c.typeMusic
        CourseCalendar.Kind.EVENT -> c.typeSports
    }
}

@Composable
private fun kindLabel(k: CourseCalendar.Kind): String = stringResource(
    when (k) {
        CourseCalendar.Kind.LESSON -> R.string.pcal_lesson
        CourseCalendar.Kind.DUES -> R.string.pcal_dues
        CourseCalendar.Kind.ANNOUNCEMENT -> R.string.pcal_announcement
        CourseCalendar.Kind.EVENT -> R.string.pcal_event
    },
)

/**
 * Course › Takvim (web CourseCalendarTab, owner 2026-12-24): one month, Monday first, Bugün and the month buttons. Each day shows
 * thin bars in the colours of what is on it (never dots); the chosen day's items are listed under the month. Read only.
 * Etkinlikler and the dues period follow the plan (and the dues period needs a paid monthly course with the reminder on).
 */
@Composable
fun ColumnScope.CourseCalendarTab(providerId: String, course: ProviderCourse, eventsShown: Boolean, duesShown: Boolean) {
    val vm = appViewModel(key = "course-cal-${course.id}-$eventsShown-$duesShown") { c, _ ->
        CourseCalendarViewModel(providerId, course.id, c.spaceStaff, eventsShown, duesShown)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val locale = Locale.forLanguageTag("tr")

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${state.month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }} ${state.month.year}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(text = stringResource(R.string.pcal_today), onClick = vm::goToday, fill = false)
        IconButton(onClick = { vm.move(-1) }) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.pcal_prev), tint = colors.ink) }
        IconButton(onClick = { vm.move(1) }) { Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.pcal_next), tint = colors.ink) }
    }

    val legend = buildList {
        add(CourseCalendar.Kind.LESSON)
        if (duesShown && state.reminder?.enabled == true) add(CourseCalendar.Kind.DUES)
        add(CourseCalendar.Kind.ANNOUNCEMENT)
        if (eventsShown) add(CourseCalendar.Kind.EVENT)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        for (k in legend) {
            Text(
                kindLabel(k),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.ink,
                modifier = Modifier.background(kindColor(k).copy(alpha = 0.22f), KursbulShapes.quiet).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
            )
        }
    }

    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pcal_load_error), detail = "", onRetry = vm::retry)
        else -> {
            val months = (-1L..1L).map { state.month.plusMonths(it) }
            val items = CourseCalendar.byDay(
                months.flatMap { m -> CourseCalendar.lessons(course.scheduleSlots, m, course.startDate, course.endDate) + CourseCalendar.dues(state.reminder, m) } +
                    CourseCalendar.announcements(state.announcements) + CourseCalendar.events(state.events),
            )
            D3Card(padding = androidx.compose.foundation.layout.PaddingValues(KursbulSpacing.s2)) {
                MonthGrid(state, items, vm.today, vm::pick)
            }
            DayList(state.selected, items[state.selected].orEmpty())
        }
    }
}

@Composable
private fun MonthGrid(state: CalendarState, items: Map<LocalDate, List<CourseCalendar.Item>>, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val colors = KursbulTheme.colors
    val weekdays = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")
    val long = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr"))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth()) {
            for (w in weekdays) {
                Text(w, style = MaterialTheme.typography.labelSmall, color = colors.muted, modifier = Modifier.weight(1f).padding(start = KursbulSpacing.s1))
            }
        }
        for (week in CourseCalendar.grid(state.month).chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (d in week) {
                    val dayItems = items[d].orEmpty()
                    val inMonth = YearMonth.from(d) == state.month
                    val inDues = dayItems.any { it.kind == CourseCalendar.Kind.DUES }
                    val bars = dayItems.filter { !(it.kind == CourseCalendar.Kind.DUES && it.dues == CourseCalendar.DuesDay.INSIDE) }.take(3)
                    val sel = d == state.selected
                    val bg = if (inDues) colors.typeCrafts.copy(alpha = 0.12f) else colors.field
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .background(bg, KursbulShapes.quiet)
                            .then(if (sel) Modifier.border(1.5.dp, colors.primary, KursbulShapes.quiet) else Modifier)
                            .clickable(role = Role.Button) { onPick(d) }
                            .semantics {
                                selected = sel
                                contentDescription = d.format(long) + if (dayItems.isEmpty()) "" else ", ${dayItems.size}"
                            }
                            .padding(horizontal = 3.dp, vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            d.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (d == today) FontWeight.ExtraBold else FontWeight.SemiBold),
                            color = when {
                                d == today -> colors.primaryText
                                inMonth -> colors.ink
                                else -> colors.muted.copy(alpha = 0.5f)
                            },
                        )
                        for (b in bars) {
                            Box(Modifier.fillMaxWidth().height(4.dp).background(kindColor(b.kind), KursbulShapes.pill))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayList(day: LocalDate, items: List<CourseCalendar.Item>) {
    val colors = KursbulTheme.colors
    Text(
        day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr"))),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = colors.ink,
    )
    if (items.isEmpty()) {
        Text(stringResource(R.string.pcal_nothing), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        return
    }
    for (it in items) {
        val detail = when (it.kind) {
            CourseCalendar.Kind.LESSON -> "${it.time} – ${it.endTime}"
            CourseCalendar.Kind.DUES -> stringResource(
                when (it.dues) {
                    CourseCalendar.DuesDay.FIRST -> R.string.pcal_dues_first
                    CourseCalendar.DuesDay.LAST -> R.string.pcal_dues_last
                    else -> R.string.pcal_dues_inside
                },
            )
            CourseCalendar.Kind.EVENT -> listOfNotNull(if (it.endTime != null) "${it.time} – ${it.endTime}" else it.time, it.place).joinToString(" · ")
            CourseCalendar.Kind.ANNOUNCEMENT -> it.time.orEmpty()
        }
        Column(
            Modifier.fillMaxWidth().background(kindColor(it.kind).copy(alpha = 0.14f), KursbulShapes.quiet).padding(KursbulSpacing.s3),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(kindLabel(it.kind), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            if (it.title.isNotBlank()) Text(it.title, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}
