package com.kursbul.core.api

import com.kursbul.core.model.InstantSerializer
import com.kursbul.core.model.Page
import java.time.Instant
import kotlinx.serialization.Serializable

@Serializable
public data class RosterStudent(val id: String, val firstName: String = "", val lastName: String = "", val passive: Boolean = false)

/** The roster of one Turkish day (`GET /roster`): the students with an open enrolment that day. */
@Serializable
public data class Roster(val date: String = "", val students: List<RosterStudent> = emptyList())

/** One yoklama in the list; [heldDate] and [heldTime] are the Turkish clock ("2026-03-10", "15:30:15"). */
@Serializable
public data class AttendanceSummary(
    val id: String,
    val heldAt: String = "",
    val heldDate: String = "",
    val heldTime: String = "",
    val presentCount: Int = 0,
    val absentCount: Int = 0,
    /** Only with the student filter: whether that student came. */
    val studentPresent: Boolean? = null,
    val createdByName: String? = null,
    val updatedByName: String? = null,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val updatedAt: Instant? = null,
) {
    /** Changed after it was taken; the two stamps of a new yoklama are the same moment. */
    val edited: Boolean get() = updatedByName != null && createdAt != null && updatedAt != null && updatedAt.isAfter(createdAt.plusSeconds(1))
}

@Serializable
public data class AttendanceEntry(
    val studentId: String,
    val firstName: String = "",
    val lastName: String = "",
    val passive: Boolean = false,
    val present: Boolean = false,
    val note: String? = null,
)

@Serializable
public data class AttendanceSession(
    val id: String,
    val heldAt: String = "",
    val heldDate: String = "",
    val heldTime: String = "",
    val presentCount: Int = 0,
    val absentCount: Int = 0,
    val createdByName: String? = null,
    val updatedByName: String? = null,
    val version: Int = 0,
    val entries: List<AttendanceEntry> = emptyList(),
)

@Serializable
public data class AttendanceEntryRequest(val studentId: String, val present: Boolean, val note: String? = null)

@Serializable
public data class AttendanceCreateRequest(val heldAt: String, val entries: List<AttendanceEntryRequest>)

@Serializable
public data class AttendanceUpdateRequest(val heldAt: String, val entries: List<AttendanceEntryRequest>, val version: Int)

@Serializable
public data class AttendanceCounts(val sessionCount: Int = 0, val presentCount: Int = 0, val absentCount: Int = 0)

/**
 * Yoklama of one course (API doc 32). Reads are open on every plan; create, update and delete need ATTENDANCE
 * (403 PLAN_FEATURE_NOT_INCLUDED). A second yoklama at the same minute is 409 ATTENDANCE_ALREADY_EXISTS.
 */
@Serializable
public data class AttendanceCount(val sessions: Long = 0)

public interface Attendance {
    public suspend fun list(providerId: String, courseId: String, studentId: String?, page: Int, size: Int = SIZE, from: String? = null, to: String? = null): Page<AttendanceSummary>
    public suspend fun summary(providerId: String, courseId: String, studentId: String, from: String? = null, to: String? = null): AttendanceCounts
    public suspend fun roster(providerId: String, courseId: String, at: String): Roster
    public suspend fun get(providerId: String, courseId: String, sessionId: String): AttendanceSession
    public suspend fun create(providerId: String, courseId: String, body: AttendanceCreateRequest): AttendanceSession
    public suspend fun update(providerId: String, courseId: String, sessionId: String, body: AttendanceUpdateRequest): AttendanceSession
    public suspend fun delete(providerId: String, courseId: String, sessionId: String)
    /** How many yoklamas the kurum has over all courses. */
    public suspend fun count(providerId: String): Long

    public companion object {
        public const val SIZE: Int = 10
    }
}

public class AttendanceApi(private val api: ApiClient) : Attendance {
    private fun base(providerId: String, courseId: String, vararg more: String) = listOf("providers", providerId, "courses", courseId, "attendance") + more

    override suspend fun count(providerId: String): Long = api.get<AttendanceCount>(listOf("providers", providerId, "attendance", "count")).sessions

    override suspend fun list(providerId: String, courseId: String, studentId: String?, page: Int, size: Int, from: String?, to: String?): Page<AttendanceSummary> =
        api.get(base(providerId, courseId), listOfNotNull(studentId?.let { "studentId" to it }, from?.let { "from" to it }, to?.let { "to" to it }, "page" to page.toString(), "size" to size.toString()))

    override suspend fun summary(providerId: String, courseId: String, studentId: String, from: String?, to: String?): AttendanceCounts =
        api.get(base(providerId, courseId, "summary"), listOfNotNull("studentId" to studentId, from?.let { "from" to it }, to?.let { "to" to it }))

    override suspend fun roster(providerId: String, courseId: String, at: String): Roster = api.get(base(providerId, courseId, "roster"), listOf("at" to at))

    override suspend fun get(providerId: String, courseId: String, sessionId: String): AttendanceSession = api.get(base(providerId, courseId, sessionId))

    override suspend fun create(providerId: String, courseId: String, body: AttendanceCreateRequest): AttendanceSession = api.post(base(providerId, courseId), body)

    override suspend fun update(providerId: String, courseId: String, sessionId: String, body: AttendanceUpdateRequest): AttendanceSession =
        api.put(base(providerId, courseId, sessionId), body)

    override suspend fun delete(providerId: String, courseId: String, sessionId: String): Unit = api.delete(base(providerId, courseId, sessionId))
}
