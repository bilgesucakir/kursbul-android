package com.kursbul.core.model

import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * One course of Kurslarım (API doc 20 `GET /accounts/{accountId}/courses`): one row per accepted application (a parent with two children in one
 * course has two rows), or per enrolment the kurum made for the account's own student.
 */
@Serializable
public data class MyCourse(
    val applicationId: String? = null,
    /** "APPLICATION" or "ENROLMENT"; older answers have none. */
    val source: String? = null,
    val studentId: String? = null,
    val courseId: String,
    val courseType: CourseType = CourseType.UNKNOWN,
    val lessonFormat: LessonFormat = LessonFormat.UNKNOWN,
    val courseName: String = "",
    val providerId: String? = null,
    val providerName: String = "",
    val applicantFirstName: String = "",
    val applicantLastName: String = "",
) {
    /** A stable key for lists: the application, else the student and course of an enrolment. */
    val key: String get() = applicationId ?: "e:${studentId.orEmpty()}:$courseId"

    /** The row is for someone else than the account's own person (then the card says "X için"). Unknown own name: never. */
    public fun isForOther(ownFirst: String?, ownLast: String?): Boolean {
        if (ownFirst.isNullOrBlank() || ownLast.isNullOrBlank()) return false
        return norm("$applicantFirstName $applicantLastName") != norm("$ownFirst $ownLast")
    }

    val applicantName: String get() = listOf(applicantFirstName, applicantLastName).filter { it.isNotBlank() }.joinToString(" ")

    private fun norm(s: String) = s.trim().replace(Regex("\\s+"), " ").lowercase(java.util.Locale.forLanguageTag("tr"))
}

/** An event of a course space (doc 20): the next ones of all the account's courses come from `GET /accounts/{accountId}/events`. */
@Serializable
public data class CourseEvent(
    val id: String,
    val courseId: String = "",
    val courseName: String = "",
    val title: String = "",
    @Serializable(with = InstantSerializer::class) val startsAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val endsAt: Instant? = null,
    val place: String? = null,
    val description: String? = null,
    val linkUrl: String? = null,
    /** Kurum side only: how many current members read it, never who. */
    val readCount: Int? = null,
    /** Kurum side only: how many members can read it now. */
    val audienceCount: Int? = null,
)

/** A request to join a course with the kurum's invite code (doc 21); Kurslarım lists the ones still waiting. */
@Serializable
public data class MyCourseJoin(
    val id: String,
    val courseId: String = "",
    val courseName: String = "",
    val providerName: String = "",
    val status: String = "",
    val studentFirstName: String = "",
    val studentLastName: String = "",
    @Serializable(with = InstantSerializer::class) val expiresAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
) {
    val studentName: String get() = listOf(studentFirstName, studentLastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** An announcement of a course space (doc 20); pinned ones come first. */
@Serializable
public data class Announcement(
    val id: String,
    val courseId: String = "",
    val title: String = "",
    val body: String = "",
    val pinned: Boolean = false,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    val readCount: Int? = null,
    val audienceCount: Int? = null,
)

/** One lesson of the attendance of one student; `heldDate` is "YYYY-MM-DD", `heldTime` "HH:mm:ss". */
@Serializable
public data class AttendanceSession(
    val sessionId: String,
    val heldDate: String = "",
    val heldTime: String = "",
    val present: Boolean = false,
)

@Serializable
public data class AttendanceSummary(val sessionCount: Int = 0, val presentCount: Int = 0, val absentCount: Int = 0)

@Serializable
public data class StudentAttendance(
    val studentId: String,
    val firstName: String = "",
    val lastName: String = "",
    val summary: AttendanceSummary = AttendanceSummary(),
    val sessions: List<AttendanceSession> = emptyList(),
)

/** The account's own students' attendance in one course; `students` is empty when the kurum has not linked one. */
@Serializable
public data class CourseAttendance(val courseId: String = "", val courseName: String = "", val students: List<StudentAttendance> = emptyList())

@Serializable
public data class DuesPayment(
    val id: String,
    val billingPeriod: String? = null,
    val periodStart: String? = null,
    val periodEnd: String? = null,
    val periodLabel: String? = null,
    val amount: Double = 0.0,
    val paidOn: String = "",
)

@Serializable
public data class DuesDue(
    val periodStart: String? = null,
    val periodEnd: String? = null,
    val dueDate: String? = null,
    val amount: Double = 0.0,
    val overdue: Boolean = false,
)

@Serializable
public data class StudentDues(
    val studentId: String,
    val firstName: String = "",
    val lastName: String = "",
    val paidUntil: String? = null,
    val payments: List<DuesPayment> = emptyList(),
    val due: List<DuesDue> = emptyList(),
)

@Serializable
public data class DuesReminder(val enabled: Boolean = false, val startDay: Int? = null, val endDay: Int? = null)

/** Dues of one course: the period, what is due and what was paid, per linked student. The kurum records payments; Kursbul takes none. */
@Serializable
public data class CourseDues(
    val courseId: String = "",
    val courseName: String = "",
    val billingPeriod: String? = null,
    val priceAmount: Double? = null,
    val currency: String? = null,
    val courseFree: Boolean = false,
    val reminder: DuesReminder = DuesReminder(),
    val students: List<StudentDues> = emptyList(),
)

/** `POST .../course-joins/lookup`: the course an invite code belongs to and what the form must ask (doc 31). */
@Serializable
public data class JoinLookup(
    val courseId: String,
    val courseName: String = "",
    val providerName: String = "",
    val courseType: CourseType = CourseType.UNKNOWN,
    val lessonFormat: LessonFormat = LessonFormat.UNKNOWN,
    val ageMin: Int? = null,
    val ageMax: Int? = null,
    val gender: CourseGender = CourseGender.ALL,
    val genderRequired: Boolean = false,
    val gradeRequired: Boolean = false,
    val gradeMin: Int? = null,
    val gradeMax: Int? = null,
    val allGradeLevels: Boolean = false,
)

@Serializable
public data class JoinCodeRequest(val code: String)

@Serializable
public data class JoinStudent(
    val firstName: String,
    val lastName: String,
    val birthDate: String,
    val gender: ApplicantGender? = null,
    val grade: Int? = null,
) {
    override fun toString(): String = "JoinStudent()"
}

@Serializable
public data class JoinConsents(val privacyNoticeVersion: String, val guardianVersion: String? = null, val guardianConsent: Boolean? = null)

/** The body of a join: a guardian block (with its consent) only under 18; a grade only for Eğitim; a gender only when the course asks. */
@Serializable
public data class JoinRequest(val code: String, val student: JoinStudent, val guardian: GuardianBlock? = null, val consents: JoinConsents) {
    override fun toString(): String = "JoinRequest()"
}
