package com.kursbul.core.api

import com.kursbul.core.model.Page
import com.kursbul.core.model.InstantSerializer
import kotlinx.serialization.Serializable
import java.time.Instant

/** A course a student is in (`CourseRef`). */
@Serializable
public data class CourseRef(val id: String = "", val name: String = "")

/** One row of the kurum's students (`StudentSummary`, doc 30). */
@Serializable
public data class StudentSummary(
    val id: String,
    val firstName: String = "",
    val lastName: String = "",
    val birthDate: String = "",
    val age: Int? = null,
    val status: String = "",
    val source: String = "",
    val appliedViaApp: Boolean = false,
    val linkedToAccount: Boolean = false,
    val openCourses: List<CourseRef> = emptyList(),
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** The course's join code (doc 31): at most 180 days ahead; [usable] is on and not past its end. */
@Serializable
public data class JoinCode(
    val code: String = "",
    @Serializable(with = InstantSerializer::class) val expiresAt: Instant? = null,
    val enabled: Boolean = false,
    val usable: Boolean = false,
)

@Serializable
public data class JoinCodeSave(val expiresAt: String, val enabled: Boolean)

@Serializable
public data class JoinGuardian(val firstName: String? = null, val lastName: String? = null, val phone: String? = null, val relationship: String? = null)

@Serializable
public data class JoinSuggestedMatch(
    val studentId: String,
    val firstName: String = "",
    val lastName: String = "",
    val birthDate: String = "",
    val status: String = "",
    val matchedBy: List<String> = emptyList(),
    val linkedToAccount: Boolean = false,
    /** False for a student linked to another account or a PASSIVE one. */
    val matchable: Boolean = false,
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** A join request (`ProviderCourseJoinResponse`); [requesterName] is the profile name, never an email. */
@Serializable
public data class CourseJoin(
    val id: String,
    val courseId: String = "",
    val courseName: String = "",
    val status: String = "",
    val requesterName: String = "",
    val studentFirstName: String = "",
    val studentLastName: String = "",
    val studentBirthDate: String = "",
    val studentAge: Int? = null,
    val studentGender: String? = null,
    val studentGrade: Int? = null,
    val guardian: JoinGuardian? = null,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val expiresAt: Instant? = null,
    val suggestedMatches: List<JoinSuggestedMatch> = emptyList(),
) {
    val studentName: String get() = listOf(studentFirstName, studentLastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** Without [studentId] a new student is made (or the account's own is reused). [keepDiscountedPrice] only while the course has an active İndirim. */
@Serializable
public data class AcceptJoinRequest(val studentId: String? = null, val keepDiscountedPrice: Boolean? = null)

@Serializable
public data class RejectJoinRequest(val reason: String? = null)

/** Course › Üyeler on the kurum side (web CourseMembersTab): its students, its join code and the joins waiting for an answer. */
public interface CourseMembers {
    public suspend fun students(providerId: String, courseId: String, size: Int = STUDENTS): Page<StudentSummary>
    /** 404 JOIN_CODE_NOT_FOUND while the course has no code yet. */
    public suspend fun code(providerId: String, courseId: String): JoinCode
    public suspend fun saveCode(providerId: String, courseId: String, body: JoinCodeSave): JoinCode
    public suspend fun renewCode(providerId: String, courseId: String): JoinCode
    public suspend fun pending(providerId: String, courseId: String, size: Int = PENDING): Page<CourseJoin>
    public suspend fun accept(providerId: String, joinId: String, body: AcceptJoinRequest): CourseJoin
    public suspend fun reject(providerId: String, joinId: String, body: RejectJoinRequest): CourseJoin

    public companion object {
        public const val STUDENTS: Int = 100
        public const val PENDING: Int = 50
    }
}

public class CourseMembersApi(private val api: ApiClient) : CourseMembers {
    private fun codePath(providerId: String, courseId: String, vararg more: String) = listOf("providers", providerId, "courses", courseId, "join-code") + more
    private fun joins(providerId: String, vararg more: String) = listOf("providers", providerId, "course-joins") + more

    override suspend fun students(providerId: String, courseId: String, size: Int): Page<StudentSummary> =
        api.get(listOf("providers", providerId, "students"), listOf("courseId" to courseId, "sort" to "NAME_ASC", "page" to "0", "size" to size.toString()))

    override suspend fun code(providerId: String, courseId: String): JoinCode = api.get(codePath(providerId, courseId))

    override suspend fun saveCode(providerId: String, courseId: String, body: JoinCodeSave): JoinCode = api.put(codePath(providerId, courseId), body)

    override suspend fun renewCode(providerId: String, courseId: String): JoinCode = api.post(codePath(providerId, courseId, "renew"), EmptyBody)

    override suspend fun pending(providerId: String, courseId: String, size: Int): Page<CourseJoin> =
        api.get(joins(providerId), listOf("courseId" to courseId, "status" to "PENDING", "page" to "0", "size" to size.toString()))

    override suspend fun accept(providerId: String, joinId: String, body: AcceptJoinRequest): CourseJoin = api.post(joins(providerId, joinId, "accept"), body)

    override suspend fun reject(providerId: String, joinId: String, body: RejectJoinRequest): CourseJoin = api.post(joins(providerId, joinId, "reject"), body)
}

@Serializable
public object EmptyBody
