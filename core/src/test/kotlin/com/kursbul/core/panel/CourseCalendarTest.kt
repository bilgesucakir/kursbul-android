package com.kursbul.core.panel

import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.DuesReminder
import com.kursbul.core.model.ScheduleSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class CourseCalendarTest {
    private val dec = YearMonth.of(2026, 12)

    @Test
    fun gridIsWholeWeeksMondayFirst() {
        val g = CourseCalendar.grid(dec)
        assertEquals(LocalDate.of(2026, 11, 30), g.first())
        assertEquals(LocalDate.of(2027, 1, 3), g.last())
        assertEquals(0, g.size % 7)
    }

    @Test
    fun lessonsInsideTheCourseDates() {
        val slots = listOf(ScheduleSlot(2, "18:00:00", "19:30:00"))
        assertEquals(listOf(1, 8, 15, 22, 29), CourseCalendar.lessons(slots, dec, null, null).map { it.date.dayOfMonth })
        val cut = CourseCalendar.lessons(slots, dec, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 25))
        assertEquals(listOf(15, 22), cut.map { it.date.dayOfMonth })
        assertEquals("18:00", cut[0].time)
    }

    @Test
    fun duesPeriodCutAndWrapped() {
        assertTrue(CourseCalendar.dues(DuesReminder(false), dec).isEmpty())
        val plain = CourseCalendar.dues(DuesReminder(true, 1, 3), dec).map { it.dues }
        assertEquals(listOf(CourseCalendar.DuesDay.FIRST, CourseCalendar.DuesDay.INSIDE, CourseCalendar.DuesDay.LAST), plain)
        assertEquals(listOf(28), CourseCalendar.dues(DuesReminder(true, 28, 31), YearMonth.of(2026, 2)).map { it.date.dayOfMonth })
        assertEquals(listOf(1, 2, 30, 31), CourseCalendar.dues(DuesReminder(true, 30, 2), dec).map { it.date.dayOfMonth })
    }

    @Test
    fun turkishDaysAndOrder() {
        val a = CourseCalendar.announcements(listOf(Announcement("a", title = "Tatil", createdAt = Instant.parse("2026-12-24T21:30:00Z"))))
        assertEquals(LocalDate.of(2026, 12, 25), a[0].date)
        assertEquals("00:30", a[0].time)
        val e = CourseCalendar.events(listOf(CourseEvent("e", title = "Turnuva", startsAt = Instant.parse("2026-12-25T13:00:00Z"), endsAt = Instant.parse("2026-12-25T17:00:00Z"))))
        assertEquals("16:00", e[0].time)
        assertEquals("20:00", e[0].endTime)
        val day = CourseCalendar.byDay(e + a + CourseCalendar.dues(DuesReminder(true, 25, 25), dec))[LocalDate.of(2026, 12, 25)]!!
        assertEquals(listOf(CourseCalendar.Kind.DUES, CourseCalendar.Kind.ANNOUNCEMENT, CourseCalendar.Kind.EVENT), day.map { it.kind })
    }

    @Test
    fun eventFormRules() {
        val ok = SpaceForms.EventValues(title = "Gösteri", startDate = "2026-12-20", startTime = "18:00")
        assertTrue(SpaceForms.check(ok).isEmpty())
        assertNull(SpaceForms.request(ok).endsAt)
        val bad = ok.copy(endDate = "2026-12-20", endTime = "17:00", link = "javascript:alert(1)")
        assertEquals(SpaceForms.EventProblem.BEFORE_START, SpaceForms.check(bad)[SpaceForms.EventField.END])
        assertEquals(SpaceForms.EventProblem.INVALID, SpaceForms.check(bad)[SpaceForms.EventField.LINK])
        assertEquals("2026-12-20T15:00:00Z", SpaceForms.request(ok).startsAt)
    }
}
