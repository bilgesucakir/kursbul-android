package com.kursbul.core.panel

import com.kursbul.core.api.DuesPaid
import com.kursbul.core.api.DuesStudent
import com.kursbul.core.api.DuesStudentPeriod
import com.kursbul.core.model.BillingPeriod.MONTHLY
import com.kursbul.core.model.BillingPeriod.ONE_TIME
import com.kursbul.core.model.BillingPeriod.PER_SESSION
import com.kursbul.core.model.BillingPeriod.YEARLY
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class DuesEntryTest {
    private val today = "2026-08-15"

    /** The months of 2026 from [from] to [to]; those in [paid] have a payment. */
    private fun months(id: String, from: Int, to: Int, paid: Set<Int> = emptySet()) = DuesStudent(
        id,
        periods = (from..to).map { m ->
            val mm = m.toString().padStart(2, '0')
            DuesStudentPeriod("2026-$mm-01", "2026-$mm-28", if (m in paid) DuesPaid("d$m") else null)
        },
    )

    @Test
    fun sixPeriodsStandTogetherAndTheOneOfTodayOpens() {
        val groups = DuesEntry.groups(MONTHLY, listOf(months("a", 3, 9), months("b", 1, 4)))
        assertEquals(listOf(6, 3), groups.map { it.size })
        assertEquals("2026-01-01", groups[0].first())
        assertEquals(1, DuesEntry.currentGroup(MONTHLY, groups, today))
        assertEquals(0, DuesEntry.currentGroup(MONTHLY, groups, "2025-01-01"))
    }

    @Test
    fun aYearStandsUnderTheYearItStartsIn() {
        val a = DuesStudent("a", periods = listOf(DuesStudentPeriod("2026-03-01", "2027-02-28")))
        val b = DuesStudent("b", periods = listOf(DuesStudentPeriod("2026-09-01", "2027-08-31")))
        val groups = DuesEntry.groups(YEARLY, listOf(a, b))
        assertEquals(listOf(listOf("2026")), groups)
        assertEquals(0, DuesEntry.currentGroup(YEARLY, groups, today))
    }

    @Test
    fun aOneTimePriceHasOnePeriodWithoutDays() {
        val s = DuesStudent("a", periods = listOf(DuesStudentPeriod()))
        assertEquals(listOf(listOf("once")), DuesEntry.groups(ONE_TIME, listOf(s)))
        assertEquals(s.periods.single(), DuesEntry.current(s, today, null))
        assertEquals(listOf("once"), DuesEntry.selectable(ONE_TIME, s, listOf("once"), today))
    }

    @Test
    fun theCurrentPeriodIsTheOneOfTodayOrTheChosenOne() {
        val s = months("a", 7, 9)
        assertEquals("2026-08-01", DuesEntry.current(s, today, null)?.start)
        assertEquals("2026-09-01", DuesEntry.current(s, today, "2026-09-01")?.start)
        assertNull(DuesEntry.current(s, "2026-12-01", null))
    }

    @Test
    fun selectAllLeavesOutPaidAndUpcomingMonths() {
        val s = months("a", 6, 9, paid = setOf(7))
        val columns = s.periods.map(DuesEntry::key)
        assertEquals(listOf("2026-06-01", "2026-08-01"), DuesEntry.selectable(MONTHLY, s, columns, today))
        assertEquals(listOf("2026-08-01"), DuesEntry.selectable(MONTHLY, s, columns.drop(1), today))
        // A lesson day was chosen by hand, so it may be ahead
        val lesson = DuesStudent("a", periods = listOf(DuesStudentPeriod("2026-08-20", "2026-08-20")))
        assertEquals(listOf("2026-08-20"), DuesEntry.selectable(PER_SESSION, lesson, listOf("2026-08-20"), today))
    }

    @Test
    fun unpaidCountsOnlyPeriodsUpToToday() {
        val ahead = months("a", 9, 9)
        assertFalse(DuesEntry.hasUnpaid(MONTHLY, ahead, listOf("2026-09-01"), today))
        val s = months("b", 1, 8, paid = setOf(2))
        assertTrue(DuesEntry.hasUnpaid(MONTHLY, s, listOf("2026-08-01"), today))
        val groups = DuesEntry.groups(MONTHLY, listOf(s))
        assertEquals(5, DuesEntry.earlierUnpaid(MONTHLY, listOf(s), groups, 1, today))
        assertEquals(0, DuesEntry.earlierUnpaid(MONTHLY, listOf(s), groups, 0, today))
    }
}
