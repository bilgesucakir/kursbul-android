package com.kursbul.core.panel

import com.kursbul.core.model.ScheduleSlot
import java.time.Instant
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class LessonRulesTest {
    /** Thursday 24 December 2026, 15:30 in Turkey. */
    private val now = Instant.parse("2026-12-24T12:30:00Z")
    private val slots = listOf(ScheduleSlot(4, "18:00", "19:00"), ScheduleSlot(4, "09:00", "10:00"), ScheduleSlot(2, "10:00", "11:00"))
    private fun day(s: String) = LocalDate.parse(s)

    @Test
    fun aWeekHasItsLessonsInOrderAndThoseAheadAreNotStarted() {
        val lessons = LessonRules(slots, null, null).ofWeek(day("2026-12-21"), now)
        assertEquals(listOf("2026-12-22 10:00" to true, "2026-12-24 09:00" to true, "2026-12-24 18:00" to false), lessons.map { it.key to it.started })
    }

    @Test
    fun daysOutsideTheCourseAreLeftOut() {
        val rules = LessonRules(slots, day("2026-12-23"), day("2026-12-24"))
        assertEquals(listOf("2026-12-24 09:00", "2026-12-24 18:00"), rules.ofWeek(day("2026-12-21"), now).map { it.key })
    }

    @Test
    fun theWeeksGoBackToTheStartOfTheCourseAndStopAtItsEnd() {
        assertEquals(listOf("2026-12-21", "2026-12-14", "2026-12-07"), LessonRules(slots, day("2026-12-10"), null).weeks(now).map { it.toString() })
        assertEquals("2026-11-30", LessonRules(slots, null, day("2026-12-03")).weeks(now).first().toString())
        assertEquals(LessonRules.MAX_WEEKS, LessonRules(slots, null, null).weeks(now).size)
        // A course that starts next month still shows this week
        assertEquals(listOf("2026-12-21"), LessonRules(slots, day("2027-01-10"), null).weeks(now).map { it.toString() })
    }

    @Test
    fun theLatestLessonIsTheLastOneThatStarted() {
        assertEquals("2026-12-24 09:00", LessonRules(slots, null, null).latest(now)?.key)
        assertEquals("2026-12-18 09:00", LessonRules(listOf(ScheduleSlot(5, "09:00", "10:00")), null, null).latest(now)?.key)
        assertNull(LessonRules(emptyList(), null, null).latest(now))
    }
}
