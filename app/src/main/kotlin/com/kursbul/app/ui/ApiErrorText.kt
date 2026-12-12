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
)

/** The text for any failure of a call. Unknown codes fall back to the generic text. */
fun Throwable.toErrorText(): ErrorText = when {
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
