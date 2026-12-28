package com.kursbul.app.testing

import com.kursbul.app.feature.profile.ProfileBackend
import com.kursbul.core.api.ReportTarget
import com.kursbul.core.api.UserActions
import com.kursbul.core.model.Account
import com.kursbul.core.model.AccountLanguage
import com.kursbul.core.model.BranchInterest
import com.kursbul.core.model.ChangePasswordRequest
import com.kursbul.core.model.EmailChangeRequest
import com.kursbul.core.model.Identity
import com.kursbul.core.model.NotificationPreference
import com.kursbul.core.model.DeleteAccountRequest
import com.kursbul.core.model.Page
import com.kursbul.core.model.SavedCourse
import com.kursbul.core.model.SessionInfo
import com.kursbul.core.model.UpdateProfileRequest

/** A scriptable [ProfileBackend]: [calls] records what was asked by name (never a password or a code). */
class FakeProfileBackend : ProfileBackend {
    val calls = mutableListOf<String>()
    var lastProfile: UpdateProfileRequest? = null
    var lastDelete: DeleteAccountRequest? = null
    var onUpdate: suspend (UpdateProfileRequest) -> Account = { account().copy(firstName = it.firstName, lastName = it.lastName, phone = it.phone, homeCityId = it.homeCityId, homeDistrictId = it.homeDistrictId, homeNeighborhoodId = it.homeNeighborhoodId, language = it.language ?: AccountLanguage.TR) }
    var onSessions: suspend () -> List<SessionInfo> = { emptyList() }
    var onEnd: suspend (String) -> Unit = {}
    var onRevokeAll: suspend () -> Unit = {}
    var onSendCode: suspend () -> Unit = {}
    var onDelete: suspend (DeleteAccountRequest) -> Unit = {}

    override suspend fun updateProfile(accountId: String, request: UpdateProfileRequest): Account {
        calls += "updateProfile"
        lastProfile = request
        return onUpdate(request)
    }

    override suspend fun sessions(accountId: String): List<SessionInfo> {
        calls += "sessions"
        return onSessions()
    }

    override suspend fun endSession(accountId: String, sessionId: String) {
        calls += "end $sessionId"
        onEnd(sessionId)
    }

    override suspend fun revokeAllSessions(accountId: String) {
        calls += "revokeAll"
        onRevokeAll()
    }

    override suspend fun sendDeletionCode(accountId: String) {
        calls += "sendCode"
        onSendCode()
    }

    override suspend fun deleteAccount(accountId: String, request: DeleteAccountRequest) {
        calls += "delete"
        lastDelete = request
        onDelete(request)
    }

    var lastPassword: ChangePasswordRequest? = null
    var lastEmailChange: EmailChangeRequest? = null
    var onChangePassword: suspend (ChangePasswordRequest) -> Unit = {}
    var onSendEmailCode: suspend () -> Unit = {}
    var onRequestEmail: suspend (EmailChangeRequest) -> Unit = {}
    var onConfirmEmail: suspend (String) -> Unit = {}
    var onPrefs: suspend () -> List<NotificationPreference> = { emptyList() }
    var onSavePrefs: suspend (List<NotificationPreference>) -> List<NotificationPreference> = { it }
    var onInterests: suspend () -> List<BranchInterest> = { emptyList() }
    var onSetInterests: suspend (List<Int>) -> List<BranchInterest> = { ids -> ids.map { BranchInterest(id = it, nameTr = "B$it", nameEn = "B$it") } }
    var onExport: suspend () -> String = { "{}" }
    var onIdentities: suspend () -> List<Identity> = { emptyList() }
    var onLinkGoogle: suspend (String) -> Identity = { Identity("i-google", Identity.GOOGLE) }
    var onUnlink: suspend (String) -> Unit = {}

    override suspend fun identities(accountId: String): List<Identity> {
        calls += "identities"
        return onIdentities()
    }

    override suspend fun linkGoogle(accountId: String, idToken: String): Identity {
        calls += "linkGoogle"
        return onLinkGoogle(idToken)
    }

    override suspend fun unlinkIdentity(accountId: String, identityId: String) {
        calls += "unlink $identityId"
        onUnlink(identityId)
    }

    override suspend fun changePassword(accountId: String, request: ChangePasswordRequest) {
        calls += "changePassword"
        lastPassword = request
        onChangePassword(request)
    }

    override suspend fun sendEmailChangeCode(accountId: String) {
        calls += "sendEmailCode"
        onSendEmailCode()
    }

    override suspend fun requestEmailChange(accountId: String, request: EmailChangeRequest) {
        calls += "requestEmail"
        lastEmailChange = request
        onRequestEmail(request)
    }

    override suspend fun confirmEmailChange(accountId: String, code: String) {
        calls += "confirmEmail"
        onConfirmEmail(code)
    }

    override suspend fun notificationPreferences(accountId: String): List<NotificationPreference> {
        calls += "prefs"
        return onPrefs()
    }

    override suspend fun saveNotificationPreferences(accountId: String, preferences: List<NotificationPreference>): List<NotificationPreference> {
        calls += "savePrefs"
        return onSavePrefs(preferences)
    }

    override suspend fun branchInterests(accountId: String): List<BranchInterest> {
        calls += "interests"
        return onInterests()
    }

    override suspend fun setBranchInterests(accountId: String, branchIds: List<Int>): List<BranchInterest> {
        calls += "setInterests ${branchIds.sorted()}"
        return onSetInterests(branchIds)
    }

    override suspend fun exportData(accountId: String): String {
        calls += "export"
        return onExport()
    }
}

/** A scriptable [UserActions] for the saved list: the list answers [onSaved]; saves and removals are recorded. */
class FakeUserActions : UserActions {
    val calls = mutableListOf<String>()
    var onSaved: suspend (Int) -> Page<SavedCourse> = { Page() }
    var onUnsave: suspend (String) -> Unit = {}
    var onSave: suspend (String) -> Unit = {}

    override suspend fun savedIds(accountId: String): List<String> = emptyList()

    override suspend fun savedCourses(accountId: String, page: Int, size: Int): Page<SavedCourse> {
        calls += "page $page"
        return onSaved(page)
    }

    override suspend fun save(accountId: String, courseId: String) {
        calls += "save $courseId"
        onSave(courseId)
    }

    override suspend fun unsave(accountId: String, courseId: String) {
        calls += "unsave $courseId"
        onUnsave(courseId)
    }

    override suspend fun report(accountId: String, target: ReportTarget, targetId: String, reason: String) = Unit

    /** The courses whose `apply-start` beacon was sent. */
    val applyStarts = mutableListOf<String>()

    override suspend fun beaconApplyStart(courseId: String) {
        applyStarts += courseId
    }

    override suspend fun beaconContactTap(courseId: String) = Unit
}

/** A page of saved courses numbered from [from]. */
fun savedPage(page: Int, totalPages: Int, from: Int, count: Int, total: Long = totalPages * 2L) =
    Page(items = (from until from + count).map { SavedCourse(card = card("c$it")) }, page = page, size = count, totalElements = total, totalPages = totalPages)
