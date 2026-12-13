package com.kursbul.app.feature.search

import com.kursbul.app.R
import com.kursbul.app.testing.FakeCatalog
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.cardsPage
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiNetworkException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun startsWithTheFirstPageOfAllCoursesAndNoText() {
        catalog.onSearch = { _, _ -> cardsPage(page = 0, totalPages = 2, from = 1, count = 2) }
        val vm = vm()
        assertEquals(listOf(null to 0), catalog.searches)
        val s = vm.state.value
        assertEquals(listOf("c1", "c2"), s.items.map { it.id })
        assertTrue(s.hasMore)
        assertFalse(s.loading)
        assertNull(s.error)
    }

    @Test
    fun loadMoreAddsTheNextPageAndStopsAtTheEnd() {
        catalog.onSearch = { _, page -> if (page == 0) cardsPage(0, 2, 1, 2) else cardsPage(1, 2, 3, 2) }
        val vm = vm()
        vm.loadMore()
        assertEquals(listOf("c1", "c2", "c3", "c4"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.hasMore)
        assertFalse(vm.state.value.loadingMore)
        vm.loadMore()
        assertEquals(2, catalog.searches.size)
    }

    @Test
    fun loadMoreIsIgnoredWhileAPageIsOnItsWay() {
        val gate = CompletableDeferred<Unit>()
        catalog.onSearch = { _, page ->
            if (page == 1) gate.await()
            cardsPage(page, 3, page * 2 + 1, 2)
        }
        val vm = vm()
        vm.loadMore()
        assertTrue(vm.state.value.loadingMore)
        vm.loadMore()
        vm.loadMore()
        assertEquals(2, catalog.searches.size)
        gate.complete(Unit)
        assertEquals(4, vm.state.value.items.size)
        assertFalse(vm.state.value.loadingMore)
    }

    @Test
    fun anOverlappingPageDoesNotAddTheSameCourseTwice() {
        catalog.onSearch = { _, page -> if (page == 0) cardsPage(0, 2, 1, 2) else cardsPage(1, 2, 2, 2) }
        val vm = vm()
        vm.loadMore()
        assertEquals(listOf("c1", "c2", "c3"), vm.state.value.items.map { it.id })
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
    fun aNewSearchDropsAPageThatWasStillOnItsWay() {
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
        vm.onText("yeni")
        vm.submit()
        gate.complete(Unit)
        assertEquals(listOf("c9"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.loadingMore)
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
    fun aFailedNextPageKeepsTheListAndRetryAsksForThatPageAgain() {
        var failSecond = true
        catalog.onSearch = { _, page ->
            if (page == 1 && failSecond) throw apiError(500, "SERVER_ERROR")
            if (page == 0) cardsPage(0, 2, 1, 2) else cardsPage(1, 2, 3, 2)
        }
        val vm = vm()
        vm.loadMore()
        assertEquals(2, vm.state.value.items.size)
        assertNotNull(vm.state.value.moreError)
        assertNull(vm.state.value.error)
        vm.loadMore() // stays quiet until the person taps retry
        assertEquals(2, catalog.searches.size)
        failSecond = false
        vm.retry()
        assertEquals(4, vm.state.value.items.size)
        assertNull(vm.state.value.moreError)
        assertEquals(listOf(null to 0, null to 1, null to 1), catalog.searches)
    }

    @Test
    fun aRateLimitShowsTheWaitTime() {
        catalog.onSearch = { _, _ -> throw apiError(429, "TOO_MANY_REQUESTS", retryAfter = 30) }
        assertEquals(ErrorText.RateLimitWait(30), vm().state.value.error)
    }
}
