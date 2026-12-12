package com.kursbul.app.data

import com.kursbul.core.api.AccountApi
import com.kursbul.core.api.LegalApi
import com.kursbul.core.auth.AuthApi
import com.kursbul.core.auth.AuthSession
import com.kursbul.core.auth.SessionState
import com.kursbul.core.model.Account
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.model.RegisterRequest
import com.kursbul.core.model.SessionTokens
import com.kursbul.core.model.SignInOutcome
import com.kursbul.core.model.SocialCompleteRequest
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything the sign-in screens and the session start need from the server, in one small interface so the ViewModels
 * can be tested with a fake. The real one is [ApiAuthBackend]. Failures are `ApiException`s from `core`.
 */
interface AuthBackend {
    val sessionState: StateFlow<SessionState>

    /** Refreshes with the stored refresh token. The account id when signed in, null when there is no usable token. */
    suspend fun restore(): String?

    suspend fun begin(tokens: SessionTokens)

    suspend fun signOut()

    suspend fun account(accountId: String): Account

    suspend fun legalVersions(): LegalVersions

    suspend fun acceptLegal(accountId: String, termsVersion: String, privacyVersion: String)

    suspend fun login(email: String, password: String): SignInOutcome

    suspend fun register(request: RegisterRequest)

    suspend fun signInWithGoogle(idToken: String): SignInOutcome

    suspend fun signInWithAppleHandoff(handoff: String, rawNonce: String): SignInOutcome

    suspend fun completeSocialSignUp(request: SocialCompleteRequest): SignInOutcome

    suspend fun requestPasswordReset(email: String)

    suspend fun confirmPasswordReset(email: String, code: String, newPassword: String)

    suspend fun confirmEmail(accountId: String, code: String)

    suspend fun resendEmailCode(accountId: String)
}

class ApiAuthBackend(
    private val publicAuth: AuthApi,
    private val signedInAuth: AuthApi,
    private val session: AuthSession,
    private val accounts: AccountApi,
    private val legal: LegalApi,
    private val deviceLabel: String,
) : AuthBackend {
    override val sessionState: StateFlow<SessionState> get() = session.state

    override suspend fun restore(): String? =
        if (session.restore()) (session.state.value as? SessionState.SignedIn)?.accountId else null

    override suspend fun begin(tokens: SessionTokens) = session.begin(tokens)

    override suspend fun signOut() = session.signOut()

    override suspend fun account(accountId: String): Account = accounts.get(accountId)

    override suspend fun legalVersions(): LegalVersions = legal.versions()

    override suspend fun acceptLegal(accountId: String, termsVersion: String, privacyVersion: String) =
        accounts.acceptLegal(accountId, termsVersion, privacyVersion)

    override suspend fun login(email: String, password: String): SignInOutcome = publicAuth.login(email, password, deviceLabel)

    override suspend fun register(request: RegisterRequest) = publicAuth.register(request)

    override suspend fun signInWithGoogle(idToken: String): SignInOutcome = publicAuth.signInWithGoogle(idToken, deviceLabel)

    override suspend fun signInWithAppleHandoff(handoff: String, rawNonce: String): SignInOutcome =
        publicAuth.signInWithAppleHandoff(handoff, rawNonce, deviceLabel)

    override suspend fun completeSocialSignUp(request: SocialCompleteRequest): SignInOutcome =
        publicAuth.completeSocialSignUp(request.copy(deviceLabel = deviceLabel))

    override suspend fun requestPasswordReset(email: String) = publicAuth.requestPasswordReset(email)

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String) =
        publicAuth.confirmPasswordReset(email, code, newPassword)

    override suspend fun confirmEmail(accountId: String, code: String) = signedInAuth.confirmEmail(accountId, code)

    override suspend fun resendEmailCode(accountId: String) = signedInAuth.resendEmailCode(accountId)
}
