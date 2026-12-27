package com.kursbul.core.panel

import com.kursbul.core.model.ScheduleSlot
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** One lesson of the course's program; [started] is false while it is still ahead: no yoklama yet. */
public data class Lesson(val date: String, val time: String, val endTime: String, val started: Boolean) {
    val key: String get() = key(date, time)

    public companion object {
        public fun key(date: String, time: String): String = "$date $time"
    }
}

/** "Hangi dersin yoklaması?" (web `attendanceTime.ts` and LessonPicker): the weeks to choose from and the lessons of one, on the Turkish clock. */
public class LessonRules(private val slots: List<ScheduleSlot>, private val start: LocalDate?, private val end: LocalDate?) {
    /** The Mondays to choose from, newest first: this week (or the course's last one) back to its first, at most [MAX_WEEKS]. */
    public fun weeks(now: Instant = Instant.now()): List<LocalDate> {
        val last = lastWeek(now)
        val oldest = start?.let(::monday)
        return (0L until MAX_WEEKS).map { last.minusWeeks(it) }.filterIndexed { i, w -> i == 0 || oldest == null || w >= oldest }
    }

    /** The lessons of the week that starts on [monday], earliest first, only on days the course runs. */
    public fun ofWeek(monday: LocalDate, now: Instant = Instant.now()): List<Lesson> =
        slots.mapNotNull { s ->
            val date = monday.plusDays(s.dayOfWeek - 1L)
            val time = short(s.startTime)
            val at = time?.let { AttendanceRules.instant(date.toString(), it) }
            if (at == null || (start != null && date < start) || (end != null && date > end)) null
            else Lesson(date.toString(), time, short(s.endTime).orEmpty(), started = at <= now)
        }.distinctBy { it.key }.sortedBy { it.key }

    /** The last lesson that has started: the one a yoklama is most likely taken for; looked for in the last two weeks. */
    public fun latest(now: Instant = Instant.now()): Lesson? =
        listOf(lastWeek(now), lastWeek(now).minusWeeks(1)).firstNotNullOfOrNull { w -> ofWeek(w, now).lastOrNull { it.started } }

    private fun lastWeek(now: Instant): LocalDate = now.atZone(PanelApplicationRules.TURKEY).toLocalDate().let { today -> monday(if (end != null && end < today) end else today) }

    private fun short(time: String): String? = runCatching { LocalTime.parse(time) }.getOrNull()?.truncatedTo(ChronoUnit.MINUTES)?.toString()

    public companion object {
        public const val MAX_WEEKS: Int = 52

        public fun monday(date: LocalDate): LocalDate = date.minusDays(date.dayOfWeek.value - 1L)
    }
}
