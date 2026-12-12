package com.kursbul.core.auth

import com.kursbul.core.api.ApiClient
import com.kursbul.core.api.ApiRequest
import com.kursbul.core.api.post
import com.kursbul.core.api.postNoContent
import com.kursbul.core.model.AppleHandoffRequest
import com.kursbul.core.model.AppleSignInRequest
import com.kursbul.core.model.GoogleSignInRequest
import com.kursbul.core.model.LoginRequest
import com.kursbul.core.model.LogoutRequest
import com.kursbul.core.model.PasswordResetConfirmRequest
import com.kursbul.core.model.PasswordResetRequest
import com.kursbul.core.model.RefreshRequest
import com.kursbul.core.model.RegisterRequest
import com.kursbul.core.model.SessionTokens
import com.kursbul.core.model.SignInOutcome
import com.kursbul.core.model.SignInResponse
import com.kursbul.core.model.SocialCompleteRequest
import com.kursbul.core.model.TwoFactorVerifyRequest
import com.kursbul.core.model.VerifyCodeRequest

/**
 * The public auth calls of API doc 13. Use it with a client that has **no** session (these calls carry no bearer token,
 * except [logout]). Sign-in calls answer a [SignInOutcome]; the caller hands a `Session` to `AuthSession.begin`.
 */
public class AuthApi(private val api: ApiClient) : SessionEndpoint {
    public suspend fun login(email: String, password: String, deviceLabel: String): SignInOutcome =
        api.post<LoginRequest, SignInResponse>(AUTH + "login", LoginRequest(email, password, deviceLabel), authenticated = false).toOutcome()

    public suspend fun verifyTwoFactor(challengeToken: String, code: String, deviceLabel: String): SessionTokens =
        api.post(AUTH + "2fa" + "verify", TwoFactorVerifyRequest(challengeToken, code, deviceLabel), authenticated = false)

    override suspend fun refresh(refreshToken: String, deviceLabel: String): SessionTokens =
        api.post(AUTH + "refresh", RefreshRequest(refreshToken, deviceLabel), authenticated = false)

    override suspend fun logout(refreshToken: String, accessToken: String?) {
        api.postNoContent(AUTH + "logout", LogoutRequest(refreshToken), authenticated = false, bearer = accessToken)
    }

    /** Answers 202 for new and existing emails alike; sign in right after (an unverified account may sign in). */
    public suspend fun register(request: RegisterRequest) {
        api.postNoContent(AUTH + "register", request, authenticated = false)
    }

    public suspend fun requestPasswordReset(email: String) {
        api.postNoContent(AUTH + "password-reset" + "request", PasswordResetRequest(email), authenticated = false)
    }

    public suspend fun confirmPasswordReset(email: String, code: String, newPassword: String) {
        api.postNoContent(AUTH + "password-reset" + "confirm", PasswordResetConfirmRequest(email, code, newPassword), authenticated = false)
    }

    /** `POST /accounts/{accountId}/email-verification/confirm`: needs a signed-in session. */
    public suspend fun confirmEmail(accountId: String, code: String) {
        api.postNoContent(ACCOUNTS + accountId + "email-verification" + "confirm", VerifyCodeRequest(code))
    }

    public suspend fun resendEmailCode(accountId: String) {
        api.send(ApiRequest("POST", ACCOUNTS + accountId + "email-verification" + "resend"))
    }

    public suspend fun signInWithGoogle(idToken: String, deviceLabel: String): SignInOutcome =
        api.post<GoogleSignInRequest, SignInResponse>(AUTH + "google", GoogleSignInRequest(idToken, deviceLabel), authenticated = false).toOutcome()

    public suspend fun signInWithApple(request: AppleSignInRequest): SignInOutcome =
        api.post<AppleSignInRequest, SignInResponse>(AUTH + "apple", request, authenticated = false).toOutcome()

    /** Android Apple sign-in, second half: the handoff code from the App Link plus the raw nonce. */
    public suspend fun signInWithAppleHandoff(handoff: String, rawNonce: String, deviceLabel: String): SignInOutcome =
        api.post<AppleHandoffRequest, SignInResponse>(
            AUTH + "apple" + "handoff",
            AppleHandoffRequest(handoff, rawNonce, deviceLabel),
            authenticated = false,
        ).toOutcome()

    public suspend fun completeSocialSignUp(request: SocialCompleteRequest): SignInOutcome =
        api.post<SocialCompleteRequest, SignInResponse>(AUTH + "social" + "complete", request, authenticated = false).toOutcome()

    private companion object {
        val AUTH = listOf("auth")
        val ACCOUNTS = listOf("accounts")
    }
}
