package com.kursbul.core.search

import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test
import java.util.Locale

class FinderTest {
    private val tr = Locale.forLanguageTag("tr-TR")

    @Test
    fun theStepsRunInOrderWithTheirNumber() {
        assertEquals(FinderStep.AGE, Finder.nextStep(FinderStep.WHO))
        assertEquals(FinderStep.BUDGET, Finder.nextStep(FinderStep.FORMAT))
        assertNull(Finder.nextStep(FinderStep.BUDGET))
        assertNull(Finder.previousStep(FinderStep.WHO))
        assertEquals(FinderStep.PLACE, Finder.previousStep(FinderStep.DAYS))
        assertEquals((1..7).toList(), FinderStep.entries.map { Finder.stepNumber(it) })
    }

    @Test
    fun turkishLowerCaseUsesTheDottedAndDotlessI() {
        assertEquals("spor", Finder.lowerFor("Spor", tr))
        assertEquals("iş", Finder.lowerFor("İş", tr))
        assertEquals("ıspanak", Finder.lowerFor("Ispanak", tr))
        assertEquals("sport", Finder.lowerFor("Sport", Locale.ENGLISH))
    }

    @Test
    fun ageRulesFollowTheKindOfPerson() {
        assertTrue(Finder.validAge(3, FinderWho.CHILD))
        assertFalse(Finder.validAge(18, FinderWho.CHILD))
        assertFalse(Finder.validAge(17, FinderWho.SELF))
        assertTrue(Finder.validAge(99, FinderWho.SELF))
        assertTrue(Finder.validAge(40, null))
        assertFalse(Finder.validAge(2, null))
    }

    @Test
    fun theAgeBoxTakesWholeNumbersOnly() {
        assertEquals(35, Finder.parseAgeInput(" 35 ", FinderWho.SELF))
        assertNull(Finder.parseAgeInput("3.5", null))
        assertNull(Finder.parseAgeInput("abc", null))
        assertNull(Finder.parseAgeInput("12", FinderWho.SELF))
        assertNull(Finder.parseAgeInput("", null))
    }

    @Test
    fun anotherPersonKindDropsAnAgeThatNoLongerFits() {
        val a = FinderAnswers(who = FinderWho.CHILD, age = 9)
        assertNull(Finder.withWho(a, FinderWho.SELF).age)
        assertEquals(9, Finder.withWho(a, null).age)
    }

    @Test
    fun anotherTypeDropsTheBranches() {
        val a = FinderAnswers(type = CourseType.SPORTS, branchIds = setOf(7))
        assertEquals(setOf(7), Finder.withType(a, CourseType.SPORTS).branchIds)
        assertEquals(emptySet<Int>(), Finder.withType(a, CourseType.ART).branchIds)
        assertEquals(CourseType.ART, Finder.withType(a, CourseType.ART).type)
    }

    @Test
    fun answersBecomeFilters() {
        val f = Finder.buildFilters(
            FinderAnswers(age = 9, type = CourseType.SPORTS, branchIds = setOf(7, 8), days = setOf(6, 7), budget = 1000, freeTrial = true, place = FinderPlace(34, 5), format = LessonFormat.GROUP),
        )
        assertEquals(9, f.age)
        assertEquals(setOf(CourseType.SPORTS), f.types)
        assertEquals(setOf(7, 8), f.branchIds)
        assertEquals(setOf(6, 7), f.days)
        assertEquals(1000, f.maxPrice)
        assertNull(f.free)
        assertTrue(f.freeTrial)
        assertEquals(34, f.cityId)
        assertEquals(5, f.districtId)
        assertEquals(setOf(LessonFormat.GROUP), f.lessonFormat)
        assertFalse(Finder.hasAnswers(FinderAnswers(who = FinderWho.SELF)))
        assertTrue(Finder.hasAnswers(FinderAnswers(age = 4)))
        assertEquals(SearchFilters(), Finder.buildFilters(FinderAnswers()))
    }

    @Test
    fun aFreeBudgetAsksForFreeCoursesOnly() {
        val f = Finder.buildFilters(FinderAnswers(budget = Finder.FREE))
        assertEquals(true, f.free)
        assertNull(f.maxPrice)
        assertTrue(Finder.hasAnswers(FinderAnswers(budget = Finder.FREE)))
    }

    @Test
    fun branchesAndDaysAreTappedOnAndOff() {
        val a = Finder.withBranch(Finder.withBranch(FinderAnswers(type = CourseType.SPORTS), 7), 8)
        assertEquals(setOf(7, 8), a.branchIds)
        assertEquals(setOf(8), Finder.withBranch(a, 7).branchIds)
        val week = Finder.withDays(FinderAnswers(days = setOf(1, 6)), Finder.WEEKDAYS)
        assertEquals((1..6).toSet(), week.days)
        assertEquals(setOf(6), Finder.withDays(week, Finder.WEEKDAYS).days)
    }

    @Test
    fun wideningListsTheNarrowestFirstAndRemovesOne() {
        val a = FinderAnswers(age = 9, branchIds = setOf(7), days = setOf(1), budget = 500, freeTrial = true, place = FinderPlace(1), format = LessonFormat.GROUP)
        assertEquals(Widen.entries.toList(), Finder.widenOptions(a))
        for (w in Widen.entries) assertFalse(w in Finder.widenOptions(Finder.widen(a, w)))
        assertNull(Finder.widen(a, Widen.PLACE).place)
        assertNull(Finder.widen(a, Widen.AGE).age)
        assertEquals(emptyList<Widen>(), Finder.widenOptions(FinderAnswers()))
    }
}

class FinderPointTest {
    @Test
    fun aPointBecomesLatAndLngAndCountsAsAPlaceToWiden() {
        val a = FinderAnswers(point = FinderPoint(41.01, 28.97))
        val f = Finder.buildFilters(a)
        assertEquals(41.01, f.lat)
        assertEquals(28.97, f.lng)
        assertEquals(listOf(Widen.PLACE), Finder.widenOptions(a))
        assertNull(Finder.widen(a, Widen.PLACE).point)
        assertTrue(Finder.hasAnswers(a))
    }
}
