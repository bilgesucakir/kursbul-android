package com.kursbul.core.api

import com.kursbul.core.model.AcceptLegalRequest
import com.kursbul.core.model.Account
import com.kursbul.core.model.AppPermissionRequest
import com.kursbul.core.model.AppPermissionStatus
import com.kursbul.core.model.BranchInterest
import com.kursbul.core.model.BranchInterestsRequest
import com.kursbul.core.model.ChangePasswordRequest
import com.kursbul.core.model.CodeRequest
import com.kursbul.core.model.DeleteAccountRequest
import com.kursbul.core.model.EmailChangeRequest
import com.kursbul.core.model.Identity
import com.kursbul.core.model.LinkGoogleRequest
import com.kursbul.core.model.NotificationPreference
import com.kursbul.core.model.NotificationPreferences
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.model.SessionInfo
import com.kursbul.core.model.UpdateProfileRequest

/** Account calls (API docs 17 and 26). The account id always travels in the path; there is no `/me`. */
public class AccountApi(private val api: ApiClient) {
    /** Allowed for an account whose email is not verified yet. */
    public suspend fun get(accountId: String): Account = api.get(listOf("accounts", accountId))

    /** `POST /accounts/{accountId}/consents`: accepts the current terms and privacy notice (204). */
    public suspend fun acceptLegal(accountId: String, termsVersion: String, privacyVersion: String) {
        api.postNoContent(listOf("accounts", accountId, "consents"), AcceptLegalRequest(termsVersion, privacyVersion))
    }

    /** `PUT /accounts/{accountId}/profile`: a full replace (see [UpdateProfileRequest]); answers the new account. */
    public suspend fun updateProfile(accountId: String, request: UpdateProfileRequest): Account =
        api.put(listOf("accounts", accountId, "profile"), request)

    /** `GET /accounts/{accountId}/sessions`: the devices that are signed in. */
    public suspend fun sessions(accountId: String): List<SessionInfo> = api.get(listOf("accounts", accountId, "sessions"))

    /** `DELETE /accounts/{accountId}/sessions/{sessionId}` (204). */
    public suspend fun endSession(accountId: String, sessionId: String): Unit = api.delete(listOf("accounts", accountId, "sessions", sessionId))

    /** `POST /accounts/{accountId}/sessions/revoke-all` (204): every device, this one too. */
    public suspend fun revokeAllSessions(accountId: String): Unit = api.postEmpty(listOf("accounts", accountId, "sessions", "revoke-all"))

    /** `GET /accounts/{accountId}/identities`: the ways this account can sign in (API doc 17). */
    public suspend fun identities(accountId: String): List<Identity> = api.get(listOf("accounts", accountId, "identities"))

    /** `POST .../identities/google`: 409 `IDENTITY_IN_USE` or `METHOD_ALREADY_LINKED`. */
    public suspend fun linkGoogle(accountId: String, idToken: String): Identity =
        api.post(listOf("accounts", accountId, "identities", "google"), LinkGoogleRequest(idToken))

    /** `DELETE .../identities/{identityId}` (204): 409 `LAST_LOGIN_METHOD` when it is the only one. */
    public suspend fun unlinkIdentity(accountId: String, identityId: String): Unit =
        api.delete(listOf("accounts", accountId, "identities", identityId))

    /** `POST /accounts/{accountId}/deletion-code` (204): mails the code an account without a password needs to delete itself. */
    public suspend fun sendDeletionCode(accountId: String): Unit = api.postEmpty(listOf("accounts", accountId, "deletion-code"))

    /** `PUT /accounts/{accountId}/password` (204). The API then ends every session, this one too: the caller signs out. */
    public suspend fun changePassword(accountId: String, request: ChangePasswordRequest) {
        api.send(ApiRequest("PUT", listOf("accounts", accountId, "password"), body = api.encode(ChangePasswordRequest.serializer(), request)))
    }

    /** Email change step 0, accounts WITHOUT a password only: a code goes to the CURRENT address (202). */
    public suspend fun sendEmailChangeCode(accountId: String): Unit = api.postEmpty(listOf("accounts", accountId, "email-change", "code"))

    /** Step 1: the proof, then a code goes to the NEW address (202, the same answer for a taken address). */
    public suspend fun requestEmailChange(accountId: String, request: EmailChangeRequest): Unit =
        api.postNoContent(listOf("accounts", accountId, "email-change"), request)

    /** Step 2: the code from the new address (204). Every other session ends; this one refreshes by itself on the next call. */
    public suspend fun confirmEmailChange(accountId: String, code: String): Unit =
        api.postNoContent(listOf("accounts", accountId, "email-change", "confirm"), CodeRequest(code))

    /** `GET /accounts/{accountId}/notification-preferences` (API doc 20): every type on PUSH and EMAIL. */
    public suspend fun notificationPreferences(accountId: String): NotificationPreferences =
        api.get(listOf("accounts", accountId, "notification-preferences"))

    /** `PUT .../notification-preferences`: only the listed switches change; answers the full list. */
    public suspend fun saveNotificationPreferences(accountId: String, preferences: List<NotificationPreference>): NotificationPreferences =
        api.put(listOf("accounts", accountId, "notification-preferences"), NotificationPreferences(preferences))

    /**
     * `PUT .../app-permissions/android/location` (API doc 17, "App permissions"): what the person answered to the location permission on
     * this phone. Only the answer, never a position; the newest answer wins.
     */
    public suspend fun reportLocationPermission(accountId: String, status: AppPermissionStatus): Unit =
        api.putNoContent(listOf("accounts", accountId, "app-permissions", "android", "location"), AppPermissionRequest(status))

    /** `GET /accounts/{accountId}/branch-interests` (doc 17), USER accounts only (403 `INTERESTS_FOR_USERS_ONLY`). */
    public suspend fun branchInterests(accountId: String): List<BranchInterest> = api.get(listOf("accounts", accountId, "branch-interests"))

    /** `PUT .../branch-interests`: replaces the whole set (empty clears it); answers the new list. */
    public suspend fun setBranchInterests(accountId: String, branchIds: List<Int>): List<BranchInterest> =
        api.put(listOf("accounts", accountId, "branch-interests"), BranchInterestsRequest(branchIds))

    /**
     * `GET /accounts/{accountId}/data-export` (doc 17, "download my data"): the JSON file as text. At most 5 a day (429 with
     * `Retry-After`). The caller writes it where the person chose; it is never kept by the app.
     */
    public suspend fun exportData(accountId: String): String = api.send(ApiRequest("GET", listOf("accounts", accountId, "data-export")))

    /** `DELETE /accounts/{accountId}` with the proof in the body (204). 409 `SOLE_PROVIDER_OWNER`, 409 `PASSWORD_REAUTH_REQUIRED`. */
    public suspend fun deleteAccount(accountId: String, request: DeleteAccountRequest) {
        api.send(ApiRequest("DELETE", listOf("accounts", accountId), body = api.encode(DeleteAccountRequest.serializer(), request)))
    }
}

/** Public legal calls (API doc 26). */
public class LegalApi(private val api: ApiClient) {
    public suspend fun versions(): LegalVersions = api.get(listOf("legal", "versions"), authenticated = false)
}
