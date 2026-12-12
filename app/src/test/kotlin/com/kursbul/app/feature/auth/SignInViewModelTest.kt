package com.kursbul.app.feature.auth

import androidx.lifecycle.SavedStateHandle
import com.kursbul.app.R
import com.kursbul.app.platform.GoogleResult
import com.kursbul.app.session.AppState
import com.kursbul.app.session.AppleReturnInbox
import com.kursbul.app.session.PendingSocialSignup
import com.kursbul.app.session.SessionManager
import com.kursbul.app.testing.FakeAuthBackend
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.account
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.tokens
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.auth.AppleAuthorize
import com.kursbul.core.model.SignInOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val backend = FakeAuthBackend()
    private val scope: CoroutineScope = TestScope(UnconfinedTestDispatcher())
    private val manager = SessionManager(backend, scope)
    private val pending = PendingSocialSignup()
    private val inbox = AppleReturnInbox()

    private fun vm(saved: SavedStateHandle = SavedStateHandle()) = SignInViewModel(backend, manager, pending, inbox, saved)

    private fun SignInViewModel.fill() {
        onEmail(" ayse@example.com ")
        onPassword("Sifre12345")
    }

    private val social = SignInOutcome.SignupRequired("signup-token", "ayse@example.com", "Ayse", null)

    @Test
    fun passwordSignInStartsTheSessionWithTheTrimmedEmail() {
        var sentEmail: String? = null
        backend.onLogin = { email, _ ->
            sentEmail = email
            SignInOutcome.Session(tokens())
        }
        backend.onAccount = { account(it) }
        val vm = vm()
        vm.fill()
        vm.submit()
        assertEquals("ayse@example.com", sentEmail)
        assertTrue(manager.state.value is AppState.Ready)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun nothingIsSentWithoutEmailAndPassword() {
        val vm = vm()
        vm.submit()
        vm.onEmail("a@b.co")
        vm.submit()
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun anUnverifiedAccountContinuesToTheVerifyScreen() {
        backend.onLogin = { _, _ -> SignInOutcome.Session(tokens(verified = false)) }
        backend.onAccount = { account(it, verified = false) }
        val vm = vm()
        vm.fill()
        vm.submit()
        assertTrue(manager.state.value is AppState.NeedsVerification)
    }

    @Test
    fun signupRequiredKeepsTheTokenInMemoryAndOpensTheForm() {
        backend.onLogin = { _, _ -> social }
        val vm = vm()
        vm.fill()
        vm.submit()
        assertEquals(social, pending.current)
        assertTrue(vm.state.value.goToSocialSignup)
        assertFalse("begin" in backend.calls)
        vm.onSocialSignupOpened()
        assertFalse(vm.state.value.goToSocialSignup)
    }

    @Test
    fun twoFactorSaysAdminSignInIsOnTheWebsite() {
        backend.onLogin = { _, _ -> SignInOutcome.TwoFactorRequired("challenge", 300) }
        val vm = vm()
        vm.fill()
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.login_two_factor_web), vm.state.value.error)
        assertFalse("begin" in backend.calls)
    }

    @Test
    fun errorsShowOurOwnTextPerCode() {
        backend.onLogin = { _, _ -> throw apiError(401, "INVALID_CREDENTIALS") }
        val vm = vm()
        vm.fill()
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.error_invalid_credentials), vm.state.value.error)
        assertFalse(vm.state.value.busy)

        backend.onLogin = { _, _ -> throw apiError(429, "TOO_MANY_REQUESTS", retryAfter = 42) }
        vm.submit()
        assertEquals(ErrorText.RateLimitWait(42), vm.state.value.error)

        backend.onLogin = { _, _ -> throw ApiNetworkException(IOException("offline")) }
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.error_network), vm.state.value.error)

        backend.onLogin = { _, _ -> throw apiError(403, "ACCOUNT_DISABLED") }
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.error_account_disabled), vm.state.value.error)
    }

    @Test
    fun anUnknownAnswerIsAGenericError() {
        backend.onLogin = { _, _ -> SignInOutcome.Unknown }
        val vm = vm()
        vm.fill()
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.error)
    }

    // Google

    @Test
    fun googleTokenSignsIn() {
        backend.onGoogle = { SignInOutcome.Session(tokens()) }
        backend.onAccount = { account(it) }
        val vm = vm()
        vm.onGoogleResult(GoogleResult.Token("google-id-token"))
        assertEquals("google-id-token", backend.lastGoogleToken)
        assertTrue(manager.state.value is AppState.Ready)
    }

    @Test
    fun googleSignupRequiredOpensTheForm() {
        backend.onGoogle = { social }
        val vm = vm()
        vm.onGoogleResult(GoogleResult.Token("t"))
        assertTrue(vm.state.value.goToSocialSignup)
        assertNotNull(pending.current)
    }

    @Test
    fun googleCancelAndNoAccountAreQuiet() {
        val vm = vm()
        vm.onGoogleResult(GoogleResult.Cancelled)
        vm.onGoogleResult(GoogleResult.NoCredential)
        assertNull(vm.state.value.error)
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun googleFailureIsAGenericError() {
        val vm = vm()
        vm.onGoogleResult(GoogleResult.Failed)
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.error)
    }

    @Test
    fun googleServerErrorsUseOurTexts() {
        backend.onGoogle = { throw apiError(401, "INVALID_SOCIAL_TOKEN") }
        val vm = vm()
        vm.onGoogleResult(GoogleResult.Token("t"))
        assertEquals(ErrorText.Plain(R.string.error_invalid_social_token), vm.state.value.error)
        backend.onGoogle = { throw apiError(409, "ACCOUNT_EXISTS_UNVERIFIED") }
        vm.onGoogleResult(GoogleResult.Token("t"))
        assertEquals(ErrorText.Plain(R.string.error_account_exists_unverified), vm.state.value.error)
    }

    // Apple

    private fun stateOf(url: String): String = url.toHttpUrl().queryParameter("state")!!

    private fun link(handoff: String, state: String) = "https://kursbul.app/auth/apple/android?handoff=$handoff&state=$state"

    @Test
    fun appleOpensAppleWithAHashedNonceAndKeepsTheRawNonceAndStateInTheSavedHandle() {
        val saved = SavedStateHandle()
        val vm = vm(saved)
        val url = vm.beginApple().toHttpUrl()
        val rawNonce = saved.get<String>("apple_nonce")!!
        assertEquals(stateOf(url.toString()), saved.get<String>("apple_state"))
        assertEquals(AppleAuthorize.sha256Hex(rawNonce), url.queryParameter("nonce"))
        assertFalse(url.toString().contains(rawNonce))
        assertEquals("com.kursbul.web", url.queryParameter("client_id"))
    }

    @Test
    fun appleReturnWithTheRightStateTradesTheHandoffForASession() {
        backend.onAppleHandoff = { _, _ -> SignInOutcome.Session(tokens()) }
        backend.onAccount = { account(it) }
        val saved = SavedStateHandle()
        val vm = vm(saved)
        val url = vm.beginApple()
        val rawNonce = saved.get<String>("apple_nonce")!!
        vm.onAppleReturn(link("handoff-1", stateOf(url)))
        assertEquals("handoff-1" to rawNonce, backend.lastHandoff)
        assertTrue(manager.state.value is AppState.Ready)
        assertNull("the nonce is spent", saved.get<String>("apple_nonce"))
        assertNull(saved.get<String>("apple_state"))
    }

    @Test
    fun appleReturnWithAnotherStateIsRefusedWithoutACall() {
        val vm = vm()
        vm.beginApple()
        vm.onAppleReturn(link("handoff-1", "some-other-state"))
        assertFalse("handoff" in backend.calls)
        assertEquals(ErrorText.Plain(R.string.error_invalid_apple_handoff), vm.state.value.error)
    }

    @Test
    fun appleReturnWhenNoSignInWasStartedIsRefused() {
        val vm = vm()
        vm.onAppleReturn(link("handoff-1", "anything-at-all"))
        assertFalse("handoff" in backend.calls)
        assertNotNull(vm.state.value.error)
    }

    @Test
    fun aRefusedReturnKeepsTheRealFlowAlive() {
        backend.onAppleHandoff = { _, _ -> SignInOutcome.Session(tokens()) }
        backend.onAccount = { account(it) }
        val vm = vm()
        val real = stateOf(vm.beginApple())
        vm.onAppleReturn(link("forged", "wrong-state"))
        vm.onAppleReturn(link("handoff-1", real))
        assertTrue("handoff" in backend.calls)
        assertTrue(manager.state.value is AppState.Ready)
    }

    @Test
    fun aHandoffWorksOnlyOnce() {
        backend.onAppleHandoff = { _, _ -> throw apiError(401, "INVALID_APPLE_HANDOFF") }
        val vm = vm()
        val state = stateOf(vm.beginApple())
        vm.onAppleReturn(link("handoff-1", state))
        assertEquals(ErrorText.Plain(R.string.error_invalid_apple_handoff), vm.state.value.error)
        backend.calls.clear()
        vm.onAppleReturn(link("handoff-1", state))
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun appleCancelIsQuietAndAppleFailureShowsAnError() {
        val vm = vm()
        val s1 = stateOf(vm.beginApple())
        vm.onAppleReturn("https://kursbul.app/auth/apple/android?error=cancelled&state=$s1")
        assertNull(vm.state.value.error)

        val s2 = stateOf(vm.beginApple())
        vm.onAppleReturn("https://kursbul.app/auth/apple/android?error=failed&state=$s2")
        assertEquals(ErrorText.Plain(R.string.error_invalid_apple_handoff), vm.state.value.error)
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun appleSignupRequiredOpensTheForm() {
        backend.onAppleHandoff = { _, _ -> social }
        val vm = vm()
        vm.onAppleReturn(link("h", stateOf(vm.beginApple())))
        assertTrue(vm.state.value.goToSocialSignup)
        assertEquals(social, pending.current)
    }

    @Test
    fun theFlowSurvivesProcessDeathBecauseTheSavedHandleKeepsTheNonceAndState() {
        backend.onAppleHandoff = { _, _ -> SignInOutcome.Session(tokens()) }
        backend.onAccount = { account(it) }
        val saved = SavedStateHandle()
        val state = stateOf(vm(saved).beginApple())
        val rawNonce = saved.get<String>("apple_nonce")!!
        // The first ViewModel is gone; a new one is made from the restored handle.
        val restored = vm(SavedStateHandle(mapOf("apple_nonce" to rawNonce, "apple_state" to state)))
        restored.onAppleReturn(link("handoff-1", state))
        assertEquals("handoff-1" to rawNonce, backend.lastHandoff)
    }

    @Test
    fun theAddressFromTheAppLinkReachesTheScreenThroughTheInbox() {
        backend.onAppleHandoff = { _, _ -> SignInOutcome.Session(tokens()) }
        backend.onAccount = { account(it) }
        val vm = vm()
        val state = stateOf(vm.beginApple())
        inbox.offer(link("handoff-1", state))
        assertNull("taken from the inbox", inbox.pending.value)
        assertTrue(manager.state.value is AppState.Ready)
    }

    @Test
    fun ifTheBrowserCannotBeOpenedTheFlowIsDroppedWithAnError() {
        val vm = vm()
        vm.beginApple()
        vm.appleOpenFailed()
        assertEquals(ErrorText.Plain(R.string.login_browser_failed), vm.state.value.error)
    }
}
