package com.kursbul.app.feature.applications

import com.kursbul.app.R
import com.kursbul.app.feature.search.LoadState
import com.kursbul.app.testing.FakeApplications
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.applicationDetail
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.HealthBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ApplicationDetailViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val api = FakeApplications()

    private fun vm() = ApplicationDetailViewModel("acc-1", "app-1", api)

    private fun ApplicationDetailViewModel.app() = (state.value.application as LoadState.Ready).value

    @Test
    fun readsTheApplicationOnOpening() {
        val vm = vm()
        assertEquals(listOf("get app-1"), api.calls)
        assertEquals(ApplicationStatus.SUBMITTED, vm.app().status)
    }

    @Test
    fun anUnknownApplicationIsNotFound() {
        api.onGet = { throw apiError(404, "APPLICATION_NOT_FOUND") }
        assertEquals(LoadState.NotFound, vm().state.value.application)
    }

    @Test
    fun aFailedReadCanBeRetried() {
        var calls = 0
        api.onGet = {
            calls++
            if (calls == 1) throw apiError(500, "SERVER_ERROR")
            applicationDetail(it)
        }
        val vm = vm()
        assertTrue(vm.state.value.application is LoadState.Failed)
        vm.retry()
        assertTrue(vm.state.value.application is LoadState.Ready)
    }

    @Test
    fun withdrawingAsksFirstAndSendsNothingUntilConfirmed() {
        val vm = vm()
        vm.ask(PendingAction.WITHDRAW)
        assertEquals(PendingAction.WITHDRAW, vm.state.value.pending)
        assertEquals(listOf("get app-1"), api.calls)
        vm.cancel()
        assertNull(vm.state.value.pending)
        assertEquals(listOf("get app-1"), api.calls)
    }

    @Test
    fun confirmingWithdrawShowsTheNewStatusAndTheDoneLine() {
        val vm = vm()
        vm.ask(PendingAction.WITHDRAW)
        vm.confirm()
        assertEquals("withdraw app-1", api.calls.last())
        assertEquals(ApplicationStatus.WITHDRAWN, vm.app().status)
        assertEquals(ApplicationNotice.Done(R.string.appdetail_withdrawn), vm.state.value.notice)
        assertNull(vm.state.value.pending)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun confirmingLeaveShowsTheNewStatus() {
        api.onGet = { applicationDetail(it, ApplicationStatus.ACCEPTED) }
        val vm = vm()
        vm.ask(PendingAction.LEAVE)
        vm.confirm()
        assertEquals("leave app-1", api.calls.last())
        assertEquals(ApplicationStatus.LEFT, vm.app().status)
        assertEquals(ApplicationNotice.Done(R.string.appdetail_left), vm.state.value.notice)
    }

    @Test
    fun withdrawingTheHealthConsentReadsTheApplicationAgainSoTheBlockIsGone() {
        var withdrawn = false
        api.onGet = {
            val base = applicationDetail(it)
            if (withdrawn) base else base.copy(health = HealthBlock(hasSupportNeeds = false))
        }
        api.onWithdrawHealth = { withdrawn = true }
        val vm = vm()
        assertTrue(vm.app().health != null)
        vm.ask(PendingAction.WITHDRAW_HEALTH)
        vm.confirm()
        assertEquals(listOf("get app-1", "withdrawHealth app-1", "get app-1"), api.calls)
        assertNull(vm.app().health)
        assertEquals(ApplicationNotice.Done(R.string.appdetail_health_withdrawn), vm.state.value.notice)
    }

    @Test
    fun aStatusThatMovedMeanwhileSaysSoAndShowsTheRealState() {
        var gets = 0
        api.onGet = {
            gets++
            applicationDetail(it, if (gets == 1) ApplicationStatus.SUBMITTED else ApplicationStatus.REJECTED)
        }
        api.onWithdraw = { throw apiError(409, "INVALID_STATUS_TRANSITION") }
        val vm = vm()
        vm.ask(PendingAction.WITHDRAW)
        vm.confirm()
        assertEquals(ApplicationNotice.Failed(ErrorText.Plain(R.string.error_app_status_changed)), vm.state.value.notice)
        assertEquals(ApplicationStatus.REJECTED, vm.app().status)
        assertNull(vm.state.value.pending)
    }

    @Test
    fun confirmWithoutAskingDoesNothing() {
        val vm = vm()
        vm.confirm()
        assertEquals(listOf("get app-1"), api.calls)
    }
}
