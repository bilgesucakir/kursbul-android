package com.kursbul.core.api

import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.Page
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** One course enrolment of a student (doc 30). */
@Serializable
public data class Enrolment(
    val id: String,
    val courseId: String = "",
    val courseName: String = "",
    val startDate: String = "",
    val endDate: String? = null,
    val open: Boolean = false,
    val source: String = "",
    val applicationId: String? = null,
    val firstDuesPeriodStart: String? = null,
    val personalAmount: Double? = null,
    val courseFree: Boolean = false,
    val coursePriceAmount: Double? = null,
    val courseCurrency: String? = null,
    val courseBillingPeriod: BillingPeriod? = null,
)

/** A whole student, for the student page. */
@Serializable
public data class StudentDetail(
    val id: String,
    val version: Int = 0,
    val firstName: String = "",
    val lastName: String = "",
    val birthDate: String = "",
    val age: Int? = null,
    val gender: String? = null,
    val schoolGrade: Int? = null,
    val guardianFirstName: String? = null,
    val guardianLastName: String? = null,
    val guardianPhone: String? = null,
    val guardianEmail: String? = null,
    val guardianRelationship: String? = null,
    val studentPhone: String? = null,
    val studentEmail: String? = null,
    val note: String? = null,
    val status: String = "ACTIVE",
    val appliedViaApp: Boolean = false,
    val source: String = "",
    val linkedToAccount: Boolean = false,
    val enrolments: List<Enrolment> = emptyList(),
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

@Serializable
public data class StudentCounts(val total: Int = 0, val byStatus: Map<String, Int> = emptyMap())

/** The list's filters; empty ones are left out of the query. */
public data class StudentQuery(
    val q: String = "",
    val courseId: String? = null,
    val status: String? = null,
    val source: String? = null,
    val sort: String = "NAME_ASC",
    val page: Int = 0,
)

@Serializable
public data class EnrolRequest(
    val courseId: String,
    val startDate: String? = null,
    /** The student keeps the discounted price after the discount ends; only for a course with a running discount. */
    val keepDiscountedPrice: Boolean? = null,
)

@Serializable
internal data class StatusRequest(val status: String)

@Serializable
internal data class EndRequest(val endDate: String)

/**
 * Kurum › Öğrenciler (doc 30). OWNER and STAFF read; writes need STUDENT_MANAGEMENT (403 PLAN_FEATURE_NOT_INCLUDED).
 * Create and update take the whole form as a JsonObject so cleared fields go as explicit nulls (a full replace).
 */
public interface StudentAdmin {
    public suspend fun list(providerId: String, query: StudentQuery, size: Int = LIST_SIZE): Page<StudentSummary>
    public suspend fun counts(providerId: String, query: StudentQuery): StudentCounts
    public suspend fun get(providerId: String, studentId: String): StudentDetail
    public suspend fun create(providerId: String, body: JsonObject): StudentDetail
    public suspend fun update(providerId: String, studentId: String, body: JsonObject): StudentDetail
    public suspend fun setStatus(providerId: String, studentId: String, status: String): StudentDetail
    public suspend fun remove(providerId: String, studentId: String)
    public suspend fun enrol(providerId: String, studentId: String, body: EnrolRequest): Enrolment
    public suspend fun endEnrolment(providerId: String, studentId: String, enrolmentId: String, endDate: String?): Enrolment
    public suspend fun updateEnrolment(providerId: String, studentId: String, enrolmentId: String, body: JsonObject): Enrolment

    /** Reads, open on every plan: the yoklamas, the aidat records and the equipment ([status] OPEN or CLOSED) of the student. */
    public suspend fun attendance(providerId: String, studentId: String, courseId: String?, from: String?, to: String?, page: Int): StudentAttendancePage
    public suspend fun dues(providerId: String, studentId: String, page: Int): Page<DuesRecord>
    public suspend fun equipment(providerId: String, studentId: String, status: String, page: Int, size: Int = LIST_SIZE): StudentEquipment

    public companion object {
        public const val LIST_SIZE: Int = 10
    }
}

public class StudentAdminApi(private val api: ApiClient) : StudentAdmin {
    private fun base(providerId: String, vararg more: String) = listOf("providers", providerId, "students") + more

    private fun filters(q: StudentQuery): List<Pair<String, String>> = buildList {
        q.courseId?.let { add("courseId" to it) }
        q.source?.let { add("source" to it) }
        q.q.trim().takeIf { it.isNotEmpty() }?.let { add("q" to it.take(100)) }
    }

    override suspend fun list(providerId: String, query: StudentQuery, size: Int): Page<StudentSummary> =
        api.get(base(providerId), filters(query) + listOfNotNull(query.status?.let { "status" to it }) +
            listOf("sort" to query.sort, "page" to query.page.toString(), "size" to size.toString()))

    override suspend fun counts(providerId: String, query: StudentQuery): StudentCounts = api.get(base(providerId, "counts"), filters(query))
    override suspend fun get(providerId: String, studentId: String): StudentDetail = api.get(base(providerId, studentId))
    override suspend fun create(providerId: String, body: JsonObject): StudentDetail = api.post(base(providerId), body)
    override suspend fun update(providerId: String, studentId: String, body: JsonObject): StudentDetail = api.put(base(providerId, studentId), body)
    override suspend fun setStatus(providerId: String, studentId: String, status: String): StudentDetail =
        api.post(base(providerId, studentId, "status"), StatusRequest(status))
    override suspend fun remove(providerId: String, studentId: String): Unit = api.delete(base(providerId, studentId))
    override suspend fun enrol(providerId: String, studentId: String, body: EnrolRequest): Enrolment =
        api.post(base(providerId, studentId, "enrolments"), body)
    override suspend fun endEnrolment(providerId: String, studentId: String, enrolmentId: String, endDate: String?): Enrolment =
        if (endDate == null) api.post(base(providerId, studentId, "enrolments", enrolmentId, "end"), EmptyBody)
        else api.post(base(providerId, studentId, "enrolments", enrolmentId, "end"), EndRequest(endDate))
    override suspend fun updateEnrolment(providerId: String, studentId: String, enrolmentId: String, body: JsonObject): Enrolment =
        api.put(base(providerId, studentId, "enrolments", enrolmentId), body)

    private fun paging(page: Int, size: Int = StudentAdmin.LIST_SIZE) = listOf("page" to page.toString(), "size" to size.toString())
    override suspend fun attendance(providerId: String, studentId: String, courseId: String?, from: String?, to: String?, page: Int): StudentAttendancePage =
        api.get(base(providerId, studentId, "attendance"), listOfNotNull(courseId?.let { "courseId" to it }, from?.let { "from" to it }, to?.let { "to" to it }) + paging(page))
    override suspend fun dues(providerId: String, studentId: String, page: Int): Page<DuesRecord> = api.get(base(providerId, studentId, "dues"), paging(page))
    override suspend fun equipment(providerId: String, studentId: String, status: String, page: Int, size: Int): StudentEquipment =
        api.get(base(providerId, studentId, "equipment"), paging(page, size) + ("status" to status))
}
