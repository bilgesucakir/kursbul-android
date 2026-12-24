package com.kursbul.core.panel

import com.kursbul.core.api.RosterStudent
import com.kursbul.core.model.ScheduleSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class AttendanceRulesTest {
    private val now = Instant.parse("2026-12-24T09:00:00Z") // Thursday 12:00 in Türkiye

    @Test
    fun timeRules() {
        assertEquals(AttendanceRules.TimeProblem.REQUIRED, AttendanceRules.check("", "10:00", now))
        assertEquals(AttendanceRules.TimeProblem.INVALID, AttendanceRules.check("2026-02-30", "10:00", now))
        assertEquals(AttendanceRules.TimeProblem.PAST, AttendanceRules.check("1999-12-31", "10:00", now))
        assertEquals(AttendanceRules.TimeProblem.FUTURE, AttendanceRules.check("2026-12-25", "12:01", now))
        assertNull(AttendanceRules.check("2026-12-25", "12:00", now))
        assertEquals("2026-12-24T07:30:00Z", AttendanceRules.heldAt("2026-12-24", "10:30"))
    }

    @Test
    fun mergeKeepsTicksAndNotes() {
        val rows = AttendanceRules.fromRoster(listOf(RosterStudent("a", "Ali"), RosterStudent("b", "Can")))
            .map { if (it.studentId == "a") it.copy(present = true, note = " geç geldi ") else it }
        val merged = AttendanceRules.merge(rows, listOf(RosterStudent("a", "Ali"), RosterStudent("c", "Ece")))
        assertEquals(listOf("a", "c"), merged.map { it.studentId })
        assertEquals(true, merged[0].present)
        assertEquals("geç geldi", AttendanceRules.toEntries(merged)[0].note)
        assertNull(AttendanceRules.toEntries(merged)[1].note)
    }

    @Test
    fun suggestionsTodayFirstThenRecent() {
        val slots = listOf(ScheduleSlot(4, "18:00"), ScheduleSlot(4, "09:00"), ScheduleSlot(2, "10:00"), ScheduleSlot(2, "16:00"))
        val s = AttendanceRules.suggestions(slots, now)
        assertEquals(listOf("2026-12-24 09:00", "2026-12-24 18:00", "2026-12-22 16:00", "2026-12-22 10:00"), s.map { "${it.date} ${it.time}" })
    }
}
