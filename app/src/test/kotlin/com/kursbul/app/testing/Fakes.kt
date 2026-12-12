package com.kursbul.app.testing

import com.kursbul.app.data.AuthBackend
import com.kursbul.core.api.ApiError
import com.kursbul.core.auth.SessionState
import com.kursbul.core.model.Account
import com.kursbul.core.model.AccountType
import com.kursbul.core.model.LegalText
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.model.RegisterRequest
import com.kursbul.core.model.SessionTokens
import com.kursbul.core.model.SignInOutcome
import com.kursbul.core.model.SocialCompleteRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

// Made-up data only: no real names, emails, tokens or codes.

fun account(
    id: String = "acc-1",
    type: AccountType = AccountType.USER,
    verified: Boolean = true,
    legalUpdate: Boolean = false,
) = Account(
    id = id,
    accountType = type,
    email = "test@example.com",
    emailVerified = verified,
    firstName = "Test",
    lastName = "Kullanici",
    legalUpdateRequired = legalUpdate,
)

fun tokens(accountId: String = "acc-1", verified: Boolean = true) =
    SessionTokens("access-1", "refresh-1", 900, accountId, verified)

fun apiError(status: Int, code: String, retryAfter: Long? = null) = ApiError(status, code, retryAfter)

val legalVersions = LegalVersions(
    terms = LegalText("2026-12-01", "https://kursbul.app/yasal/kullanim-kosullari", "https://kursbul.app/en/legal/terms-of-use"),
    privacy = LegalText("2026-12-01", "https://kursbul.app/yasal/aydinlatma-metni", "https://kursbul.app/en/legal/privacy-notice"),
)

/** Sets the Main dispatcher for `viewModelScope`; [dispatcher] is unconfined, so launched work runs at once. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)

    override fun finished(description: Description) = Dispatchers.resetMain()
}

/** A scriptable [AuthBackend]: set the `on...` lambdas a test needs; anything else fails the test. */
class FakeAuthBackend : AuthBackend {
    val state = MutableStateFlow<SessionState>(SessionState.SignedOut)
    override val sessionState: StateFlow<SessionState> get() = state

    /** What was called, by name only (never a secret). */
    val calls = mutableListOf<String>()

    var onRestore: suspend () -> String? = { null }
    var onAccount: suspend (String) -> Account = { error("account not scripted") }
    var onLegalVersions: suspend () -> LegalVersions = { legalVersions }
    var onAcceptLegal: suspend (String, String, String) -> Unit = { _, _, _ -> }
    var onLogin: suspend (String, String) -> SignInOutcome = { _, _ -> error("login not scripted") }
    var onRegister: suspend (RegisterRequest) -> Unit = { }
    var onGoogle: suspend (String) -> SignInOutcome = { error("google not scripted") }
    var onAppleHandoff: suspend (String, String) -> SignInOutcome = { _, _ -> error("handoff not scripted") }
    var onCompleteSocial: suspend (SocialCompleteRequest) -> SignInOutcome = { error("complete not scripted") }
    var onRequestReset: suspend (String) -> Unit = { }
    var onConfirmReset: suspend (String, String, String) -> Unit = { _, _, _ -> }
    var onConfirmEmail: suspend (String, String) -> Unit = { _, _ -> }
    var onResendEmail: suspend (String) -> Unit = { }

    /** Every request body the fake saw, for assertions on what was sent. */
    var lastRegister: RegisterRequest? = null
    var lastHandoff: Pair<String, String>? = null
    var lastGoogleToken: String? = null
    var lastAccepted: Pair<String, String>? = null
    var lastResetConfirm: Triple<String, String, String>? = null

    override suspend fun restore(): String? {
        calls += "restore"
        return onRestore()
    }

    override suspend fun begin(tokens: SessionTokens) {
        calls += "begin"
        state.value = SessionState.SignedIn(tokens.accountId, tokens.emailVerified)
    }

    override suspend fun signOut() {
        calls += "signOut"
        state.value = SessionState.SignedOut
    }

    override suspend fun account(accountId: String): Account {
        calls += "account"
        return onAccount(accountId)
    }

    override suspend fun legalVersions(): LegalVersions {
        calls += "legalVersions"
        return onLegalVersions()
    }

    override suspend fun acceptLegal(accountId: String, termsVersion: String, privacyVersion: String) {
        calls += "acceptLegal"
        lastAccepted = termsVersion to privacyVersion
        onAcceptLegal(accountId, termsVersion, privacyVersion)
    }

    override suspend fun login(email: String, password: String): SignInOutcome {
        calls += "login"
        return onLogin(email, password)
    }

    override suspend fun register(request: RegisterRequest) {
        calls += "register"
        lastRegister = request
        onRegister(request)
    }

    override suspend fun signInWithGoogle(idToken: String): SignInOutcome {
        calls += "google"
        lastGoogleToken = idToken
        return onGoogle(idToken)
    }

    override suspend fun signInWithAppleHandoff(handoff: String, rawNonce: String): SignInOutcome {
        calls += "handoff"
        lastHandoff = handoff to rawNonce
        return onAppleHandoff(handoff, rawNonce)
    }

    override suspend fun completeSocialSignUp(request: SocialCompleteRequest): SignInOutcome {
        calls += "completeSocial"
        return onCompleteSocial(request)
    }

    override suspend fun requestPasswordReset(email: String) {
        calls += "requestReset"
        onRequestReset(email)
    }

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String) {
        calls += "confirmReset"
        lastResetConfirm = Triple(email, code, newPassword)
        onConfirmReset(email, code, newPassword)
    }

    override suspend fun confirmEmail(accountId: String, code: String) {
        calls += "confirmEmail"
        onConfirmEmail(accountId, code)
    }

    override suspend fun resendEmailCode(accountId: String) {
        calls += "resendEmail"
        onResendEmail(accountId)
    }
}
