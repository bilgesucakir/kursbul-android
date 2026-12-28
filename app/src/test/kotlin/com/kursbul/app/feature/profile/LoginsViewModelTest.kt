package com.kursbul.app.feature.profile

import com.kursbul.app.R
import com.kursbul.app.platform.GoogleResult
import com.kursbul.app.testing.FakeProfileBackend
import com.kursbul.app.testing.apiError
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.model.Identity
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
class LoginsViewModelTest {
    private val password = Identity("i1", Identity.PASSWORD, "x@example.com")
    private val google = Identity("i2", Identity.GOOGLE, "x@example.com")
    private var list = listOf(password)
    private val backend = FakeProfileBackend().apply { onIdentities = { list } }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm() = LoginsViewModel("a1", backend)

    @Test
    fun linkingGoogleSaysSoAndReadsTheListAgain() {
        val vm = vm()
        assertFalse(vm.state.value.has(Identity.GOOGLE))
        list = listOf(password, google)
        vm.onGoogle(GoogleResult.Token("token"))
        assertEquals(R.string.logins_linked, vm.state.value.done)
        assertTrue(vm.state.value.has(Identity.GOOGLE))
    }

    @Test
    fun aCancelledGoogleSheetSaysNothing() {
        val vm = vm()
        vm.onGoogle(GoogleResult.Cancelled)
        assertNull(vm.state.value.failed)
        assertEquals(listOf("identities"), backend.calls)
    }

    @Test
    fun unlinkingAsksFirst() {
        list = listOf(password, google)
        val vm = vm()
        vm.askUnlink(google)
        assertEquals(google, vm.state.value.unlinking)
        list = listOf(password)
        vm.unlink()
        assertTrue("unlink i2" in backend.calls)
        assertNull(vm.state.value.unlinking)
        assertEquals(R.string.logins_unlinked, vm.state.value.done)
    }

    @Test
    fun theOnlyWayInCannotBeRemoved() {
        backend.onUnlink = { throw apiError(409, "LAST_LOGIN_METHOD") }
        list = listOf(google)
        val vm = vm()
        vm.askUnlink(google)
        vm.unlink()
        assertEquals(ErrorText.Plain(R.string.error_last_login_method), vm.state.value.failed)
        assertNull(vm.state.value.done)
    }
}
