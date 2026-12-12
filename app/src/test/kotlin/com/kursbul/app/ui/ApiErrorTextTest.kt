package com.kursbul.app.ui

import com.kursbul.app.R
import com.kursbul.core.api.ApiDecodeException
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiNetworkException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class ApiErrorTextTest {
    @Test
    fun aKnownCodeHasItsOwnText() {
        assertEquals(ErrorText.Plain(R.string.error_invalid_credentials), ApiError(401, "INVALID_CREDENTIALS").toErrorText())
        assertEquals(ErrorText.Plain(R.string.error_account_exists), ApiError(409, "ACCOUNT_EXISTS").toErrorText())
    }

    @Test
    fun anUnknownCodeIsTheGenericText() {
        assertEquals(ErrorText.Plain(R.string.error_generic), ApiError(500, "SOMETHING_NEW").toErrorText())
        assertEquals(ErrorText.Plain(R.string.error_generic), ApiError(502, ApiError.UNKNOWN_CODE).toErrorText())
    }

    @Test
    fun tooManyRequestsShowsTheWaitFromRetryAfter() {
        assertEquals(ErrorText.RateLimitWait(37), ApiError(429, "TOO_MANY_REQUESTS", 37).toErrorText())
        assertEquals(ErrorText.RateLimitWait(60), ApiError(429, ApiError.UNKNOWN_CODE, 60).toErrorText())
        assertEquals(ErrorText.Plain(R.string.error_rate_limit), ApiError(429, "TOO_MANY_REQUESTS").toErrorText())
    }

    @Test
    fun networkAndDecodeFailures() {
        assertEquals(ErrorText.Plain(R.string.error_network), ApiNetworkException(IOException("x")).toErrorText())
        assertEquals(ErrorText.Plain(R.string.error_generic), ApiDecodeException(IllegalStateException("x")).toErrorText())
    }

    @Test
    fun everyAuthErrorCodeOfTheApiDocHasAText() {
        val authCodes = listOf(
            "INVALID_CREDENTIALS", "ACCOUNT_DISABLED", "WEAK_PASSWORD", "UNDERAGE", "LEGAL_VERSION_OUTDATED", "INVALID_OR_EXPIRED_CODE",
            "REAUTHENTICATION_REQUIRED", "UNAUTHENTICATED", "INVALID_REFRESH_TOKEN", "FORBIDDEN", "EMAIL_NOT_VERIFIED", "REAUTHENTICATION_FAILED",
            "NOT_FOUND", "CODE_COOLDOWN", "SERVER_BUSY", "INVALID_SOCIAL_TOKEN", "INVALID_SIGNUP_TOKEN", "INVALID_APPLE_HANDOFF",
            "SOCIAL_EMAIL_MISSING", "ACCOUNT_EXISTS_UNVERIFIED", "ACCOUNT_EXISTS", "IDENTITY_IN_USE", "PROVIDER_NOT_CONFIGURED",
            "INVALID_TWO_FACTOR_CODE", "VALIDATION_FAILED", "INVALID_REQUEST",
        )
        for (code in authCodes) {
            val text = ApiError(400, code).toErrorText()
            assertEquals(code, true, text is ErrorText.Plain && text.res != R.string.error_generic)
        }
    }
}
