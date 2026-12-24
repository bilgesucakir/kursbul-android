package com.kursbul.core.api

import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.DuesReminder
import com.kursbul.core.model.Page
import kotlinx.serialization.Serializable

/** `POST/PUT .../announcements` (doc 20): title up to 150, body up to 5000. */
@Serializable
public data class AnnouncementRequest(val title: String, val body: String, val pinned: Boolean)

/** `POST/PUT .../events` (doc 20): instants on the Turkish clock; the end is optional. */
@Serializable
public data class CourseEventRequest(
    val title: String,
    val startsAt: String,
    val endsAt: String?,
    val place: String?,
    val description: String?,
    val linkUrl: String?,
)

/**
 * The kurum side of a course's Kurs alanı (web `spaceStaffApi`): OWNER and STAFF alike. An archived course answers writes with
 * 409 COURSE_ARCHIVED; events need COURSE_SPACE_EVENTS (403 PLAN_FEATURE_NOT_INCLUDED). Also the dues reminder, which Takvim reads.
 */
public interface SpaceStaff {
    public suspend fun announcements(providerId: String, courseId: String, page: Int = 0, size: Int = SIZE): Page<Announcement>
    public suspend fun createAnnouncement(providerId: String, courseId: String, body: AnnouncementRequest): Announcement
    public suspend fun updateAnnouncement(providerId: String, courseId: String, id: String, body: AnnouncementRequest): Announcement
    public suspend fun deleteAnnouncement(providerId: String, courseId: String, id: String)

    /** Upcoming (soonest first) or, with [past], the events that are over (newest first). */
    public suspend fun events(providerId: String, courseId: String, past: Boolean, page: Int = 0, size: Int = SIZE): Page<CourseEvent>
    public suspend fun createEvent(providerId: String, courseId: String, body: CourseEventRequest): CourseEvent
    public suspend fun updateEvent(providerId: String, courseId: String, id: String, body: CourseEventRequest): CourseEvent
    public suspend fun deleteEvent(providerId: String, courseId: String, id: String)

    /** `GET .../dues/reminder`: the payment period of a paid monthly course. */
    public suspend fun duesReminder(providerId: String, courseId: String): DuesReminder

    public companion object {
        /** The phone list size (owner: 10). */
        public const val SIZE: Int = 10
    }
}

public class SpaceStaffApi(private val api: ApiClient) : SpaceStaff {
    private fun course(providerId: String, courseId: String, vararg more: String): List<String> =
        listOf("providers", providerId, "courses", courseId) + more
    private fun paging(page: Int, size: Int) = listOf("page" to page.toString(), "size" to size.toString())

    override suspend fun announcements(providerId: String, courseId: String, page: Int, size: Int): Page<Announcement> =
        api.get(course(providerId, courseId, "announcements"), paging(page, size))

    override suspend fun createAnnouncement(providerId: String, courseId: String, body: AnnouncementRequest): Announcement =
        api.post(course(providerId, courseId, "announcements"), body)

    override suspend fun updateAnnouncement(providerId: String, courseId: String, id: String, body: AnnouncementRequest): Announcement =
        api.put(course(providerId, courseId, "announcements", id), body)

    override suspend fun deleteAnnouncement(providerId: String, courseId: String, id: String) {
        api.delete(course(providerId, courseId, "announcements", id))
    }

    override suspend fun events(providerId: String, courseId: String, past: Boolean, page: Int, size: Int): Page<CourseEvent> =
        api.get(course(providerId, courseId, "events"), paging(page, size) + ("past" to past.toString()))

    override suspend fun createEvent(providerId: String, courseId: String, body: CourseEventRequest): CourseEvent =
        api.post(course(providerId, courseId, "events"), body)

    override suspend fun updateEvent(providerId: String, courseId: String, id: String, body: CourseEventRequest): CourseEvent =
        api.put(course(providerId, courseId, "events", id), body)

    override suspend fun deleteEvent(providerId: String, courseId: String, id: String) {
        api.delete(course(providerId, courseId, "events", id))
    }

    override suspend fun duesReminder(providerId: String, courseId: String): DuesReminder =
        api.get(course(providerId, courseId, "dues", "reminder"))
}
