package com.kursbul.app.feature.applications

import com.kursbul.app.R
import com.kursbul.app.testing.FakeApplications
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.applicationDetail
import com.kursbul.app.testing.applicationSummary
import com.kursbul.app.testing.applicationsPage
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.components.PillKind
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ApplicationTryout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class ApplicationsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val api = FakeApplications()

    private fun vm() = ApplicationsViewModel("acc-1", api, pageSize = 2)

    @Test
    fun startsOnPage1AndShowsTheCountAndRows() {
        api.onList = { _, page -> applicationsPage(page = page, totalPages = 3, from = 1, count = 2, total = 5) }
        val s = vm().state.value
        assertEquals(listOf("list ALL 0"), api.calls)
        assertEquals(2, s.items.size)
        assertEquals(5L, s.totalElements)
        assertEquals(3, s.totalPages)
        assertFalse(s.loading)
    }

    @Test
    fun noApplicationsIsTheEmptyState() {
        assertTrue(vm().state.value.isEmpty)
    }

    @Test
    fun aFailedReadIsAnErrorAndRetryAsksAgain() {
        var calls = 0
        api.onList = { _, page ->
            calls++
            if (calls == 1) throw apiError(500, "SERVER_ERROR")
            applicationsPage(page = page, totalPages = 1, from = 1, count = 1, total = 1)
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
        api.onList = { _, page -> applicationsPage(page = page, totalPages = 3, from = page * 2 + 1, count = 2, total = 6) }
        val vm = vm()
        vm.loadMore()
        assertEquals("list ALL 1", api.calls.last())
        assertEquals(4, vm.state.value.items.size)
        vm.loadMore()
        assertEquals(6, vm.state.value.items.size)
        vm.loadMore()
        assertEquals(3, api.calls.size)
    }

    @Test
    fun aFilterAsksForThatStatusFromTheFirstPage() {
        api.onList = { status, page -> applicationsPage(page = page, totalPages = 2, from = 1, count = 2, status = status ?: ApplicationStatus.SUBMITTED) }
        val vm = vm()
        vm.loadMore()
        vm.filter(ApplicationStatus.ACCEPTED)
        assertEquals("list ACCEPTED 0", api.calls.last())
        assertEquals(1, vm.state.value.page)
        assertEquals(ApplicationStatus.ACCEPTED, vm.state.value.status)
        vm.filter(ApplicationStatus.ACCEPTED)
        assertEquals(3, api.calls.size)
        vm.filter(null)
        assertEquals("list ALL 0", api.calls.last())
    }

    @Test
    fun aRowThatWaitsForATryoutReadsItsDetails() {
        val at = Instant.parse("2026-12-24T09:00:00Z")
        api.onList = { _, page ->
            applicationsPage(page = page, totalPages = 1, from = 1, count = 1, total = 1, status = ApplicationStatus.TRYOUT_PENDING)
        }
        api.onGet = { applicationDetail(it, ApplicationStatus.TRYOUT_PENDING).copy(tryout = ApplicationTryout(at, "Salon 2")) }
        val s = vm().state.value
        assertEquals(listOf("list ALL 0", "get a1"), api.calls)
        assertEquals(at, s.tryouts["a1"]?.at)
    }

    @Test
    fun aFailedTryoutReadLeavesTheLineOutAndKeepsTheList() {
        api.onList = { _, page -> applicationsPage(page = page, totalPages = 1, from = 1, count = 1, total = 1, status = ApplicationStatus.TRYOUT_PENDING) }
        api.onGet = { throw apiError(500, "SERVER_ERROR") }
        val s = vm().state.value
        assertTrue(s.tryouts.isEmpty())
        assertEquals(1, s.items.size)
        assertNull(s.error)
    }

    @Test
    fun otherStatusesNeverReadTheirDetails() {
        api.onList = { _, _ -> applicationsPage(page = 0, totalPages = 1, from = 1, count = 2, total = 2) }
        vm()
        assertEquals(listOf("list ALL 0"), api.calls)
    }

    @Test
    fun refreshKeepsTheRowsAndAsksForTheSamePageAgain() {
        api.onList = { _, page -> applicationsPage(page = page, totalPages = 2, from = 1, count = 2, total = 4) }
        val vm = vm()
        vm.refresh()
        assertEquals(listOf("list ALL 0", "list ALL 0"), api.calls)
        assertFalse(vm.state.value.refreshing)
        assertEquals(2, vm.state.value.items.size)
    }

    @Test
    fun aRefreshReadsEveryShownPageAndStopsWhenTheListGotShorter() {
        var pages = 2
        api.onList = { _, page -> applicationsPage(page = page, totalPages = pages, from = page * 2 + 1, count = 2, total = pages * 2L) }
        val vm = vm()
        vm.loadMore()
        vm.refresh()
        assertEquals(4, vm.state.value.items.size)
        pages = 1
        vm.refresh()
        assertEquals(2, vm.state.value.items.size)
        assertEquals(1, vm.state.value.page)
    }

    @Test
    fun statusPillsUseTheWebColours() {
        assertEquals(PillKind.SUCCESS, ApplicationStatus.ACCEPTED.pillKind())
        assertEquals(PillKind.WARNING, ApplicationStatus.TRYOUT_PENDING.pillKind())
        for (s in listOf(ApplicationStatus.REJECTED, ApplicationStatus.REMOVED, ApplicationStatus.COURSE_DELETED)) {
            assertEquals(PillKind.DANGER, s.pillKind())
        }
        assertEquals(PillKind.SENT, ApplicationStatus.SUBMITTED.pillKind())
        assertEquals(PillKind.INFO, ApplicationStatus.IN_REVIEW.pillKind())
        assertEquals(PillKind.LEFT, ApplicationStatus.LEFT.pillKind())
        assertEquals(PillKind.NEUTRAL, ApplicationStatus.WITHDRAWN.pillKind())
    }

    @Test
    fun everyStatusHasItsOwnWord() {
        val all = ApplicationStatus.entries.map { it.textRes() }
        assertEquals(all.size, all.toSet().size)
        assertEquals(R.string.status_tryout_pending, ApplicationStatus.TRYOUT_PENDING.textRes())
        assertEquals("a1", applicationSummary("a1").id)
    }
}
