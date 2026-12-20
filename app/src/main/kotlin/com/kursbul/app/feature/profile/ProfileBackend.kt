package com.kursbul.app.feature.profile

import com.kursbul.core.api.AccountApi
import com.kursbul.core.model.Account
import com.kursbul.core.model.DeleteAccountRequest
import com.kursbul.core.model.SessionInfo
import com.kursbul.core.model.UpdateProfileRequest

/** The account calls the Profil pages need (API doc 17). A fake replaces it in tests. */
interface ProfileBackend {
    suspend fun updateProfile(accountId: String, request: UpdateProfileRequest): Account

    suspend fun sessions(accountId: String): List<SessionInfo>

    suspend fun endSession(accountId: String, sessionId: String)

    /** Ends every session, this phone's too. */
    suspend fun revokeAllSessions(accountId: String)

    /** Mails the deletion code to an account that has no password. */
    suspend fun sendDeletionCode(accountId: String)

    suspend fun deleteAccount(accountId: String, request: DeleteAccountRequest)
}

class ApiProfileBackend(private val api: AccountApi) : ProfileBackend {
    override suspend fun updateProfile(accountId: String, request: UpdateProfileRequest) = api.updateProfile(accountId, request)

    override suspend fun sessions(accountId: String) = api.sessions(accountId)

    override suspend fun endSession(accountId: String, sessionId: String) = api.endSession(accountId, sessionId)

    override suspend fun revokeAllSessions(accountId: String) = api.revokeAllSessions(accountId)

    override suspend fun sendDeletionCode(accountId: String) = api.sendDeletionCode(accountId)

    override suspend fun deleteAccount(accountId: String, request: DeleteAccountRequest) = api.deleteAccount(accountId, request)
}
