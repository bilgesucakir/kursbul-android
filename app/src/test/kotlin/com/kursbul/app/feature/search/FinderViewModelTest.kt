package com.kursbul.app.feature.search

import com.kursbul.app.testing.FakeCatalog
import com.kursbul.app.testing.cardsPage
import com.kursbul.core.api.ApiError
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.search.FinderStep
import com.kursbul.core.search.FinderWho
import com.kursbul.core.search.Widen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FinderViewModelTest {
    private val catalog = FakeCatalog()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm() = FinderViewModel(catalog)

    @Test
    fun startsOnTheFirstQuestion() {
        val s = vm().state.value
        assertEquals(FinderStep.WHO, s.step)
        assertEquals(1, s.progress)
        assertFalse(s.showResults)
    }

    @Test
    fun pickingWhoMovesOnAndAChildTapsAnAge() {
        val vm = vm()
        vm.setWho(FinderWho.CHILD)
        assertEquals(FinderStep.AGE, vm.state.value.step)
        vm.chooseAge(9)
        assertEquals(FinderStep.INTEREST, vm.state.value.step)
        assertEquals(9, vm.state.value.answers.age)
    }

    @Test
    fun anAdultAgeOutsideTheRangeStaysWithAnError() {
        val vm = vm()
        vm.setWho(FinderWho.SELF)
        vm.onAgeInput("12")
        vm.next()
        assertTrue(vm.state.value.ageError)
        assertEquals(FinderStep.AGE, vm.state.value.step)
        vm.onAgeInput("35")
        assertFalse(vm.state.value.ageError)
        vm.next()
        assertEquals(35, vm.state.value.answers.age)
        assertEquals(FinderStep.INTEREST, vm.state.value.step)
    }

    @Test
    fun skippingEveryQuestionShowsTheNewestCourses() {
        catalog.onSearch = { _, _ -> cardsPage(0, 1, 1, 2) }
        val vm = vm()
        repeat(7) { vm.skip() }
        assertTrue(vm.state.value.showResults)
        assertTrue(vm.state.value.results is FinderResults.Ready)
        assertEquals(com.kursbul.core.search.SearchFilters(), catalog.filtersSeen.single())
    }

    @Test
    fun theAnswersBecomeTheSearchAndAskForFiveRows() {
        catalog.onSearch = { _, _ -> cardsPage(0, 1, 1, 7, total = 7) }
        val vm = vm()
        vm.setWho(FinderWho.CHILD)
        vm.chooseAge(9)
        vm.chooseType(CourseType.SPORTS)
        vm.toggleBranch(7)
        vm.toggleBranch(8)
        vm.next()
        vm.chooseCity(34)
        vm.chooseDistrict(5)
        vm.next()
        vm.toggleDays(setOf(6, 7))
        vm.next()
        vm.chooseFormat(LessonFormat.GROUP)
        assertEquals(FinderStep.BUDGET, vm.state.value.step)
        vm.chooseBudget(2000)
        vm.toggleFreeTrial()
        vm.next()
        val f = catalog.filtersSeen.last()
        assertEquals(9, f.age)
        assertEquals(setOf(CourseType.SPORTS), f.types)
        assertEquals(setOf(7, 8), f.branchIds)
        assertEquals(setOf(6, 7), f.days)
        assertEquals(2000, f.maxPrice)
        assertTrue(f.freeTrial)
        assertEquals(34, f.cityId)
        assertEquals(5, f.districtId)
        assertEquals(setOf(LessonFormat.GROUP), f.lessonFormat)
        assertEquals(5, (vm.state.value.results as FinderResults.Ready).items.size)
        assertEquals(7L, (vm.state.value.results as FinderResults.Ready).total)
    }

    @Test
    fun backFromTheResultsGoesToTheLastQuestionAndRestartForgetsEverything() {
        val vm = vm()
        repeat(7) { vm.skip() }
        vm.back()
        assertFalse(vm.state.value.showResults)
        assertEquals(FinderStep.BUDGET, vm.state.value.step)
        vm.back()
        assertEquals(FinderStep.FORMAT, vm.state.value.step)
        vm.restart()
        assertEquals(FinderStep.WHO, vm.state.value.step)
    }

    @Test
    fun noMatchesCanBeWidenedByDroppingAnAnswer() {
        var calls = 0
        catalog.onSearch = { _, _ -> if (calls++ == 0) cardsPage(0, 0, 0, 0, total = 0) else cardsPage(0, 1, 1, 2) }
        val vm = vm()
        vm.setWho(FinderWho.CHILD)
        vm.chooseAge(9)
        repeat(5) { vm.skip() }
        assertEquals(0L, (vm.state.value.results as FinderResults.Ready).total)
        vm.widen(Widen.AGE)
        assertNull(vm.state.value.answers.age)
        assertTrue((vm.state.value.results as FinderResults.Ready).items.isNotEmpty())
    }

    @Test
    fun aFailedSearchCanBeTriedAgain() {
        var fail = true
        catalog.onSearch = { _, _ -> if (fail) throw ApiError(503, "SERVER_BUSY") else cardsPage(0, 1, 1, 1) }
        val vm = vm()
        repeat(7) { vm.skip() }
        assertTrue(vm.state.value.results is FinderResults.Failed)
        fail = false
        vm.retry()
        assertTrue(vm.state.value.results is FinderResults.Ready)
    }

    @Test
    fun theDevicePositionReplacesTheCityAndGoesIntoTheSearch() {
        val vm = vm()
        vm.chooseCity(34)
        vm.chooseLocation(41.01, 28.97)
        assertNull(vm.state.value.answers.place)
        vm.chooseCity(6)
        assertNull(vm.state.value.answers.point)
        vm.chooseLocation(41.01, 28.97)
        repeat(3) { vm.skip() } // who, age, interest: now on the place step
        vm.next() // keep the position ("Devam"); skipping here would forget it
        repeat(3) { vm.skip() } // days, format, budget: the last step runs the search
        assertEquals(41.01, catalog.filtersSeen.last().lat)
        assertEquals(28.97, catalog.filtersSeen.last().lng)
    }
}
