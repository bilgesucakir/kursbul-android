package com.kursbul.app.testing

import com.kursbul.app.feature.profile.ProfileBackend
import com.kursbul.core.api.ReportTarget
import com.kursbul.core.api.UserActions
import com.kursbul.core.model.Account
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
    var onUpdate: suspend (UpdateProfileRequest) -> Account = { account().copy(firstName = it.firstName, lastName = it.lastName, phone = it.phone) }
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
