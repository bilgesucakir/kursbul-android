package com.kursbul.core.api

import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseAttendance
import com.kursbul.core.model.CourseDues
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.JoinCodeRequest
import com.kursbul.core.model.JoinLookup
import com.kursbul.core.model.JoinRequest
import com.kursbul.core.model.MyCourse
import com.kursbul.core.model.MyCourseJoin
import com.kursbul.core.model.Page

/** What Kurslarım needs from the API (docs 20 and 21). A fake replaces it in tests. The account id is always in the path; there is no `/me`. */
public interface MyCourses {
    /** `GET /accounts/{accountId}/courses`: the courses the account is accepted to (or enrolled in). */
    public suspend fun courses(accountId: String, page: Int = 0, size: Int = LIST_SIZE): Page<MyCourse>

    /** `GET /accounts/{accountId}/events`: the next events of all those courses, soonest first. */
    public suspend fun upcomingEvents(accountId: String, page: Int = 0, size: Int = EVENTS_SIZE): Page<CourseEvent>

    /** `GET /accounts/{accountId}/course-joins?status=PENDING`: invite-code joins waiting for the kurum. */
    public suspend fun pendingJoins(accountId: String, page: Int = 0, size: Int = LIST_SIZE): Page<MyCourseJoin>

    /** `POST /accounts/{accountId}/course-joins/{joinId}/withdraw`: only while PENDING. */
    public suspend fun withdrawJoin(accountId: String, joinId: String): MyCourseJoin

    /** `GET .../courses/{courseId}/announcements`: pinned first, then newest. 404 when the account is not (or no longer) in the course. */
    public suspend fun announcements(accountId: String, courseId: String, page: Int = 0, size: Int = SPACE_SIZE): Page<Announcement>

    /** `GET .../courses/{courseId}/events?past=`: upcoming soonest first, or past newest first. */
    public suspend fun events(accountId: String, courseId: String, past: Boolean, page: Int = 0, size: Int = SPACE_SIZE): Page<CourseEvent>

    /** `POST .../announcements/{id}/read` (204, idempotent): lists never mark. */
    public suspend fun markAnnouncementRead(accountId: String, courseId: String, id: String)

    /** `POST .../events/{id}/read` (204, idempotent). */
    public suspend fun markEventRead(accountId: String, courseId: String, id: String)

    /** `GET .../courses/{courseId}/attendance`: the account's own students, newest lesson first. */
    public suspend fun attendance(accountId: String, courseId: String, size: Int = ATTENDANCE_SIZE): CourseAttendance

    /** `GET .../courses/{courseId}/dues`. */
    public suspend fun dues(accountId: String, courseId: String): CourseDues

    /** `POST .../course-joins/lookup`: 404 `JOIN_CODE_NOT_FOUND` for every wrong, off, expired or unusable code; each lookup counts against a limit. */
    public suspend fun lookupJoin(accountId: String, code: String): JoinLookup

    /** `POST .../course-joins` (201): the request waits for the kurum. */
    public suspend fun createJoin(accountId: String, request: JoinRequest): MyCourseJoin

    public companion object {
        /** Duyurular and Etkinlikler a page at a time: 10, as the web on a phone. */
        public const val SPACE_SIZE: Int = 10
        public const val ATTENDANCE_SIZE: Int = 50
        public const val LIST_SIZE: Int = 100
        public const val EVENTS_SIZE: Int = 5
    }
}

public class MyCoursesApi(private val api: ApiClient) : MyCourses {
    private fun paging(page: Int, size: Int) = listOf("page" to page.toString(), "size" to size.toString())

    override suspend fun courses(accountId: String, page: Int, size: Int): Page<MyCourse> =
        api.get(listOf("accounts", accountId, "courses"), paging(page, size))

    override suspend fun upcomingEvents(accountId: String, page: Int, size: Int): Page<CourseEvent> =
        api.get(listOf("accounts", accountId, "events"), paging(page, size))

    override suspend fun pendingJoins(accountId: String, page: Int, size: Int): Page<MyCourseJoin> =
        api.get(listOf("accounts", accountId, "course-joins"), listOf("status" to "PENDING") + paging(page, size))

    override suspend fun withdrawJoin(accountId: String, joinId: String): MyCourseJoin =
        api.request(ApiRequest("POST", listOf("accounts", accountId, "course-joins", joinId, "withdraw")), MyCourseJoin.serializer())

    private fun course(accountId: String, courseId: String) = listOf("accounts", accountId, "courses", courseId)

    override suspend fun announcements(accountId: String, courseId: String, page: Int, size: Int): Page<Announcement> =
        api.get(course(accountId, courseId) + "announcements", paging(page, size))

    override suspend fun events(accountId: String, courseId: String, past: Boolean, page: Int, size: Int): Page<CourseEvent> =
        api.get(course(accountId, courseId) + "events", listOf("past" to past.toString()) + paging(page, size))

    override suspend fun markAnnouncementRead(accountId: String, courseId: String, id: String): Unit =
        api.postEmpty(course(accountId, courseId) + listOf("announcements", id, "read"))

    override suspend fun markEventRead(accountId: String, courseId: String, id: String): Unit =
        api.postEmpty(course(accountId, courseId) + listOf("events", id, "read"))

    override suspend fun attendance(accountId: String, courseId: String, size: Int): CourseAttendance =
        api.get(course(accountId, courseId) + "attendance", listOf("size" to size.toString()))

    override suspend fun dues(accountId: String, courseId: String): CourseDues = api.get(course(accountId, courseId) + "dues")

    override suspend fun lookupJoin(accountId: String, code: String): JoinLookup =
        api.post(listOf("accounts", accountId, "course-joins", "lookup"), JoinCodeRequest(code))

    override suspend fun createJoin(accountId: String, request: JoinRequest): MyCourseJoin =
        api.post(listOf("accounts", accountId, "course-joins"), request)
}
