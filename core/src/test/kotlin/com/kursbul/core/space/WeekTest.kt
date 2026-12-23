package com.kursbul.core.space

import com.kursbul.core.model.AttendanceSession
import com.kursbul.core.model.CourseAttendance
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.ScheduleSlot
import com.kursbul.core.model.StudentAttendance
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WeekTest {
    private val monday = LocalDate.of(2026, 12, 21)
    private val saturday = ScheduleSlot(dayOfWeek = 6, startTime = "10:00:00", endTime = "11:00:00")

    @Test
    fun mondayOfAnyDay() {
        assertEquals(monday, Week.mondayOf(LocalDate.of(2026, 12, 27)))
        assertEquals(monday, Week.mondayOf(monday))
    }

    @Test
    fun lessonsAndEventsLandOnTheirDayInOrder() {
        // 26 Dec 08:00 UTC is 11:00 in Istanbul
        val event = CourseEvent(id = "e1", courseId = "c1", title = "Toplantı", startsAt = Instant.parse("2026-12-26T08:00:00Z"))
        val days = Week.days(monday, LocalDate.of(2026, 12, 23), listOf(saturday), null, null, listOf(event), null)
        assertEquals(7, days.size)
        val sat = days[5]
        assertEquals(listOf("10:00–11:00", "11:00"), sat.blocks.map { it.time })
        assertEquals(listOf(BlockKind.LESSON, BlockKind.EVENT), sat.blocks.map { it.kind })
        assertEquals(true, days[2].today)
    }

    @Test
    fun noLessonOutsideTheCourseDates() {
        val days = Week.days(monday, monday, listOf(saturday), LocalDate.of(2027, 1, 1), null, emptyList(), null)
        assertEquals(0, days.sumOf { it.blocks.size })
    }

    @Test
    fun pastLessonCarriesTheMark() {
        val att = CourseAttendance(
            students = listOf(
                StudentAttendance("s1", sessions = listOf(AttendanceSession("x", heldDate = "2026-12-26", present = true))),
                StudentAttendance("s2", sessions = listOf(AttendanceSession("y", heldDate = "2026-12-26", present = false))),
            ),
        )
        val after = Week.days(monday, LocalDate.of(2026, 12, 27), listOf(saturday), null, null, emptyList(), att)
        assertEquals(DayMark.ABSENT, after[5].blocks.single().mark)
        val before = Week.days(monday, LocalDate.of(2026, 12, 23), listOf(saturday), null, null, emptyList(), att)
        assertNull(before[5].blocks.single().mark, "no mark on a day still to come")
    }
}
