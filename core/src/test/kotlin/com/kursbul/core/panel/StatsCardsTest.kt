package com.kursbul.core.panel

import com.kursbul.core.model.CourseFunnel
import com.kursbul.core.model.Distribution
import com.kursbul.core.model.FunnelNumbers
import com.kursbul.core.model.GenderSplit
import com.kursbul.core.model.OverviewCourse
import com.kursbul.core.model.PrivateBucket
import com.kursbul.core.model.PrivateCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class StatsCardsTest {
    private val tr = Locale.forLanguageTag("tr-TR")

    @Test
    fun `the period ends today and the year is summed by month`() {
        val q = StatsCards.query(30, LocalDate.of(2026, 12, 24), null)
        assertEquals("2026-11-25", q.from)
        assertEquals("2026-12-24", q.to)
        assertEquals("WEEK", StatsCards.granularity(90))
        assertEquals("MONTH", StatsCards.granularity(365))
    }

    @Test
    fun `percent change is empty after an empty period and has a minus sign when down`() {
        assertEquals(StatsCards.Change("+%18", false), StatsCards.percentChange(118, 100))
        assertEquals(StatsCards.Change("\u2212%3", true), StatsCards.percentChange(97, 100))
        assertNull(StatsCards.percentChange(5, 0))
        assertEquals(StatsCards.Change("+4", false), StatsCards.countChange(28, 24))
        assertEquals(StatsCards.Change("\u22121", true), StatsCards.countChange(2, 3))
    }

    @Test
    fun `steps are sized against the first one with the share that went on`() {
        val s = StatsCards.steps(FunnelNumbers(impressions = 1000, pageViews = 250, applications = 10), 5)
        assertEquals(4, s.size)
        assertEquals(0.25f, s[1].share)
        assertEquals(0.02f, s[3].share) // a small step still shows
        assertNull(s[0].rate)
        assertEquals(0.5, s[3].rate!!, 1e-9)
        assertEquals(3, StatsCards.steps(FunnelNumbers(), null).size)
    }

    @Test
    fun `status slices keep the five statuses and fold the rest`() {
        val s = StatsCards.statusSlices(mapOf("SUBMITTED" to 2, "ACCEPTED" to 2, "REJECTED" to 1, "WITHDRAWN" to 1))
        assertEquals(listOf("SUBMITTED", "ACCEPTED", "REJECTED", "OTHER"), s.map { it.key })
        assertEquals(1.0, s.sumOf { it.share }, 1e-9)
    }

    @Test
    fun `gender shows nothing when a side is hidden`() {
        assertTrue(StatsCards.genderSlices(GenderSplit(male = PrivateCount(9), female = PrivateCount(null, true))).isEmpty())
        assertTrue(StatsCards.genderSlices(null).isEmpty())
        assertEquals(listOf("FEMALE", "MALE"), StatsCards.genderSlices(GenderSplit(male = PrivateCount(9), female = PrivateCount(6))).map { it.key })
    }

    @Test
    fun `a single merged age group says nothing, and null grades are no rows`() {
        val merged = StatsCards.distributionRows(Distribution(buckets = listOf(PrivateBucket(0, null, 6))))
        assertEquals("0+", merged.single().range)
        assertFalse(StatsCards.tellsSomething(merged))
        val two = StatsCards.distributionRows(Distribution(buckets = listOf(PrivateBucket(6, 9, 12), PrivateBucket(10, 12, null, true))))
        assertEquals(listOf("6\u20139", "10\u201312"), two.map { it.range })
        assertNull(two[1].value)
        assertTrue(StatsCards.tellsSomething(two))
        assertTrue(StatsCards.distributionRows(null).isEmpty())
    }

    @Test
    fun `course rows join the funnel and the overview, drop empty ones and sort by views`() {
        val rows = StatsCards.courseRows(
            listOf(
                CourseFunnel("a", "Satranç", FunnelNumbers(pageViews = 40, applications = 4)),
                CourseFunnel("b", "Voleybol", FunnelNumbers(pageViews = 100, applications = 9)),
                CourseFunnel("c", "Boş"),
            ),
            listOf(OverviewCourse("a", "Satranç", applications = 4, acceptedViaApp = 2), OverviewCourse("b", "Voleybol", applications = 10, acceptedViaApp = 7), OverviewCourse("c", "Boş")),
        )
        assertEquals(listOf("Voleybol", "Satranç"), rows.map { it.name })
        assertEquals(100, rows[0].views)
        assertEquals(10, rows[0].applications)
        assertEquals(0.1, rows[0].rate!!, 1e-9)
        val plain = StatsCards.courseRows(null, listOf(OverviewCourse("a", "Satranç", applications = 4)))
        assertNull(plain[0].views)
        assertNull(plain[0].rate)
    }

    @Test
    fun `numbers read as on the web`() {
        assertEquals("%8,4", StatsCards.percent(0.084, tr))
        assertEquals("%25", StatsCards.percent(0.25, tr))
        assertEquals("6.342", StatsCards.count(6342, tr))
    }
}
