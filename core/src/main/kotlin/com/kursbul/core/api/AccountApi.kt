package com.kursbul.core.api

import com.kursbul.core.model.AcceptLegalRequest
import com.kursbul.core.model.Account
import com.kursbul.core.model.DeleteAccountRequest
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

    /** `POST /accounts/{accountId}/deletion-code` (204): mails the code an account without a password needs to delete itself. */
    public suspend fun sendDeletionCode(accountId: String): Unit = api.postEmpty(listOf("accounts", accountId, "deletion-code"))

    /** `DELETE /accounts/{accountId}` with the proof in the body (204). 409 `SOLE_PROVIDER_OWNER`, 409 `PASSWORD_REAUTH_REQUIRED`. */
    public suspend fun deleteAccount(accountId: String, request: DeleteAccountRequest) {
        api.send(ApiRequest("DELETE", listOf("accounts", accountId), body = api.encode(DeleteAccountRequest.serializer(), request)))
    }
}

/** Public legal calls (API doc 26). */
public class LegalApi(private val api: ApiClient) {
    public suspend fun versions(): LegalVersions = api.get(listOf("legal", "versions"), authenticated = false)
}
