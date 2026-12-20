package com.kursbul.core.api

import com.kursbul.core.model.Page
import com.kursbul.core.model.SavedCourse
import kotlinx.serialization.Serializable

@Serializable
public data class SavedIds(val courseIds: List<String> = emptyList())

@Serializable
public data class ReportRequest(val targetType: String, val targetId: String, val reason: String)

/** What can be reported from the phone (API doc 21). */
public enum class ReportTarget { COURSE, PROVIDER, MESSAGE }

/** What the signed-in person does on the course and kurum pages. A fake replaces it in tests. */
public interface UserActions {
    /** `GET /accounts/{accountId}/saved-courses/ids`: the saved courses that are public now. */
    public suspend fun savedIds(accountId: String): List<String>

    /** `GET /accounts/{accountId}/saved-courses?page&size`: newest saved first; [page] counts from 0. A course that is not public now is left out. */
    public suspend fun savedCourses(accountId: String, page: Int, size: Int = SearchApi.PAGE_SIZE): Page<SavedCourse>

    /** `PUT .../saved-courses/{courseId}` (204, idempotent). */
    public suspend fun save(accountId: String, courseId: String)

    /** `DELETE .../saved-courses/{courseId}` (204, idempotent). */
    public suspend fun unsave(accountId: String, courseId: String)

    /** `POST /accounts/{accountId}/reports` (201; 409 `ALREADY_REPORTED`, 429 after 20 a day). [reason] is 1 to 500 characters. */
    public suspend fun report(accountId: String, target: ReportTarget, targetId: String, reason: String)

    /** `POST /courses/{courseId}/events/apply-start` (public beacon, 204). Never throws: counting must not break the page. */
    public suspend fun beaconApplyStart(courseId: String)

    /** `POST /courses/{courseId}/events/contact-tap` (public beacon, 204). Never throws. */
    public suspend fun beaconContactTap(courseId: String)
}

public class UserActionsApi(private val api: ApiClient) : UserActions {
    override suspend fun savedIds(accountId: String): List<String> =
        api.get<SavedIds>(listOf("accounts", accountId, "saved-courses", "ids")).courseIds

    override suspend fun savedCourses(accountId: String, page: Int, size: Int): Page<SavedCourse> =
        api.get(listOf("accounts", accountId, "saved-courses"), listOf("page" to page.toString(), "size" to size.toString()))

    override suspend fun save(accountId: String, courseId: String) {
        api.send(ApiRequest("PUT", listOf("accounts", accountId, "saved-courses", courseId)))
    }

    override suspend fun unsave(accountId: String, courseId: String): Unit = api.delete(listOf("accounts", accountId, "saved-courses", courseId))

    override suspend fun report(accountId: String, target: ReportTarget, targetId: String, reason: String) {
        api.postNoContent(
            listOf("accounts", accountId, "reports"),
            ReportRequest(target.name, targetId, reason.trim().take(MAX_REASON)),
        )
    }

    override suspend fun beaconApplyStart(courseId: String): Unit = beacon(courseId, "apply-start")

    override suspend fun beaconContactTap(courseId: String): Unit = beacon(courseId, "contact-tap")

    private suspend fun beacon(courseId: String, kind: String) {
        try {
            api.send(ApiRequest("POST", listOf("courses", courseId, "events", kind), authenticated = false))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Counting is best effort: a failed beacon is never shown.
        }
    }

    public companion object {
        public const val MAX_REASON: Int = 500
    }
}
