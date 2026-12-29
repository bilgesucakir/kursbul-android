package com.kursbul.app.feature.auth

import com.kursbul.app.R
import com.kursbul.app.session.AppState
import com.kursbul.app.session.PendingSocialSignup
import com.kursbul.app.session.SessionManager
import com.kursbul.app.testing.FakeAuthBackend
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.account
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.tokens
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.model.SignInOutcome
import com.kursbul.core.model.SignUpAccountType
import com.kursbul.core.validation.ValidationError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class FormViewModelsTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val main = MainDispatcherRule(dispatcher)

    private val backend = FakeAuthBackend()
    private val testScope = TestScope(dispatcher)
    private val scope: CoroutineScope = testScope
    private val manager = SessionManager(backend, scope)

    // Sign up

    private fun RegisterViewModel.fillValid() {
        onFirstName("Ayşe")
        onLastName("Yılmaz")
        onEmail("ayse@example.com")
        onPassword("Sifre12345")
        onDay(7)
        onMonth(5)
        onYear(1990)
        onTerms(true)
        onPrivacy(true)
    }

    @Test
    fun signUpSendsTheCurrentVersionsFromTheApiThenSignsIn() {
        backend.onLogin = { _, _ -> SignInOutcome.Session(tokens(verified = false)) }
        backend.onAccount = { account(it, verified = false) }
        val vm = RegisterViewModel(backend, manager)
        vm.fillValid()
        vm.submit()
        val sent = backend.lastRegister!!
        assertEquals("2026-12-01", sent.acceptedTermsVersion)
        assertEquals("2026-12-01", sent.acceptedPrivacyVersion)
        assertEquals(LocalDate.of(1990, 5, 7), sent.birthDate)
        assertEquals(SignUpAccountType.USER, sent.accountType)
        assertEquals(listOf("legalVersions", "register", "login", "begin", "account"), backend.calls)
        // After sign-up the next step is the verify-email screen.
        assertTrue(manager.state.value is AppState.NeedsVerification)
    }

    @Test
    fun aProviderAccountTypeIsSent() {
        backend.onLogin = { _, _ -> SignInOutcome.Session(tokens()) }
        backend.onAccount = { account(it) }
        val vm = RegisterViewModel(backend, manager)
        vm.fillValid()
        vm.onAccountType(SignUpAccountType.PROVIDER_MANAGER)
        vm.submit()
        assertEquals(SignUpAccountType.PROVIDER_MANAGER, backend.lastRegister!!.accountType)
    }

    @Test
    fun signUpChecksTheFieldsWithTheSharedRulesBeforeSending() {
        val vm = RegisterViewModel(backend, manager)
        vm.onTerms(true)
        vm.onPrivacy(true)
        vm.onFirstName("Ali3")
        vm.onEmail("not-an-email")
        vm.onPassword("short")
        vm.onDay(31)
        vm.onMonth(2)
        vm.onYear(1990)
        vm.submit()
        val errors = vm.state.value.errors
        assertEquals(ValidationError.NAME_INVALID, errors.firstName)
        assertEquals(ValidationError.NAME_REQUIRED, errors.lastName)
        assertEquals(ValidationError.EMAIL_INVALID, errors.email)
        assertEquals(ValidationError.PASSWORD_WEAK, errors.password)
        assertEquals(ValidationError.BIRTH_DATE_REQUIRED, errors.birthDate)
        assertEquals(ErrorText.Plain(R.string.validation_fix_fields), vm.state.value.error)
        assertFalse("register" in backend.calls)
    }

    @Test
    fun signUpNeedsBothConsents() {
        val vm = RegisterViewModel(backend, manager)
        vm.fillValid()
        vm.onPrivacy(false)
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.validation_consent_required), vm.state.value.error)
        assertFalse("register" in backend.calls)
    }

    @Test
    fun signUpCannotBeSentWhenTheVersionsDidNotLoadAndCanRetry() {
        var fail = true
        backend.onLegalVersions = { if (fail) throw ApiNetworkException(IOException("offline")) else com.kursbul.app.testing.legalVersions }
        val vm = RegisterViewModel(backend, manager)
        vm.fillValid()
        assertTrue(vm.state.value.legal is LegalLoad.Failed)
        vm.submit()
        assertFalse("register" in backend.calls)
        fail = false
        vm.loadLegalVersions()
        assertTrue(vm.state.value.legal is LegalLoad.Ready)
    }

    @Test
    fun anOutdatedVersionUntickesTheBoxesAndLoadsTheVersionsAgain() {
        backend.onRegister = { throw apiError(400, "LEGAL_VERSION_OUTDATED") }
        val vm = RegisterViewModel(backend, manager)
        vm.fillValid()
        vm.submit()
        assertFalse(vm.state.value.terms)
        assertFalse(vm.state.value.privacy)
        assertEquals(ErrorText.Plain(R.string.error_legal_version_outdated), vm.state.value.error)
        assertEquals(2, backend.calls.count { it == "legalVersions" })
    }

    @Test
    fun aSignUpErrorShowsOurText() {
        backend.onRegister = { throw apiError(400, "UNDERAGE") }
        val vm = RegisterViewModel(backend, manager)
        vm.fillValid()
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.error_underage), vm.state.value.error)
        assertFalse(vm.state.value.busy)
        assertFalse("login" in backend.calls)
    }

    @Test
    fun ifTheSignInAfterSignUpFailsTheWebWordingIsShown() {
        backend.onLogin = { _, _ -> throw apiError(401, "INVALID_CREDENTIALS") }
        val vm = RegisterViewModel(backend, manager)
        vm.fillValid()
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.register_login_after_failed), vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    // Social sign-up

    private val signup = SignInOutcome.SignupRequired("signup-token", "ayse@example.com", "Ayşe", null)

    @Test
    fun socialSignupIsPrefilledAndCompletesTheAccount() {
        var completed: com.kursbul.core.model.SocialCompleteRequest? = null
        backend.onCompleteSocial = {
            completed = it
            SignInOutcome.Session(tokens())
        }
        backend.onAccount = { account(it) }
        val pending = PendingSocialSignup().apply { set(signup) }
        val vm = SocialSignupViewModel(backend, manager, pending)
        assertEquals("ayse@example.com", vm.state.value.email)
        assertEquals("Ayşe", vm.state.value.firstName)
        assertEquals("", vm.state.value.lastName)
        vm.onLastName("Yılmaz")
        vm.onDay(7)
        vm.onMonth(5)
        vm.onYear(1990)
        vm.onTerms(true)
        vm.onPrivacy(true)
        vm.submit()
        assertEquals("signup-token", completed!!.signupToken)
        assertEquals("2026-12-01", completed.acceptedTermsVersion)
        assertTrue(manager.state.value is AppState.Ready)
        assertNull("the signup token is gone after use", pending.current)
    }

    @Test
    fun socialSignupWithoutATokenIsExpired() {
        val vm = SocialSignupViewModel(backend, manager, PendingSocialSignup())
        assertTrue(vm.state.value.expired)
    }

    @Test
    fun aDeadSignupTokenEndsTheForm() {
        backend.onCompleteSocial = { throw apiError(401, "INVALID_SIGNUP_TOKEN") }
        val pending = PendingSocialSignup().apply { set(signup) }
        val vm = SocialSignupViewModel(backend, manager, pending)
        vm.onLastName("Yılmaz")
        vm.onDay(7)
        vm.onMonth(5)
        vm.onYear(1990)
        vm.onTerms(true)
        vm.onPrivacy(true)
        vm.submit()
        assertTrue(vm.state.value.expired)
        assertEquals(ErrorText.Plain(R.string.error_invalid_signup_token), vm.state.value.error)
        assertNull(pending.current)
    }

    @Test
    fun socialSignupChecksNamesAndBirthDate() {
        val pending = PendingSocialSignup().apply { set(signup) }
        val vm = SocialSignupViewModel(backend, manager, pending)
        vm.onTerms(true)
        vm.onPrivacy(true)
        vm.submit()
        assertEquals(ValidationError.NAME_REQUIRED, vm.state.value.lastNameError)
        assertEquals(ValidationError.BIRTH_DATE_REQUIRED, vm.state.value.birthDateError)
        assertFalse("completeSocial" in backend.calls)
    }

    // Verify email

    private var verified = false

    // The app is in the verify state (an unverified account signed in) when this screen is shown.
    private fun verifyVm(): VerifyEmailViewModel {
        backend.onRestore = { "acc-1" }
        backend.onAccount = { account(it, verified = verified) }
        manager.start()
        backend.calls.clear()
        return VerifyEmailViewModel(backend, manager, "acc-1")
    }

    @Test
    fun verifyConfirmsTheCodeAndLoadsTheAccountAgain() {
        var sent: Pair<String, String>? = null
        backend.onConfirmEmail = { id, code ->
            sent = id to code
            verified = true
        }
        val vm = verifyVm()
        vm.onCode("12a3456789")
        assertEquals("digits only, at most 6", "123456", vm.state.value.code)
        vm.confirm()
        assertEquals("acc-1" to "123456", sent)
        assertTrue(manager.state.value is AppState.Ready)
    }

    @Test
    fun verifyDoesNothingUntilThereAreSixDigits() {
        val vm = verifyVm()
        vm.onCode("123")
        vm.confirm()
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun aWrongCodeShowsOurText() {
        backend.onConfirmEmail = { _, _ -> throw apiError(400, "INVALID_OR_EXPIRED_CODE") }
        val vm = verifyVm()
        vm.onCode("123456")
        vm.confirm()
        assertEquals(ErrorText.Plain(R.string.error_invalid_or_expired_code), vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun resendWaitsSixtySecondsThenSendsAndWaitsAgain() {
        val vm = verifyVm()
        assertEquals(60, vm.state.value.countdown)
        vm.resend()
        assertFalse("resendEmail" in backend.calls)
        dispatcher.scheduler.advanceTimeBy(61_000)
        assertEquals(0, vm.state.value.countdown)
        vm.resend()
        assertTrue("resendEmail" in backend.calls)
        assertEquals(ErrorText.Plain(R.string.verify_resent), vm.state.value.info)
        assertEquals(60, vm.state.value.countdown)
    }

    @Test
    fun aCooldownAnswerUsesTheRetryAfterTime() {
        backend.onResendEmail = { throw apiError(429, "CODE_COOLDOWN", retryAfter = 25) }
        val vm = verifyVm()
        dispatcher.scheduler.advanceTimeBy(61_000)
        vm.resend()
        assertEquals(25, vm.state.value.countdown)
        assertEquals(ErrorText.RateLimitWait(25), vm.state.value.error)
    }

    @Test
    fun verifyCanSignOut() {
        backend.onRestore = { "acc-1" }
        val vm = verifyVm()
        vm.signOut()
        assertEquals(AppState.SignedOut, manager.state.value)
    }

    // Legal update

    @Test
    fun theLegalUpdateSendsBothCurrentVersionsAndContinues() {
        var legalRequired = true
        backend.onAccount = { account(it, legalUpdate = legalRequired) }
        backend.onAcceptLegal = { _, _, _ -> legalRequired = false }
        backend.onRestore = { "acc-1" }
        manager.start()
        assertTrue(manager.state.value is AppState.NeedsLegal)
        val vm = LegalUpdateViewModel(backend, manager, "acc-1")
        vm.submit()
        assertEquals(ErrorText.Plain(R.string.validation_consent_required), vm.state.value.error)
        vm.onTerms(true)
        vm.onPrivacy(true)
        vm.submit()
        assertEquals("2026-12-01" to "2026-12-01", backend.lastAccepted)
        assertTrue(manager.state.value is AppState.Ready)
    }

    @Test
    fun anOutdatedVersionInTheLegalUpdateReloadsAndAsksAgain() {
        backend.onAcceptLegal = { _, _, _ -> throw apiError(400, "LEGAL_VERSION_OUTDATED") }
        val vm = LegalUpdateViewModel(backend, manager, "acc-1")
        vm.onTerms(true)
        vm.onPrivacy(true)
        vm.submit()
        assertFalse(vm.state.value.terms)
        assertEquals(2, backend.calls.count { it == "legalVersions" })
    }

    // Forgot password

    @Test
    fun forgotPasswordRequestsACodeThenSetsTheNewPassword() {
        val vm = ForgotPasswordViewModel(backend)
        vm.onEmail(" ayse@example.com ")
        vm.request()
        assertEquals(ForgotStep.CONFIRM, vm.state.value.step)
        assertEquals(ErrorText.Plain(R.string.forgot_request_done), vm.state.value.info)
        assertEquals(60, vm.state.value.countdown) // "Kodu tekrar gönder" waits
        vm.request()
        assertEquals(1, backend.calls.count { it == "requestReset" })
        vm.onCode("12ab3456")
        vm.onNewPassword("YeniSifre123")
        vm.confirm()
        assertEquals(Triple("ayse@example.com", "123456", "YeniSifre123"), backend.lastResetConfirm)
        assertEquals(ForgotStep.DONE, vm.state.value.step)
        assertEquals("", vm.state.value.newPassword)
    }

    @Test
    fun forgotPasswordChecksTheEmailAndTheNewPasswordFirst() {
        val vm = ForgotPasswordViewModel(backend)
        vm.request()
        assertEquals(ValidationError.EMAIL_REQUIRED, vm.state.value.emailError)
        vm.onEmail("ayse@example.com")
        vm.request()
        vm.onCode("123456")
        vm.onNewPassword("short")
        vm.confirm()
        assertEquals(ValidationError.PASSWORD_WEAK, vm.state.value.passwordError)
        assertFalse("confirmReset" in backend.calls)
    }

    @Test
    fun forgotPasswordNeedsSixDigits() {
        val vm = ForgotPasswordViewModel(backend)
        vm.onEmail("ayse@example.com")
        vm.request()
        vm.onCode("123")
        vm.onNewPassword("YeniSifre123")
        vm.confirm()
        assertEquals(ErrorText.Plain(R.string.validation_code_six), vm.state.value.codeError)
        assertFalse("confirmReset" in backend.calls)
    }

    @Test
    fun forgotPasswordErrorsShowOurTexts() {
        val vm = ForgotPasswordViewModel(backend)
        vm.onEmail("ayse@example.com")
        vm.request()
        vm.onCode("123456")
        vm.onNewPassword("YeniSifre123")
        backend.onConfirmReset = { _, _, _ -> throw apiError(400, "INVALID_OR_EXPIRED_CODE") }
        vm.confirm()
        assertEquals(ErrorText.Plain(R.string.error_invalid_or_expired_code), vm.state.value.error)
        assertEquals(ForgotStep.CONFIRM, vm.state.value.step)

        backend.onRequestReset = { throw apiError(429, "TOO_MANY_REQUESTS", retryAfter = 600) }
        val vm2 = ForgotPasswordViewModel(backend)
        vm2.onEmail("ayse@example.com")
        vm2.request()
        assertEquals(ErrorText.RateLimitWait(600), vm2.state.value.error)
        assertEquals(ForgotStep.REQUEST, vm2.state.value.step)
    }
}
