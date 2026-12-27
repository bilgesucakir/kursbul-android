package com.kursbul.app.feature.search

import com.kursbul.app.R
import com.kursbul.app.testing.FakeCatalog
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.cardsPage
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.core.api.ApiNetworkException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class SearchViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val catalog = FakeCatalog()

    private fun vm() = SearchViewModel(catalog, pageSize = 2)

    @Test
    fun startsOnPage1OfAllCoursesWithNoText() {
        catalog.onSearch = { _, _ -> cardsPage(page = 0, totalPages = 3, from = 1, count = 2) }
        val vm = vm()
        assertEquals(listOf(null to 0), catalog.searches)
        val s = vm.state.value
        assertEquals(listOf("c1", "c2"), s.items.map { it.id })
        assertEquals(1, s.page)
        assertEquals(3, s.totalPages)
        assertFalse(s.loading)
        assertNull(s.error)
    }

    @Test
    fun theNextCoursesComeUnderTheShownOnes() {
        catalog.onSearch = { _, page -> cardsPage(page, 3, page * 2 + 1, 2) }
        val vm = vm()
        vm.loadMore()
        assertEquals(listOf("c1", "c2", "c3", "c4"), vm.state.value.items.map { it.id })
        assertEquals(2, vm.state.value.page)
        assertEquals(null to 1, catalog.searches.last())
    }

    @Test
    fun aCourseThatMovedToTheNextPageIsShownOnce() {
        catalog.onSearch = { _, page -> if (page == 0) cardsPage(0, 2, 1, 2) else cardsPage(1, 2, 2, 2) }
        val vm = vm()
        vm.loadMore()
        assertEquals(listOf("c1", "c2", "c3"), vm.state.value.items.map { it.id })
    }

    @Test
    fun nothingIsAskedAfterTheLastPage() {
        catalog.onSearch = { _, page -> cardsPage(page, 2, page * 2 + 1, 2) }
        val vm = vm()
        vm.loadMore()
        vm.loadMore()
        assertEquals(2, catalog.searches.size)
    }

    @Test
    fun aSinglePageStillHasPage1() {
        catalog.onSearch = { _, _ -> cardsPage(0, 0, 0, 0, total = 0) }
        assertEquals(1, vm().state.value.totalPages)
    }

    @Test
    fun aNewSearchGoesBackToPage1() {
        catalog.onSearch = { _, page -> cardsPage(page, 3, page * 2 + 1, 2) }
        val vm = vm()
        vm.loadMore()
        vm.onText("yüzme")
        vm.submit()
        assertEquals("yüzme" to 0, catalog.searches.last())
        assertEquals(1, vm.state.value.page)
    }

    @Test
    fun aTextSearchStartsOverWithTheTrimmedTextAndNoSort() {
        catalog.onSearch = { _, _ -> cardsPage(0, 1, 1, 1) }
        val vm = vm()
        vm.onText("  yüzme ")
        vm.submit()
        assertEquals("yüzme" to 0, catalog.searches.last())
        assertEquals("yüzme", vm.state.value.submitted)
        assertEquals("yüzme", vm.state.value.text)
    }

    @Test
    fun aBlankTextSearchesWithoutText() {
        catalog.onSearch = { _, _ -> cardsPage(0, 1, 1, 1) }
        val vm = vm()
        vm.onText("   ")
        vm.submit()
        assertNull(catalog.searches.last().first)
        assertNull(vm.state.value.submitted)
    }

    @Test
    fun theTypedTextIsCutAtTheApiLimit() {
        val vm = vm()
        vm.onText("a".repeat(130))
        assertEquals(100, vm.state.value.text.length)
    }

    @Test
    fun clearGoesBackToAllCoursesOnlyWhenATextWasSearched() {
        catalog.onSearch = { _, _ -> cardsPage(0, 1, 1, 1) }
        val vm = vm()
        vm.onText("piyano")
        vm.clear()
        assertEquals("", vm.state.value.text)
        assertEquals(1, catalog.searches.size)
        vm.onText("piyano")
        vm.submit()
        vm.clear()
        assertNull(vm.state.value.submitted)
        assertEquals(listOf(null to 0, "piyano" to 0, null to 0), catalog.searches)
    }

    @Test
    fun anOlderPageStillOnItsWayIsDropped() {
        val gate = CompletableDeferred<Unit>()
        catalog.onSearch = { text, page ->
            if (text == null && page == 1) {
                gate.await()
                cardsPage(1, 2, 3, 2)
            } else if (text == "yeni") {
                cardsPage(0, 1, 9, 1)
            } else {
                cardsPage(0, 2, 1, 2)
            }
        }
        val vm = vm()
        vm.loadMore()
        assertEquals(MoreState.LOADING, vm.state.value.more)
        vm.onText("yeni")
        vm.submit()
        gate.complete(Unit)
        assertEquals(listOf("c9"), vm.state.value.items.map { it.id })
        assertEquals(1, vm.state.value.page)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun noResultsIsTheEmptyState() {
        catalog.onSearch = { _, _ -> cardsPage(0, 0, 0, 0, total = 0) }
        val s = vm().state.value
        assertTrue(s.isEmpty)
        assertNull(s.error)
    }

    @Test
    fun aFailedFirstPageIsAnErrorAndRetryLoadsItAgain() {
        var fail = true
        catalog.onSearch = { _, _ ->
            if (fail) throw ApiNetworkException(IOException("offline"))
            cardsPage(0, 1, 1, 2)
        }
        val vm = vm()
        assertEquals(ErrorText.Plain(R.string.error_network), vm.state.value.error)
        assertFalse(vm.state.value.loading)
        assertFalse(vm.state.value.isEmpty)
        fail = false
        vm.retry()
        assertNull(vm.state.value.error)
        assertEquals(2, vm.state.value.items.size)
    }

    @Test
    fun failedNextCoursesKeepTheListAndCanBeAskedAgain() {
        var failSecond = true
        catalog.onSearch = { _, page ->
            if (page == 1 && failSecond) throw apiError(500, "SERVER_ERROR")
            cardsPage(page, 2, page * 2 + 1, 2)
        }
        val vm = vm()
        vm.loadMore()
        assertEquals(MoreState.FAILED, vm.state.value.more)
        assertNull(vm.state.value.error)
        assertEquals(listOf("c1", "c2"), vm.state.value.items.map { it.id })
        failSecond = false
        vm.loadMore()
        assertEquals(MoreState.IDLE, vm.state.value.more)
        assertEquals(listOf("c1", "c2", "c3", "c4"), vm.state.value.items.map { it.id })
        assertEquals(listOf(null to 0, null to 1, null to 1), catalog.searches)
    }

    @Test
    fun aRateLimitShowsTheWaitTime() {
        catalog.onSearch = { _, _ -> throw apiError(429, "TOO_MANY_REQUESTS", retryAfter = 30) }
        assertEquals(ErrorText.RateLimitWait(30), vm().state.value.error)
    }
}
