package com.kursbul.app.feature.profile

import com.kursbul.app.R
import com.kursbul.app.testing.FakeUserActions
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.savedPage
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.search.SavedCourses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SavedViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val actions = FakeUserActions()
    private val ids = SavedCourses(actions)

    private fun vm() = SavedViewModel("acc-1", actions, ids, pageSize = 2)

    @Test
    fun startsOnPage1AndShowsTheCountAndRows() {
        actions.onSaved = { savedPage(page = it, totalPages = 3, from = 1, count = 2, total = 5) }
        val s = vm().state.value
        assertEquals(listOf("page 0"), actions.calls)
        assertEquals(2, s.items.size)
        assertEquals(5L, s.totalElements)
        assertEquals(3, s.totalPages)
        assertEquals(1, s.page)
        assertFalse(s.loading)
    }

    @Test
    fun noSavedCoursesIsTheEmptyState() {
        val s = vm().state.value
        assertTrue(s.isEmpty)
    }

    @Test
    fun aFailedReadIsAnErrorAndRetryAsksAgain() {
        var calls = 0
        actions.onSaved = {
            calls++
            if (calls == 1) throw apiError(500, "SERVER_ERROR")
            savedPage(page = it, totalPages = 1, from = 1, count = 1, total = 1)
        }
        val vm = vm()
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.error)
        assertFalse(vm.state.value.isEmpty)
        vm.retry()
        assertNull(vm.state.value.error)
        assertEquals(1, vm.state.value.items.size)
    }

    @Test
    fun theNextRowsComeUnderTheShownOnesAndStopAtTheEnd() {
        actions.onSaved = { savedPage(page = it, totalPages = 3, from = it * 2 + 1, count = 2, total = 6) }
        val vm = vm()
        vm.loadMore()
        assertEquals("page 1", actions.calls.last())
        assertEquals(4, vm.state.value.items.size)
        vm.loadMore()
        assertEquals(6, vm.state.value.items.size)
        vm.loadMore()
        assertEquals(3, actions.calls.size)
    }

    @Test
    fun theHeartRemovesTheRowAndOffersUndoOnlyAfterTheApiSaidYes() {
        actions.onSaved = { savedPage(page = it, totalPages = 1, from = 1, count = 2, total = 2) }
        val vm = vm()
        val card = vm.state.value.items.first().card
        vm.unsave(card)
        val s = vm.state.value
        assertTrue(actions.calls.contains("unsave ${card.id}"))
        assertEquals(1, s.items.size)
        assertEquals(1L, s.totalElements)
        assertEquals(RemovedCourse(card.id, card.name), s.removed)
    }

    @Test
    fun aRefusedRemovalKeepsTheRowAndSaysWhy() {
        actions.onSaved = { savedPage(page = it, totalPages = 1, from = 1, count = 2, total = 2) }
        actions.onUnsave = { throw apiError(500, "SERVER_ERROR") }
        val vm = vm()
        vm.unsave(vm.state.value.items.first().card)
        assertEquals(2, vm.state.value.items.size)
        assertNull(vm.state.value.removed)
        assertNotNull(vm.state.value.failed)
    }

    @Test
    fun undoSavesTheCourseAgainAndReadsThePageAgain() {
        actions.onSaved = { savedPage(page = it, totalPages = 1, from = 1, count = 2, total = 2) }
        val vm = vm()
        val card = vm.state.value.items.first().card
        vm.unsave(card)
        vm.undo()
        assertTrue(actions.calls.contains("save ${card.id}"))
        assertNull(vm.state.value.removed)
        assertEquals(2, vm.state.value.items.size)
    }

    @Test
    fun aRemovedCourseReadsTheShownPagesAgainSoThatNoneIsSkipped() {
        actions.onSaved = { savedPage(page = it, totalPages = 3, from = it * 2 + 1, count = 2, total = 6) }
        val vm = vm()
        actions.onSaved = { savedPage(page = it, totalPages = 3, from = it * 2 + 2, count = 2, total = 5) }
        vm.unsave(vm.state.value.items.first().card)
        assertEquals("page 0", actions.calls.last())
        assertEquals(listOf("c2", "c3"), vm.state.value.items.map { it.card.id })
    }

    @Test
    fun theFirstResumeDoesNothingTheNextOneRefreshes() {
        val vm = vm()
        val before = actions.calls.size
        vm.onResumed()
        assertEquals(before, actions.calls.size)
        vm.onResumed()
        assertEquals(before + 1, actions.calls.size)
    }
}
