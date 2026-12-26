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
import androidx.compose.foundation.layout.Spacer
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
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.text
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class CalendarState(
    /** The Monday of the week shown. */
    val week: LocalDate,
    val announcements: List<Announcement> = emptyList(),
    val events: List<CourseEvent> = emptyList(),
    val reminder: DuesReminder? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
)

/** Loads what Takvim shows once (the newest 100 of each); the week moves on the phone only. */
class CourseCalendarViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: SpaceStaff,
    private val eventsShown: Boolean,
    private val duesShown: Boolean,
) : ViewModel() {
    val today: LocalDate = LocalDate.now(ZoneId.of("Europe/Istanbul"))
    private val thisWeek: LocalDate = today.with(DayOfWeek.MONDAY)
    private val _state = MutableStateFlow(CalendarState(thisWeek))
    val state: StateFlow<CalendarState> = _state.asStateFlow()

    init { load() }

    fun retry() = load()

    private fun load() {
        _state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            try {
                // a scope of its own: a failed part lands in the catch below instead of ending the app
                coroutineScope {
                    val a = async { api.announcements(providerId, courseId, 0, MAX).items }
                    val soon = async { if (eventsShown) api.events(providerId, courseId, false, 0, MAX).items else emptyList() }
                    val past = async { if (eventsShown) api.events(providerId, courseId, true, 0, MAX).items else emptyList() }
                    val r = async { if (duesShown) runCatching { api.duesReminder(providerId, courseId) }.getOrNull() else null }
                    val events = soon.await() + past.await()
                    _state.update { it.copy(announcements = a.await(), events = events, reminder = r.await(), loading = false) }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }

    fun move(by: Long) = _state.update { it.copy(week = it.week.plusWeeks(by)) }
    fun goToday() = _state.update { it.copy(week = thisWeek) }
    val onThisWeek: Boolean get() = _state.value.week == thisWeek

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
 * Course › Takvim on the phone (owner 2026-12-24: a week, not a month, because the screen is small; the web keeps the month):
 * Monday to Sunday stacked, each day with what is on it in its kind's tint (lesson education, dues crafts, announcement music,
 * event sports; never dots), Bugün and the week buttons. Read only. Etkinlikler and the dues period follow the plan (the dues
 * period needs a paid monthly course with the reminder on); a dues period shows on its first and last day.
 */
@Composable
fun ColumnScope.CourseCalendarTab(providerId: String, course: ProviderCourse, eventsShown: Boolean, duesShown: Boolean) {
    val vm = appViewModel(key = "course-cal-${course.id}-$eventsShown-$duesShown") { c, _ ->
        CourseCalendarViewModel(providerId, course.id, c.spaceStaff, eventsShown, duesShown)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val end = state.week.plusDays(6)

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            weekTitle(state.week, end),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        if (!vm.onThisWeek) SecondaryButton(text = stringResource(R.string.pcal_today), onClick = vm::goToday, fill = false)
        IconButton(onClick = { vm.move(-1) }) { Icon(painterResource(R.drawable.ic_chevron_left), stringResource(R.string.pcal_prev_week), tint = colors.ink) }
        IconButton(onClick = { vm.move(1) }) { Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.pcal_next_week), tint = colors.ink) }
    }

    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.pcal_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
        else -> {
            val months = listOf(YearMonth.from(state.week), YearMonth.from(end)).distinct()
            val items = CourseCalendar.byDay(
                months.flatMap { m -> CourseCalendar.lessons(course.scheduleSlots, m, course.startDate, course.endDate) + CourseCalendar.dues(state.reminder, m) } +
                    CourseCalendar.announcements(state.announcements) + CourseCalendar.events(state.events),
            )
            for (i in 0L..6L) {
                val d = state.week.plusDays(i)
                WeekDay(d, d == vm.today, items[d].orEmpty().filter { !(it.kind == CourseCalendar.Kind.DUES && it.dues == CourseCalendar.DuesDay.INSIDE) })
            }
        }
    }
}

private val TR: Locale = Locale.forLanguageTag("tr")

/** "22 – 28 Aralık 2026", "29 Aralık 2026 – 4 Ocak 2027". */
private fun weekTitle(start: LocalDate, end: LocalDate): String = when {
    start.year != end.year -> "${start.format(DateTimeFormatter.ofPattern("d MMMM yyyy", TR))} – ${end.format(DateTimeFormatter.ofPattern("d MMMM yyyy", TR))}"
    start.month != end.month -> "${start.format(DateTimeFormatter.ofPattern("d MMMM", TR))} – ${end.format(DateTimeFormatter.ofPattern("d MMMM yyyy", TR))}"
    else -> "${start.dayOfMonth} – ${end.format(DateTimeFormatter.ofPattern("d MMMM yyyy", TR))}"
}

@Composable
private fun WeekDay(day: LocalDate, isToday: Boolean, items: List<CourseCalendar.Item>) {
    val colors = KursbulTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, KursbulShapes.card)
            .then(if (isToday) Modifier.border(1.5.dp, colors.primary, KursbulShapes.card) else Modifier)
            .padding(KursbulSpacing.s3),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Text(
                day.dayOfWeek.getDisplayName(TextStyle.FULL, TR).replaceFirstChar { it.titlecase(TR) } + " " + day.format(DateTimeFormatter.ofPattern("d MMMM", TR)),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isToday) colors.primaryText else colors.ink,
            )
            if (isToday) Text(stringResource(R.string.pcal_today), style = MaterialTheme.typography.labelMedium, color = colors.primaryText)
            if (items.isEmpty()) {
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.pcal_none_short), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
        for (it in items) {
            val detail = when (it.kind) {
                CourseCalendar.Kind.LESSON -> "${it.time} – ${it.endTime}"
                CourseCalendar.Kind.DUES -> stringResource(if (it.dues == CourseCalendar.DuesDay.FIRST) R.string.pcal_dues_first else R.string.pcal_dues_last)
                CourseCalendar.Kind.EVENT -> listOfNotNull(if (it.endTime != null) "${it.time} – ${it.endTime}" else it.time, it.place).joinToString(" · ")
                CourseCalendar.Kind.ANNOUNCEMENT -> it.time.orEmpty()
            }
            Column(
                Modifier.fillMaxWidth().background(kindColor(it.kind).copy(alpha = 0.16f), KursbulShapes.quiet).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    if (it.title.isNotBlank()) "${kindLabel(it.kind)} · ${it.title}" else kindLabel(it.kind),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
    }
}
