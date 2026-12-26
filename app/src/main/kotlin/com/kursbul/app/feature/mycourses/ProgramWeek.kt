package com.kursbul.app.feature.mycourses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.typeColor
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.CourseAttendance
import com.kursbul.core.model.CourseType
import com.kursbul.core.space.BlockKind
import com.kursbul.core.space.DayMark
import com.kursbul.core.space.Week
import com.kursbul.core.space.WeekDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/**
 * The Program week (web MyCourseSpaceView, its phone layout): the week switcher with "Bu hafta", the colour key (lesson in the course's type
 * colour, event in blue, the attended / not attended marks), then the seven days one under the other with their lessons and events.
 */
@Composable
fun ProgramWeek(
    data: ProgramData,
    attendance: CourseAttendance?,
    courseType: CourseType,
    monday: LocalDate,
    today: LocalDate,
    onWeek: (Long) -> Unit,
) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val lesson = colors.typeColor(courseType)
    val days = Week.days(monday, today, data.slots, data.startDate, data.endDate, data.events, attendance)
    // No heading: the tab above says Program (web)
    D3Card {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        // < 21 – 27 Aralık 2026 >   and "Bu hafta" when another week is shown
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            StepButton(R.drawable.ic_chevron_left, stringResource(R.string.space_week_prev)) { onWeek(-1) }
            Text(
                text = weekRange(monday, locale),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            StepButton(R.drawable.ic_chevron_right, stringResource(R.string.space_week_next)) { onWeek(1) }
        }
        if (monday != Week.mondayOf(today)) SecondaryButton(text = stringResource(R.string.space_this_week), onClick = { onWeek(0) })

        // What the colours and marks mean (web legend)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        ) {
            LegendItem(stringResource(R.string.space_legend_lesson)) { Swatch(lesson) }
            LegendItem(stringResource(R.string.space_legend_event)) { Swatch(colors.primary) }
            LegendItem(stringResource(R.string.space_day_present)) { MarkKey(DayMark.PRESENT) }
            LegendItem(stringResource(R.string.space_day_absent)) { MarkKey(DayMark.ABSENT) }
        }
        if (data.slots.isEmpty()) Text(stringResource(R.string.space_no_schedule), style = MaterialTheme.typography.bodyMedium, color = colors.muted)

        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            for (d in days) DayRow(d, lesson, locale)
        }
        }
    }
}

@Composable
private fun StepButton(icon: Int, label: String, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    IconButton(onClick = onClick, colors = IconButtonDefaults.iconButtonColors(containerColor = colors.field, contentColor = colors.ink)) {
        Icon(painterResource(icon), contentDescription = label)
    }
}

@Composable
private fun LegendItem(text: String, mark: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        mark()
        Text(text, style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted)
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(Modifier.size(MARK).background(color, RoundedCornerShape(4.dp)))
}

@Composable
private fun MarkKey(mark: DayMark) {
    val colors = KursbulTheme.colors
    val fill = if (mark == DayMark.PRESENT) colors.typeSports else colors.saved
    val ink = if (mark == DayMark.PRESENT) colors.onType else colors.onPrimary
    Box(Modifier.size(MARK).background(fill, KursbulShapes.pill), contentAlignment = Alignment.Center) {
        Icon(painterResource(if (mark == DayMark.PRESENT) R.drawable.ic_check else R.drawable.ic_close), contentDescription = null, tint = ink, modifier = Modifier.size(12.dp))
    }
}

/** One day: its head ("Cmt 26 Ara", blue on today) and its blocks, or "Ders yok". */
@Composable
private fun DayRow(day: WeekDay, lesson: Color, locale: java.util.Locale) {
    val colors = KursbulTheme.colors
    val head = "${day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${day.date.dayOfMonth} ${day.date.month.getDisplayName(TextStyle.SHORT, locale)}"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (day.today) colors.primarySoft else colors.field, KursbulShapes.control)
            .padding(KursbulSpacing.s2),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Text(
            text = head,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = if (day.today) colors.onPrimary else colors.ink,
            modifier = Modifier
                .then(if (day.today) Modifier.background(colors.primary, KursbulShapes.pill) else Modifier)
                .padding(horizontal = KursbulSpacing.s2, vertical = KursbulSpacing.s1)
                .semantics { heading() },
        )
        if (day.blocks.isEmpty()) {
            Text(stringResource(R.string.space_no_lessons_day), style = MaterialTheme.typography.bodySmall, color = colors.muted, modifier = Modifier.padding(horizontal = KursbulSpacing.s2))
        }
        for (b in day.blocks) {
            val isLesson = b.kind == BlockKind.LESSON
            val fill = if (isLesson) lesson else colors.primary
            val ink = if (isLesson) colors.onType else colors.onPrimary
            val label = if (isLesson) stringResource(R.string.space_lesson_block, b.time) else stringResource(R.string.space_event_block, b.title, b.time)
            val markText = b.mark?.let { stringResource(if (it == DayMark.PRESENT) R.string.space_day_present else R.string.space_day_absent) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(fill, KursbulShapes.control)
                    .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2)
                    .clearAndSetSemantics { contentDescription = listOfNotNull(label, markText).joinToString(", ") },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(b.time, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = ink)
                    if (b.title.isNotEmpty()) Text(b.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = ink)
                }
                if (b.mark != null && markText != null) MarkPill(b.mark!!, markText)
            }
        }
    }
}

@Composable
private fun MarkPill(mark: DayMark, text: String) {
    val colors = KursbulTheme.colors
    val fill = if (mark == DayMark.PRESENT) colors.typeSports else colors.saved
    val ink = if (mark == DayMark.PRESENT) colors.onType else colors.onPrimary
    Row(
        modifier = Modifier.background(fill, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s2, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Icon(painterResource(if (mark == DayMark.PRESENT) R.drawable.ic_check else R.drawable.ic_close), contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = ink)
    }
}

/** "21 – 27 Aralık 2026" (the web formatRange): one month and year when both ends share them. */
private fun weekRange(monday: LocalDate, locale: java.util.Locale): String {
    val sunday = monday.plusDays(6)
    val long = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
    return when {
        monday.month == sunday.month -> "${monday.dayOfMonth} – ${long.format(sunday)}"
        monday.year == sunday.year -> "${DateTimeFormatter.ofPattern("d MMMM", locale).format(monday)} – ${long.format(sunday)}"
        else -> "${long.format(monday)} – ${long.format(sunday)}"
    }
}

private val MARK = 16.dp
