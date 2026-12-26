package com.kursbul.core.search

import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test

class SearchFiltersTest {
    private fun SearchFilters.query() = toQuery(0, 20).toMap()

    @Test
    fun nothingSetSendsOnlyThePage() {
        assertEquals(mapOf("page" to "0", "size" to "20"), SearchFilters().query())
        assertFalse(SearchFilters().hasAny())
    }

    @Test
    fun setsAreWrittenInEnumOrderAndIdsSorted() {
        val q = SearchFilters(
            types = setOf(CourseType.MUSIC, CourseType.SPORTS),
            branchIds = setOf(9, 3),
            lessonFormat = setOf(LessonFormat.ONE_TO_ONE, LessonFormat.GROUP),
            days = setOf(6, 2),
        ).query()
        assertEquals("SPORTS,MUSIC", q["types"])
        assertEquals("3,9", q["branchIds"])
        assertEquals("ONE_TO_ONE,GROUP", q["lessonFormat"])
        assertEquals("2,6", q["days"])
    }

    @Test
    fun theTextIsTrimmedCollapsedAndCut() {
        assertEquals("yüzme kursu", SearchFilters(q = "  yüzme   kursu ").query()["q"])
        assertNull(SearchFilters(q = "   ").query()["q"])
        assertEquals(100, SearchFilters(q = "a".repeat(150)).query()["q"]?.length)
    }

    @Test
    fun numbersOverTheLimitsOfTheApiAreLeftOut() {
        val over = SearchFilters(minPrice = 1_000_001, minSessionsPerWeek = 101, minHoursPerWeek = 168.5, maxHoursPerWeek = -1.0).query()
        for (key in listOf("minPrice", "minSessionsPerWeek", "minHoursPerWeek", "maxHoursPerWeek")) assertNull(over[key], key)
        val atTheEdge = SearchFilters(maxPrice = 1_000_000, maxSessionsPerWeek = 100, maxHoursPerWeek = 168.0).query()
        assertEquals("1000000", atTheEdge["maxPrice"])
        assertEquals("100", atTheEdge["maxSessionsPerWeek"])
        assertEquals("168.0", atTheEdge["maxHoursPerWeek"])
        assertEquals(50, SearchFilters(branchIds = (1..60).toSet()).query()["branchIds"]?.split(",")?.size)
    }

    @Test
    fun aDistrictNeedsItsCityAndAPlaceAsksForOnlineCoursesToo() {
        assertNull(SearchFilters(districtId = 5).query()["districtId"])
        val q = SearchFilters(cityId = 34, districtId = 5).query()
        assertEquals("34", q["cityId"])
        assertEquals("5", q["districtId"])
        assertEquals("true", q["includeOnline"])
    }

    @Test
    fun withDeliveryModesTheOnlineFlagIsLeftToThem() {
        val q = SearchFilters(cityId = 34, deliveryModes = setOf(DeliveryMode.IN_PERSON)).query()
        assertNull(q["includeOnline"])
        assertEquals("IN_PERSON", q["deliveryModes"])
    }

    @Test
    fun onlineOnlyDropsThePlace() {
        val q = SearchFilters(cityId = 34, districtId = 2, deliveryModes = setOf(DeliveryMode.ONLINE)).query()
        assertNull(q["cityId"])
        assertNull(q["districtId"])
    }

    @Test
    fun aMaximumBelowItsMinimumIsDropped() {
        val q = SearchFilters(minPrice = 500, maxPrice = 100).query()
        assertEquals("500", q["minPrice"])
        assertNull(q["maxPrice"])
    }

    @Test
    fun freeDropsThePriceRange() {
        val q = SearchFilters(free = true, minPrice = 10, maxPrice = 50, discounted = true).query()
        assertEquals("true", q["free"])
        assertNull(q["minPrice"])
        assertNull(q["discounted"])
    }

    @Test
    fun sportsOnlyFiltersNeedTheSportsType() {
        val without = SearchFilters(gender = Gender.FEMALE, para = true, tryoutRequired = true, grade = 4).query()
        assertNull(without["gender"])
        assertNull(without["para"])
        assertNull(without["tryoutRequired"])
        assertNull(without["grade"])
        val sports = SearchFilters(types = setOf(CourseType.SPORTS), gender = Gender.FEMALE, para = true).query()
        assertEquals("FEMALE", sports["gender"])
        assertEquals("true", sports["para"])
        assertEquals("4", SearchFilters(types = setOf(CourseType.EDUCATION), grade = 4).query()["grade"])
    }

    @Test
    fun ageWinsOverGrade() {
        val q = SearchFilters(types = setOf(CourseType.EDUCATION), age = 9, grade = 4).query()
        assertEquals("9", q["age"])
        assertNull(q["grade"])
    }

    @Test
    fun aSortThatNeedsATextOrAPointIsDropped() {
        assertNull(SearchFilters(sort = SearchSort.RELEVANCE).query()["sort"])
        assertNull(SearchFilters(sort = SearchSort.DISTANCE).query()["sort"])
        assertEquals("RELEVANCE", SearchFilters(q = "x", sort = SearchSort.RELEVANCE).query()["sort"])
        assertEquals("DISTANCE", SearchFilters(lat = 1.0, lng = 2.0, sort = SearchSort.DISTANCE).query()["sort"])
        assertEquals("PRICE", SearchFilters(sort = SearchSort.PRICE).query()["sort"])
    }

    @Test
    fun badTimesAndDaysAreDropped() {
        val q = SearchFilters(startAfter = "25:00", endBefore = "18:30", days = setOf(0, 3, 9)).query()
        assertNull(q["startAfter"])
        assertEquals("18:30", q["endBefore"])
        assertEquals("3", q["days"])
    }

    @Test
    fun theCountLeavesOutTheTextTheSortAndThePlace() {
        val f = SearchFilters(q = "x", cityId = 34, sort = SearchSort.PRICE, types = setOf(CourseType.ART), free = true, days = setOf(1))
        assertEquals(3, f.activeCount())
        assertTrue(f.hasAny())
        assertTrue(SearchFilters(cityId = 1).hasAny())
        assertFalse(SearchFilters(q = "text").hasAny())
        assertEquals(SearchFilters(q = "x"), f.withoutFilters())
    }
}

class SearchFiltersMoreTest {
    private fun SearchFilters.query() = toQuery(0, 20).toMap()

    @Test
    fun sessionsHoursAndDatesAreSentInOrder() {
        val q = SearchFilters(minSessionsPerWeek = 2, maxSessionsPerWeek = 4, minHoursPerWeek = 1.5, dateFrom = "2026-09-01", dateTo = "2027-06-30").query()
        assertEquals("2", q["minSessionsPerWeek"])
        assertEquals("4", q["maxSessionsPerWeek"])
        assertEquals("1.5", q["minHoursPerWeek"])
        assertEquals("2026-09-01", q["dateFrom"])
        assertEquals("2027-06-30", q["dateTo"])
    }

    @Test
    fun aMaximumBelowItsMinimumIsDroppedForSessionsHoursAndDates() {
        val q = SearchFilters(minSessionsPerWeek = 5, maxSessionsPerWeek = 2, minHoursPerWeek = 3.0, maxHoursPerWeek = 1.0, dateFrom = "2026-09-01", dateTo = "2026-01-01").query()
        assertNull(q["maxSessionsPerWeek"])
        assertNull(q["maxHoursPerWeek"])
        assertNull(q["dateTo"])
    }

    @Test
    fun aBadDateIsDropped() {
        assertNull(SearchFilters(dateFrom = "2026-13-40").query()["dateFrom"])
    }

    @Test
    fun aNeighbourhoodNeedsItsDistrict() {
        assertNull(SearchFilters(cityId = 34, neighborhoodId = 9).query()["neighborhoodId"])
        assertEquals("9", SearchFilters(cityId = 34, districtId = 2, neighborhoodId = 9).query()["neighborhoodId"])
    }

    @Test
    fun aPointWithARadiusAndTheDistanceSortIsSent() {
        val q = SearchFilters(lat = 41.01, lng = 28.97, radiusKm = 5.0, sort = SearchSort.DISTANCE).query()
        assertEquals("41.01", q["lat"])
        assertEquals("5.0", q["radiusKm"])
        assertEquals("DISTANCE", q["sort"])
        assertEquals("true", q["includeOnline"])
    }
}
