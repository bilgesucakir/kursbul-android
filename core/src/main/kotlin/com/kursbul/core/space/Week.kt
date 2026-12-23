package com.kursbul.core.space

import com.kursbul.core.model.CourseAttendance
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.ScheduleSlot
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

public enum class BlockKind { LESSON, EVENT }

public enum class DayMark { PRESENT, ABSENT }

/** One thing on a day of the week: a lesson (its time range, and a mark on a past day with attendance) or an event (its start and title). */
public data class WeekBlock(
    val key: String,
    val kind: BlockKind,
    val time: String,
    val title: String,
    val mark: DayMark?,
    /** Minutes from midnight, for the order of the day. */
    val start: Int,
)

public data class WeekDay(val date: LocalDate, val today: Boolean, val blocks: List<WeekBlock>)

/**
 * The kurs alanı Program week (web MyCourseSpaceView "Program: the week", phone list): seven days from Monday, each with the course's
 * lessons (only between the course's start and end dates) and the events that start that day, in Istanbul time, ordered by start.
 */
public object Week {
    public val ZONE: ZoneId = ZoneId.of("Europe/Istanbul")

    public fun today(): LocalDate = LocalDate.now(ZONE)

    public fun mondayOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun hhmm(time: String): String = time.take(5)

    private fun minutes(time: String): Int {
        val h = time.take(2).toIntOrNull() ?: return 0
        val m = time.drop(3).take(2).toIntOrNull() ?: 0
        return h * 60 + m
    }

    private fun istanbul(i: Instant) = i.atZone(ZONE)

    /** Past days where attendance was taken: present when every student was present, absent when any was not. */
    public fun marks(attendance: CourseAttendance?): Map<LocalDate, DayMark> {
        val map = HashMap<LocalDate, DayMark>()
        for (s in attendance?.students.orEmpty()) {
            for (x in s.sessions) {
                val day = runCatching { LocalDate.parse(x.heldDate) }.getOrNull() ?: continue
                if (!x.present) map[day] = DayMark.ABSENT else if (day !in map) map[day] = DayMark.PRESENT
            }
        }
        return map
    }

    public fun days(
        monday: LocalDate,
        today: LocalDate,
        slots: List<ScheduleSlot>,
        startDate: LocalDate?,
        endDate: LocalDate?,
        events: List<CourseEvent>,
        attendance: CourseAttendance?,
    ): List<WeekDay> {
        val marks = marks(attendance)
        return (0L..6L).map { offset ->
            val day = monday.plusDays(offset)
            val inCourse = (startDate == null || !day.isBefore(startDate)) && (endDate == null || !day.isAfter(endDate))
            val lessons = slots
                .filter { it.dayOfWeek == day.dayOfWeek.value && inCourse }
                .map {
                    WeekBlock(
                        key = "l-${it.startTime}",
                        kind = BlockKind.LESSON,
                        time = "${hhmm(it.startTime)}–${hhmm(it.endTime)}",
                        title = "",
                        mark = if (!day.isAfter(today)) marks[day] else null,
                        start = minutes(it.startTime),
                    )
                }
            val evs = events.mapNotNull { e ->
                val at = e.startsAt?.let(::istanbul) ?: return@mapNotNull null
                if (at.toLocalDate() != day) return@mapNotNull null
                val time = "%02d:%02d".format(at.hour, at.minute)
                WeekBlock(key = "e-${e.id}", kind = BlockKind.EVENT, time = time, title = e.title, mark = null, start = at.hour * 60 + at.minute)
            }
            WeekDay(day, day == today, (lessons + evs).sortedBy { it.start })
        }
    }
}
