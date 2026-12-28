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
import com.kursbul.core.search.OwnQuery
import com.kursbul.core.search.OwnSort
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
    fun readsEveryApplicationAtTheStart() {
        api.onList = { _, page -> applicationsPage(page = page, totalPages = 3, from = page * 2 + 1, count = 2, total = 6) }
        val s = vm().state.value
        assertEquals(listOf("list ALL 0", "list ALL 1", "list ALL 2"), api.calls)
        assertEquals(6, s.items.size)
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
    fun theStatusAndTheSearchWorkOnThePhone() {
        api.onList = { _, page -> applicationsPage(page = page, totalPages = 2, from = page * 2 + 1, count = 2, status = if (page == 0) ApplicationStatus.SUBMITTED else ApplicationStatus.ACCEPTED) }
        val vm = vm()
        val asked = api.calls.size
        vm.filter(ApplicationStatus.ACCEPTED)
        assertEquals(listOf("a3", "a4"), vm.state.value.items.map { it.id })
        vm.query(OwnQuery(text = "no such course"))
        assertTrue(vm.state.value.items.isEmpty())
        assertFalse("there are applications, so the tools stay", vm.state.value.isEmpty)
        vm.clear()
        vm.query(OwnQuery(sort = OwnSort.OLDEST))
        assertEquals(listOf("a4", "a3", "a2", "a1"), vm.state.value.items.map { it.id })
        assertEquals("nothing is asked again", asked, api.calls.size)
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
    fun aRefreshReadsTheListAgain() {
        var pages = 2
        api.onList = { _, page -> applicationsPage(page = page, totalPages = pages, from = page * 2 + 1, count = 2, total = pages * 2L) }
        val vm = vm()
        assertEquals(4, vm.state.value.items.size)
        pages = 1
        vm.refresh()
        assertFalse(vm.state.value.refreshing)
        assertEquals(2, vm.state.value.items.size)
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
