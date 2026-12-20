package com.kursbul.app.feature.profile

import com.kursbul.app.R
import com.kursbul.app.testing.FakeProfileBackend
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.model.SessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SessionsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val backend = FakeProfileBackend()
    private var signedOut = 0
    private val here = SessionInfo(id = "s1", deviceLabel = "Android app (Test)", current = true)
    private val other = SessionInfo(id = "s2")

    private fun vm() = SessionsViewModel("acc-1", backend) { signedOut++ }

    @Test
    fun loadsTheDevices() {
        backend.onSessions = { listOf(here, other) }
        assertEquals(listOf(here, other), vm().state.value.sessions)
    }

    @Test
    fun aFailedReadShowsTheErrorAndRetryLoadsAgain() {
        var calls = 0
        backend.onSessions = {
            calls++
            if (calls == 1) throw apiError(500, "SERVER_ERROR")
            listOf(here)
        }
        val vm = vm()
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.loadError)
        vm.load()
        assertEquals(listOf(here), vm.state.value.sessions)
        assertEquals(null, vm.state.value.loadError)
    }

    @Test
    fun endingOneSessionReloadsTheListAndSaysSo() {
        var ended = false
        backend.onSessions = { if (ended) listOf(here) else listOf(here, other) }
        backend.onEnd = { ended = true }
        val vm = vm()
        vm.end("s2")
        assertTrue(vm.state.value.ended)
        assertFalse(vm.state.value.busy)
        assertEquals(listOf(here), vm.state.value.sessions)
        assertEquals(0, signedOut)
    }

    @Test
    fun aSessionThatIsAlreadyGoneShowsOurWords() {
        backend.onEnd = { throw apiError(404, "SESSION_NOT_FOUND") }
        val vm = vm()
        vm.end("s2")
        assertEquals(ErrorText.Plain(R.string.error_session_not_found), vm.state.value.failed)
        assertFalse(vm.state.value.ended)
    }

    @Test
    fun signingOutEverywhereSignsThisPhoneOutToo() {
        val vm = vm()
        vm.endAll()
        assertTrue(backend.calls.contains("revokeAll"))
        assertEquals(1, signedOut)
    }

    @Test
    fun aRefusedSignOutEverywhereKeepsTheSession() {
        backend.onRevokeAll = { throw apiError(500, "SERVER_ERROR") }
        val vm = vm()
        vm.endAll()
        assertEquals(0, signedOut)
        assertNotNull(vm.state.value.failed)
        assertFalse(vm.state.value.busy)
    }
}
