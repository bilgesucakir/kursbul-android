package com.kursbul.app.feature.search

import com.kursbul.core.model.ScheduleSlot
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseTextTest {
    private val long = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
    private val short = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

    private fun slot(day: Int, from: String, to: String) = ScheduleSlot(day, "$from:00", "$to:00")

    @Test
    fun timesShowWithoutSeconds() {
        assertEquals("17:30", CourseText.hhmm("17:30:00"))
        assertEquals("09:05", CourseText.hhmm("09:05"))
        assertEquals("17:30–19:00", CourseText.timeRange(slot(2, "17:30", "19:00")))
    }

    @Test
    fun daysWithTheSameTimeAreOneEntryWithLongNamesForOneOrTwoDays() {
        val s = CourseText.scheduleSummary(listOf(slot(4, "17:30", "19:00"), slot(2, "17:30", "19:00")), long, short)
        assertEquals(listOf("Salı, Perşembe 17:30–19:00"), s.groups)
        assertEquals(0, s.more)
    }

    @Test
    fun threeOrMoreDaysUseTheShortNames() {
        val slots = listOf(1, 3, 5).map { slot(it, "10:00", "11:00") }
        assertEquals(listOf("Pzt, Çar, Cum 10:00–11:00"), CourseText.scheduleSummary(slots, long, short).groups)
    }

    @Test
    fun onlyTheFirstTwoEntriesShowAndTheRestIsCounted() {
        val slots = listOf(slot(1, "09:00", "10:00"), slot(2, "10:00", "11:00"), slot(3, "11:00", "12:00"), slot(4, "12:00", "13:00"))
        val s = CourseText.scheduleSummary(slots, long, short)
        assertEquals(listOf("Pazartesi 09:00–10:00", "Salı 10:00–11:00"), s.groups)
        assertEquals(2, s.more)
    }

    @Test
    fun aBadDayNumberIsLeftOut() {
        val s = CourseText.scheduleSummary(listOf(slot(0, "09:00", "10:00"), slot(8, "09:00", "10:00")), long, short)
        assertEquals(emptyList<String>(), s.groups)
        assertEquals(emptyList<Pair<Int, String>>(), CourseText.lessons(listOf(slot(9, "09:00", "10:00"))))
    }

    @Test
    fun lessonsComeInWeekOrder() {
        val lessons = CourseText.lessons(listOf(slot(5, "18:00", "19:00"), slot(2, "17:30", "19:00"), slot(2, "09:00", "10:00")))
        assertEquals(listOf(2 to "09:00–10:00", 2 to "17:30–19:00", 5 to "18:00–19:00"), lessons)
    }
}
