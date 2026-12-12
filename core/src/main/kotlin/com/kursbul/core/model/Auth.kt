package com.kursbul.core.model

import com.kursbul.core.api.UnknownFallbackEnumSerializer
import kotlinx.serialization.Serializable
import java.time.LocalDate

// Requests and answers of API doc 13. Anything that holds a password, a code or a token hides it in toString.

/** The account types a person can sign up as (ADMIN is never created through the API). */
@Serializable
public enum class SignUpAccountType { USER, PROVIDER_MANAGER }

@Serializable
public data class LoginRequest(val email: String, val password: String, val deviceLabel: String? = null) {
    override fun toString(): String = "LoginRequest(hidden)"
}

@Serializable
public data class RefreshRequest(val refreshToken: String, val deviceLabel: String? = null) {
    override fun toString(): String = "RefreshRequest(hidden)"
}

@Serializable
public data class LogoutRequest(val refreshToken: String) {
    override fun toString(): String = "LogoutRequest(hidden)"
}

@Serializable
public data class RegisterRequest(
    val email: String,
    val password: String,
    val firstName: String,
    val lastName: String,
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate,
    val accountType: SignUpAccountType,
    val acceptedTermsVersion: String,
    val acceptedPrivacyVersion: String,
) {
    override fun toString(): String = "RegisterRequest(hidden)"
}

/** The 6-digit code of `POST /accounts/{accountId}/email-verification/confirm`. */
@Serializable
public data class VerifyCodeRequest(val code: String) {
    override fun toString(): String = "VerifyCodeRequest(hidden)"
}

@Serializable
public data class PasswordResetRequest(val email: String)

@Serializable
public data class PasswordResetConfirmRequest(val email: String, val code: String, val newPassword: String) {
    override fun toString(): String = "PasswordResetConfirmRequest(hidden)"
}

@Serializable
public data class TwoFactorVerifyRequest(val challengeToken: String, val code: String, val deviceLabel: String? = null) {
    override fun toString(): String = "TwoFactorVerifyRequest(hidden)"
}

@Serializable
public data class GoogleSignInRequest(val idToken: String, val deviceLabel: String? = null) {
    override fun toString(): String = "GoogleSignInRequest(hidden)"
}

@Serializable
public data class AppleSignInRequest(
    val identityToken: String,
    val rawNonce: String,
    val authorizationCode: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val deviceLabel: String? = null,
) {
    override fun toString(): String = "AppleSignInRequest(hidden)"
}

/** Android Apple sign-in: the one-time handoff code from the App Link, plus the raw nonce that never left the app. */
@Serializable
public data class AppleHandoffRequest(val handoff: String, val rawNonce: String, val deviceLabel: String? = null) {
    override fun toString(): String = "AppleHandoffRequest(hidden)"
}

@Serializable
public data class SocialCompleteRequest(
    val signupToken: String,
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate,
    val accountType: SignUpAccountType,
    val acceptedTermsVersion: String,
    val acceptedPrivacyVersion: String,
    val firstName: String,
    val lastName: String,
    val deviceLabel: String? = null,
) {
    override fun toString(): String = "SocialCompleteRequest(hidden)"
}

/** The token pair of login, refresh and 2FA verify. [accessTokenExpiresIn] is in seconds. */
@Serializable
public data class SessionTokens(
    val accessToken: String,
    val refreshToken: String,
    val accessTokenExpiresIn: Long,
    val accountId: String,
    val emailVerified: Boolean = false,
) {
    override fun toString(): String = "SessionTokens(accountId=$accountId)"
}

@Serializable(with = SignInResultSerializer::class)
public enum class SignInResult { SESSION, SIGNUP_REQUIRED, TWO_FACTOR_REQUIRED, UNKNOWN }

internal object SignInResultSerializer :
    UnknownFallbackEnumSerializer<SignInResult>("SignInResult", SignInResult.entries.toTypedArray(), SignInResult.UNKNOWN)

/**
 * The raw answer of login, Google, Apple, Apple handoff and social complete: [result] says which fields are set.
 * Use [toOutcome] instead of reading the fields.
 */
@Serializable
public data class SignInResponse(
    val result: SignInResult = SignInResult.UNKNOWN,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val accessTokenExpiresIn: Long? = null,
    val accountId: String? = null,
    val emailVerified: Boolean? = null,
    val signupToken: String? = null,
    val email: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val challengeToken: String? = null,
    val challengeExpiresIn: Long? = null,
) {
    override fun toString(): String = "SignInResponse(result=$result)"

    public fun toOutcome(): SignInOutcome = when (result) {
        SignInResult.SESSION ->
            if (accessToken != null && refreshToken != null && accessTokenExpiresIn != null && accountId != null) {
                SignInOutcome.Session(SessionTokens(accessToken, refreshToken, accessTokenExpiresIn, accountId, emailVerified ?: false))
            } else {
                SignInOutcome.Unknown
            }
        SignInResult.TWO_FACTOR_REQUIRED ->
            if (challengeToken != null) SignInOutcome.TwoFactorRequired(challengeToken, challengeExpiresIn) else SignInOutcome.Unknown
        SignInResult.SIGNUP_REQUIRED ->
            if (signupToken != null && email != null) SignInOutcome.SignupRequired(signupToken, email, firstName, lastName) else SignInOutcome.Unknown
        SignInResult.UNKNOWN -> SignInOutcome.Unknown
    }
}

/** What a sign-in call led to. The `signupToken` and `challengeToken` stay in memory only. */
public sealed interface SignInOutcome {
    public data class Session(val tokens: SessionTokens) : SignInOutcome

    /** An admin with two-factor on: ask for the code, then `AuthApi.verifyTwoFactor`. */
    public data class TwoFactorRequired(val challengeToken: String, val expiresInSeconds: Long?) : SignInOutcome {
        override fun toString(): String = "TwoFactorRequired(hidden)"
    }

    /** Show the sign-up form prefilled with [email] and the names (may be null), then `AuthApi.completeSocialSignUp`. */
    public data class SignupRequired(
        val signupToken: String,
        val email: String,
        val firstName: String?,
        val lastName: String?,
    ) : SignInOutcome {
        override fun toString(): String = "SignupRequired(hidden)"
    }

    /** A newer API answer this app version does not know. */
    public data object Unknown : SignInOutcome
}
