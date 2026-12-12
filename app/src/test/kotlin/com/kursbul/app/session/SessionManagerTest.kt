package com.kursbul.app.session

import com.kursbul.app.testing.FakeAuthBackend
import com.kursbul.app.testing.account
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.tokens
import com.kursbul.app.ui.navigation.Side
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.auth.SessionState
import com.kursbul.core.model.AccountType
import com.kursbul.core.model.SignInOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {
    private val backend = FakeAuthBackend()

    @Test
    fun startsQuietlyAndNoStoredTokenMeansSignedOut() = runTest(UnconfinedTestDispatcher()) {
        val manager = SessionManager(backend, backgroundScope)
        assertEquals(AppState.Starting, manager.state.value)
        manager.start()
        assertEquals(AppState.SignedOut, manager.state.value)
        assertFalse("account" in backend.calls)
    }

    @Test
    fun aStoredTokenRefreshesThenLoadsTheAccountAndPicksTheUserSide() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertEquals(listOf("restore", "account"), backend.calls)
        val s = manager.state.value as AppState.Ready
        assertEquals(Side.USER, s.side)
    }

    @Test
    fun aProviderManagerGetsTheKurumSide() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it, AccountType.PROVIDER_MANAGER) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertEquals(Side.KURUM, (manager.state.value as AppState.Ready).side)
    }

    @Test
    fun anAdminGetsTheWebsiteMessage() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it, AccountType.ADMIN) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertTrue(manager.state.value is AppState.Admin)
    }

    @Test
    fun anUnverifiedEmailComesBeforeTheLegalUpdate() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it, verified = false, legalUpdate = true) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertTrue(manager.state.value is AppState.NeedsVerification)
    }

    @Test
    fun legalUpdateRequiredShowsTheAcceptScreenFirst() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it, legalUpdate = true) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertTrue(manager.state.value is AppState.NeedsLegal)
    }

    @Test
    fun aNetworkFailureAtStartKeepsTheTokenAndOffersARetry() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { throw ApiNetworkException(IOException("offline")) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertTrue(manager.state.value is AppState.StartFailed)
        assertFalse("signOut" in backend.calls)

        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it) }
        manager.start()
        assertTrue(manager.state.value is AppState.Ready)
    }

    @Test
    fun aRejectedAccountCallAtStartSignsOut() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { throw apiError(401, "UNAUTHENTICATED") }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertEquals(AppState.SignedOut, manager.state.value)
        assertTrue("signOut" in backend.calls)
    }

    @Test
    fun aSignInStartsTheSessionAndMovesToTheAccountsScreen() = runTest(UnconfinedTestDispatcher()) {
        backend.onAccount = { account(it, AccountType.PROVIDER_MANAGER) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertNull(manager.handle(SignInOutcome.Session(tokens())))
        assertEquals(Side.KURUM, (manager.state.value as AppState.Ready).side)
    }

    @Test
    fun anOutcomeThatIsNotASessionIsGivenBack() = runTest(UnconfinedTestDispatcher()) {
        val manager = SessionManager(backend, backgroundScope)
        val outcome = SignInOutcome.TwoFactorRequired("challenge", 300)
        assertEquals(outcome, manager.handle(outcome))
        assertFalse("begin" in backend.calls)
    }

    @Test
    fun ifTheAccountCannotBeLoadedAfterSignInTheSessionIsDropped() = runTest(UnconfinedTestDispatcher()) {
        backend.onAccount = { throw ApiNetworkException(IOException("offline")) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        try {
            manager.onSignedIn(tokens())
            fail("expected the failure to be rethrown")
        } catch (e: ApiNetworkException) {
            // shown by the form
        }
        assertEquals(AppState.SignedOut, manager.state.value)
        assertEquals(SessionState.SignedOut, backend.state.value)
    }

    @Test
    fun aSessionThatEndsByItselfSignsTheAppOut() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        backend.state.value = SessionState.SignedIn("acc-1", true)
        backend.state.value = SessionState.SignedOut
        assertEquals(AppState.SignedOut, manager.state.value)
    }

    @Test
    fun theInitialSignedOutStateOfTheSessionDoesNotCancelTheStart() = runTest(UnconfinedTestDispatcher()) {
        val manager = SessionManager(backend, backgroundScope)
        assertEquals(AppState.Starting, manager.state.value)
    }

    @Test
    fun signOutEndsTheSession() = runTest(UnconfinedTestDispatcher()) {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        manager.signOut()
        assertEquals(AppState.SignedOut, manager.state.value)
        assertTrue("signOut" in backend.calls)
    }

    @Test
    fun afterTheEmailIsVerifiedTheAccountIsLoadedAgain() = runTest(UnconfinedTestDispatcher()) {
        var verified = false
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it, verified = verified) }
        val manager = SessionManager(backend, backgroundScope)
        manager.start()
        assertTrue(manager.state.value is AppState.NeedsVerification)
        verified = true
        manager.refreshAccount()
        assertTrue(manager.state.value is AppState.Ready)
    }
}
