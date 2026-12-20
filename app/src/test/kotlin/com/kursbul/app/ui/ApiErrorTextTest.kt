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

    @Test
    fun everyApplicationErrorCodeOfApiDoc19HasItsOwnText() {
        val codes = mapOf(
            "SELF_APPLICANT_MISMATCH" to R.string.error_app_self_mismatch,
            "INVALID_BIRTH_DATE" to R.string.error_app_invalid_birth_date,
            "AGE_OUT_OF_RANGE" to R.string.error_app_age_out_of_range,
            "GENDER_MISMATCH" to R.string.error_app_gender_mismatch,
            "GENDER_REQUIRED" to R.string.error_app_gender_required,
            "GRADE_REQUIRED" to R.string.error_app_grade_required,
            "GRADE_OUT_OF_RANGE" to R.string.error_app_grade_out_of_range,
            "GRADE_EDUCATION_ONLY" to R.string.error_app_grade_education_only,
            "GUARDIAN_REQUIRED" to R.string.error_app_guardian_required,
            "GUARDIAN_CONSENT_REQUIRED" to R.string.error_app_guardian_consent,
            "BODY_MEASURES_SPORTS_ONLY" to R.string.error_app_body_sports_only,
            "BODY_MEASURES_BOTH_OR_NONE" to R.string.error_app_body_both,
            "HEALTH_CONSENT_REQUIRED" to R.string.error_app_health_consent,
            "SUPPORT_NEEDS_TEXT_WITHOUT_NEEDS" to R.string.error_app_support_text,
            "HEALTH_WARNINGS_NOT_ACKNOWLEDGED" to R.string.error_app_warnings_ack,
            "INVALID_PHONE" to R.string.error_app_invalid_phone,
            "APPLICATION_NOT_FOUND" to R.string.error_app_not_found,
            "HEALTH_CONSENT_NOT_FOUND" to R.string.error_app_health_not_found,
            "COURSE_NOT_ACCEPTING_APPLICATIONS" to R.string.error_app_course_closed,
            "DUPLICATE_APPLICATION" to R.string.error_app_duplicate,
            "INVALID_STATUS_TRANSITION" to R.string.error_app_status_changed,
            "APPLICATION_LIMIT_REACHED" to R.string.error_app_limit,
        )
        for ((code, text) in codes) assertEquals(code, ErrorText.Plain(text), ApiError(409, code).toErrorText())
    }

    @Test
    fun theApplicationLimitIsNeverTheRateLimitWait() {
        assertEquals(ErrorText.Plain(R.string.error_app_limit), ApiError(429, "APPLICATION_LIMIT_REACHED", 60).toErrorText())
    }
}
