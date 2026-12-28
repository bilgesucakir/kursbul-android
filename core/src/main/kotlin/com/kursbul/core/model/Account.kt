package com.kursbul.core.model

import com.kursbul.core.api.UnknownFallbackEnumSerializer
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

@Serializable(with = AccountTypeSerializer::class)
public enum class AccountType { USER, PROVIDER_MANAGER, ADMIN, UNKNOWN }

internal object AccountTypeSerializer :
    UnknownFallbackEnumSerializer<AccountType>("AccountType", AccountType.entries.toTypedArray(), AccountType.UNKNOWN)

@Serializable(with = AccountStatusSerializer::class)
public enum class AccountStatus { ACTIVE, DISABLED, UNKNOWN }

internal object AccountStatusSerializer :
    UnknownFallbackEnumSerializer<AccountStatus>("AccountStatus", AccountStatus.entries.toTypedArray(), AccountStatus.UNKNOWN)

@Serializable(with = AccountLanguageSerializer::class)
public enum class AccountLanguage { TR, EN, UNKNOWN }

internal object AccountLanguageSerializer :
    UnknownFallbackEnumSerializer<AccountLanguage>("AccountLanguage", AccountLanguage.entries.toTypedArray(), AccountLanguage.UNKNOWN)

/**
 * `GET /accounts/{accountId}` (API doc 17). [accountType] picks the side of the app (USER: user side;
 * PROVIDER_MANAGER: kurum side); [legalUpdateRequired] means the accept screen comes first (doc 26).
 * `toString` hides the personal data so a log line can never leak it.
 */
@Serializable
public data class Account(
    val id: String,
    val accountType: AccountType = AccountType.UNKNOWN,
    val email: String,
    val emailVerified: Boolean = false,
    val firstName: String,
    val lastName: String,
    val phone: String? = null,
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate? = null,
    val status: AccountStatus = AccountStatus.UNKNOWN,
    val hasPassword: Boolean = false,
    val homeCityId: Int? = null,
    val homeCityName: String? = null,
    val homeDistrictId: Int? = null,
    val homeDistrictName: String? = null,
    val homeNeighborhoodId: Int? = null,
    val homeNeighborhoodName: String? = null,
    val language: AccountLanguage = AccountLanguage.UNKNOWN,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    val acceptedTermsVersion: String? = null,
    val acceptedPrivacyVersion: String? = null,
    val legalUpdateRequired: Boolean = false,
) {
    override fun toString(): String = "Account(id=$id, accountType=$accountType)"
}

/** One course in `GET /accounts/{accountId}/saved-courses` (API doc 17): when it was saved and the same card Ara shows. */
@Serializable
public data class SavedCourse(
    @Serializable(with = InstantSerializer::class) val savedAt: Instant? = null,
    val card: CourseCard,
)

/** One signed-in device in `GET /accounts/{accountId}/sessions`; [current] marks this phone. */
@Serializable
public data class SessionInfo(
    val id: String,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val lastUsedAt: Instant? = null,
    val deviceLabel: String? = null,
    val current: Boolean = false,
)

/**
 * `PUT /accounts/{accountId}/profile` replaces everything: what is left out is cleared. Only the language (of the emails) stays as it was
 * when it is left out.
 */
@Serializable
public data class UpdateProfileRequest(
    val firstName: String,
    val lastName: String,
    val phone: String? = null,
    val homeCityId: Int? = null,
    val homeDistrictId: Int? = null,
    val homeNeighborhoodId: Int? = null,
    val language: AccountLanguage? = null,
)

/** One way to sign in, from `GET /accounts/{accountId}/identities`: EMAIL_PASSWORD, GOOGLE or APPLE. */
@Serializable
public data class Identity(
    val id: String,
    val method: String = "",
    val providerEmail: String? = null,
    @Serializable(with = InstantSerializer::class) val lastUsedAt: Instant? = null,
) {
    override fun toString(): String = "Identity(id=$id, method=$method)"

    public companion object {
        public const val PASSWORD: String = "EMAIL_PASSWORD"
        public const val GOOGLE: String = "GOOGLE"
        public const val APPLE: String = "APPLE"
    }
}

/** `POST /accounts/{accountId}/identities/google`: the ID token is a secret, never logged. */
@Serializable
public data class LinkGoogleRequest(val idToken: String) {
    override fun toString(): String = "LinkGoogleRequest(hidden)"
}

/** `DELETE /accounts/{accountId}`: the password for an account with one, else the emailed [code]. */
@Serializable
public data class DeleteAccountRequest(val password: String? = null, val code: String? = null) {
    override fun toString(): String = "DeleteAccountRequest()"
}
