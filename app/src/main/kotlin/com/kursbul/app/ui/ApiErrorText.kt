package com.kursbul.app.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import com.kursbul.app.R
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.validation.ValidationError

/** What to tell the person about a failed call: our own text per error code, never the server's message. */
sealed interface ErrorText {
    data class Plain(@StringRes val res: Int) : ErrorText

    /** Too many attempts, try again in [seconds] (from `Retry-After`). */
    data class RateLimitWait(val seconds: Long) : ErrorText
}

/** Error codes of API docs 13 and 26, with the web's wording (`errors.byCode` in kursbul-vue-ui `src/i18n`). */
internal val ERROR_CODE_TEXTS: Map<String, Int> = mapOf(
    "INVALID_CREDENTIALS" to R.string.error_invalid_credentials,
    "ACCOUNT_DISABLED" to R.string.error_account_disabled,
    "CODE_COOLDOWN" to R.string.error_code_cooldown,
    "SERVER_BUSY" to R.string.error_server_busy,
    "VALIDATION_FAILED" to R.string.error_validation_failed,
    "WEAK_PASSWORD" to R.string.error_weak_password,
    "UNDERAGE" to R.string.error_underage,
    "INVALID_OR_EXPIRED_CODE" to R.string.error_invalid_or_expired_code,
    "EMAIL_NOT_VERIFIED" to R.string.error_email_not_verified,
    "INVALID_SOCIAL_TOKEN" to R.string.error_invalid_social_token,
    "INVALID_SIGNUP_TOKEN" to R.string.error_invalid_signup_token,
    "INVALID_APPLE_HANDOFF" to R.string.error_invalid_apple_handoff,
    "SOCIAL_EMAIL_MISSING" to R.string.error_social_email_missing,
    "ACCOUNT_EXISTS_UNVERIFIED" to R.string.error_account_exists_unverified,
    "ACCOUNT_EXISTS" to R.string.error_account_exists,
    "IDENTITY_IN_USE" to R.string.error_identity_in_use,
    "PROVIDER_NOT_CONFIGURED" to R.string.error_provider_not_configured,
    "UNAUTHENTICATED" to R.string.error_unauthenticated,
    "INVALID_REFRESH_TOKEN" to R.string.error_unauthenticated,
    "FORBIDDEN" to R.string.error_forbidden,
    "REAUTHENTICATION_REQUIRED" to R.string.error_reauthentication_required,
    "REAUTHENTICATION_FAILED" to R.string.error_reauthentication_failed,
    "INVALID_REQUEST" to R.string.error_invalid_request,
    "NOT_FOUND" to R.string.error_not_found,
    "INVALID_TWO_FACTOR_CODE" to R.string.error_invalid_two_factor_code,
    "LEGAL_VERSION_OUTDATED" to R.string.error_legal_version_outdated,
    "SOLE_PROVIDER_OWNER" to R.string.error_sole_provider_owner,
    "PASSWORD_REAUTH_REQUIRED" to R.string.error_password_reauth_required,
    "SESSION_NOT_FOUND" to R.string.error_session_not_found,
    "SAVED_COURSES_LIMIT" to R.string.error_saved_courses_limit,
    // Applications (API doc 19); they speak of the applicant, as the web `apply.codes` do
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
    // Chat (API doc 21), with the web's `chat.errors` wording
    "OWN_PROVIDER" to R.string.error_chat_own_provider,
    "CONVERSATION_BLOCKED" to R.string.error_chat_blocked,
    "CONVERSATION_UNAVAILABLE" to R.string.error_chat_blocked,
    "CHAT_START_LIMIT_REACHED" to R.string.error_chat_start_limit,
    "CONVERSATION_EXISTS" to R.string.error_chat_exists,
    "CONVERSATION_NOT_FOUND" to R.string.error_chat_not_found,
    // Account settings (API doc 17)
    "METHOD_ALREADY_LINKED" to R.string.error_method_already_linked,
    "LAST_LOGIN_METHOD" to R.string.error_last_login_method,
    "UNKNOWN_BRANCH" to R.string.error_unknown_branch,
    "INTERESTS_FOR_USERS_ONLY" to R.string.error_interests_users_only,
)

/** The text for any failure of a call. Unknown codes fall back to the generic text. */
fun Throwable.toErrorText(): ErrorText = when {
    // The daily limit of 20 applications says its own words (not the generic wait)
    this is ApiError && code == "APPLICATION_LIMIT_REACHED" -> ErrorText.Plain(R.string.error_app_limit)
    this is ApiNetworkException -> ErrorText.Plain(R.string.error_network)
    this is ApiError && (status == 429 || code == "TOO_MANY_REQUESTS") ->
        retryAfterSeconds?.let { ErrorText.RateLimitWait(it) } ?: ErrorText.Plain(R.string.error_rate_limit)
    this is ApiError -> ErrorText.Plain(ERROR_CODE_TEXTS[code] ?: R.string.error_generic)
    else -> ErrorText.Plain(R.string.error_generic)
}

fun ErrorText.resolve(resources: Resources): String = when (this) {
    is ErrorText.Plain -> resources.getString(res)
    is ErrorText.RateLimitWait -> {
        val n = seconds.coerceIn(1, Int.MAX_VALUE.toLong()).toInt()
        resources.getQuantityString(R.plurals.error_rate_limit_wait, n, n)
    }
}

/** The text under a form field for a failed check. */
@StringRes
fun ValidationError.textRes(): Int = when (this) {
    ValidationError.NAME_REQUIRED -> R.string.validation_name_required
    ValidationError.NAME_TOO_LONG -> R.string.validation_name_too_long
    ValidationError.NAME_INVALID -> R.string.validation_name_invalid
    ValidationError.EMAIL_REQUIRED -> R.string.validation_email_required
    ValidationError.EMAIL_INVALID -> R.string.validation_email_invalid
    ValidationError.PASSWORD_WEAK -> R.string.validation_password_weak
    ValidationError.BIRTH_DATE_REQUIRED -> R.string.validation_birth_date_required
    ValidationError.BIRTH_DATE_INVALID -> R.string.validation_birth_date_invalid
    ValidationError.ADULT_REQUIRED -> R.string.validation_adult_required
}
