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
    fun goingToAPageAsksForItWithTheApisCountingFromZero() {
        actions.onSaved = { savedPage(page = it, totalPages = 3, from = it * 2 + 1, count = 2, total = 6) }
        val vm = vm()
        vm.goTo(3)
        assertEquals("page 2", actions.calls.last())
        assertEquals(3, vm.state.value.page)
        vm.goTo(9)
        vm.goTo(0)
        assertEquals(2, actions.calls.size)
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
    fun removingTheLastRowOfAPageShowsWhatIsThereNow() {
        var total = 3L
        actions.onSaved = {
            when {
                it == 1 && total == 3L -> savedPage(page = 1, totalPages = 2, from = 3, count = 1, total = total)
                it == 1 -> com.kursbul.core.model.Page(items = emptyList(), page = 1, size = 2, totalElements = total, totalPages = 1)
                else -> savedPage(page = 0, totalPages = if (total == 3L) 2 else 1, from = 1, count = 2, total = total)
            }
        }
        val vm = vm()
        vm.goTo(2)
        total = 2L
        vm.unsave(vm.state.value.items.single().card)
        // page 2 is gone: the list falls back to page 1
        assertEquals(1, vm.state.value.page)
        assertEquals(2, vm.state.value.items.size)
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
