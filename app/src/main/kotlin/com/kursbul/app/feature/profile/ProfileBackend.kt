package com.kursbul.app.feature.profile

import com.kursbul.core.api.AccountApi
import com.kursbul.core.model.Account
import com.kursbul.core.model.BranchInterest
import com.kursbul.core.model.ChangePasswordRequest
import com.kursbul.core.model.EmailChangeRequest
import com.kursbul.core.model.Identity
import com.kursbul.core.model.NotificationPreference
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

    // Şifre ve e-posta (doc 13 "Settings")
    suspend fun changePassword(accountId: String, request: ChangePasswordRequest)

    suspend fun sendEmailChangeCode(accountId: String)

    suspend fun requestEmailChange(accountId: String, request: EmailChangeRequest)

    suspend fun confirmEmailChange(accountId: String, code: String)

    // Giriş yöntemleri (doc 17)
    suspend fun identities(accountId: String): List<Identity>

    suspend fun linkGoogle(accountId: String, idToken: String): Identity

    suspend fun unlinkIdentity(accountId: String, identityId: String)

    // Bildirim ayarları (doc 20)
    suspend fun notificationPreferences(accountId: String): List<NotificationPreference>

    suspend fun saveNotificationPreferences(accountId: String, preferences: List<NotificationPreference>): List<NotificationPreference>

    // İlgi alanları (doc 17)
    suspend fun branchInterests(accountId: String): List<BranchInterest>

    suspend fun setBranchInterests(accountId: String, branchIds: List<Int>): List<BranchInterest>

    /** Verilerim: the JSON text of "download my data". */
    suspend fun exportData(accountId: String): String
}

class ApiProfileBackend(private val api: AccountApi) : ProfileBackend {
    override suspend fun updateProfile(accountId: String, request: UpdateProfileRequest) = api.updateProfile(accountId, request)

    override suspend fun sessions(accountId: String) = api.sessions(accountId)

    override suspend fun endSession(accountId: String, sessionId: String) = api.endSession(accountId, sessionId)

    override suspend fun revokeAllSessions(accountId: String) = api.revokeAllSessions(accountId)

    override suspend fun sendDeletionCode(accountId: String) = api.sendDeletionCode(accountId)

    override suspend fun deleteAccount(accountId: String, request: DeleteAccountRequest) = api.deleteAccount(accountId, request)

    override suspend fun changePassword(accountId: String, request: ChangePasswordRequest) = api.changePassword(accountId, request)

    override suspend fun sendEmailChangeCode(accountId: String) = api.sendEmailChangeCode(accountId)

    override suspend fun requestEmailChange(accountId: String, request: EmailChangeRequest) = api.requestEmailChange(accountId, request)

    override suspend fun confirmEmailChange(accountId: String, code: String) = api.confirmEmailChange(accountId, code)

    override suspend fun identities(accountId: String) = api.identities(accountId)

    override suspend fun linkGoogle(accountId: String, idToken: String) = api.linkGoogle(accountId, idToken)

    override suspend fun unlinkIdentity(accountId: String, identityId: String) = api.unlinkIdentity(accountId, identityId)

    override suspend fun notificationPreferences(accountId: String) = api.notificationPreferences(accountId).preferences

    override suspend fun saveNotificationPreferences(accountId: String, preferences: List<NotificationPreference>) =
        api.saveNotificationPreferences(accountId, preferences).preferences

    override suspend fun branchInterests(accountId: String) = api.branchInterests(accountId)

    override suspend fun setBranchInterests(accountId: String, branchIds: List<Int>) = api.setBranchInterests(accountId, branchIds)

    override suspend fun exportData(accountId: String) = api.exportData(accountId)
}
