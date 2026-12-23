package com.kursbul.core.model

import com.kursbul.core.api.UnknownFallbackEnumSerializer
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

// Applications (API doc 19). Every enum decodes an unknown value to UNKNOWN. The classes that hold a person's answers
// (names, health, notes) print without them, so a log line can never leak them.

@Serializable(with = ApplicationStatusSerializer::class)
public enum class ApplicationStatus {
    SUBMITTED,
    IN_REVIEW,
    TRYOUT_PENDING,
    ACCEPTED,
    REJECTED,
    WITHDRAWN,
    LEFT,
    REMOVED,
    COURSE_DELETED,
    UNKNOWN,
}

internal object ApplicationStatusSerializer :
    UnknownFallbackEnumSerializer<ApplicationStatus>("ApplicationStatus", ApplicationStatus.entries.toTypedArray(), ApplicationStatus.UNKNOWN)

/** Who the application is for: the account holder, their child, or someone else. */
@Serializable(with = ApplicationRelationshipSerializer::class)
public enum class ApplicationRelationship { SELF, CHILD, OTHER, UNKNOWN }

internal object ApplicationRelationshipSerializer :
    UnknownFallbackEnumSerializer<ApplicationRelationship>(
        "ApplicationRelationship",
        ApplicationRelationship.entries.toTypedArray(),
        ApplicationRelationship.UNKNOWN,
    )

@Serializable(with = GuardianRelationshipSerializer::class)
public enum class GuardianRelationship { MOTHER, FATHER, LEGAL_GUARDIAN, UNKNOWN }

internal object GuardianRelationshipSerializer :
    UnknownFallbackEnumSerializer<GuardianRelationship>(
        "GuardianRelationship",
        GuardianRelationship.entries.toTypedArray(),
        GuardianRelationship.UNKNOWN,
    )

/** The applicant's gender (the form offers Kadın and Erkek). */
@Serializable(with = ApplicantGenderSerializer::class)
public enum class ApplicantGender { FEMALE, MALE, UNKNOWN }

internal object ApplicantGenderSerializer :
    UnknownFallbackEnumSerializer<ApplicantGender>("ApplicantGender", ApplicantGender.entries.toTypedArray(), ApplicantGender.UNKNOWN)

@Serializable(with = RejectionReasonSerializer::class)
public enum class RejectionReason { DID_NOT_ATTEND_TRYOUT, AGE_NOT_SUITABLE, TRYOUT_RESULT, COURSE_FULL, OTHER, UNKNOWN }

internal object RejectionReasonSerializer :
    UnknownFallbackEnumSerializer<RejectionReason>("RejectionReason", RejectionReason.entries.toTypedArray(), RejectionReason.UNKNOWN)

// ---- what is sent ----

/** The applicant block of the request. [grade] is 1 to 13 (13 = university), Eğitim only. */
@Serializable
public data class ApplicantBlock(
    val firstName: String,
    val lastName: String,
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate,
    val gender: ApplicantGender? = null,
    val phone: String? = null,
    val grade: Int? = null,
) {
    override fun toString(): String = "ApplicantBlock()"
}

@Serializable
public data class GuardianBlock(
    val firstName: String,
    val lastName: String,
    val phone: String = "",
    val relationship: GuardianRelationship = GuardianRelationship.UNKNOWN,
) {
    override fun toString(): String = "GuardianBlock()"
}

/** Height and weight are Spor only and both or neither; the support needs are for every type. */
@Serializable
public data class HealthBlock(
    val heightCm: Int? = null,
    val weightKg: Double? = null,
    val hasSupportNeeds: Boolean,
    val supportNeedsText: String? = null,
) {
    override fun toString(): String = "HealthBlock()"
}

/** Which version of each legal text the person ticked. A consent that does not apply is left out. */
@Serializable
public data class ApplicationConsents(
    val privacyNoticeVersion: String,
    val guardianConsent: Boolean? = null,
    val guardianVersion: String? = null,
    val healthDataConsent: Boolean? = null,
    val healthConsentVersion: String? = null,
)

/** `POST /accounts/{accountId}/applications`. Blocks that do not apply are left out, never sent empty. */
@Serializable
public data class ApplicationRequest(
    val courseId: String,
    val applicant: ApplicantBlock,
    val relationship: ApplicationRelationship,
    val guardian: GuardianBlock? = null,
    val notes: String? = null,
    val health: HealthBlock? = null,
    val healthWarningsAcknowledged: Boolean? = null,
    val consents: ApplicationConsents,
) {
    override fun toString(): String = "ApplicationRequest(courseId=$courseId)"
}

// ---- what comes back ----

/** The tryout the provider entered; the applicant sees it only while the application waits for it. */
@Serializable
public data class ApplicationTryout(
    @Serializable(with = InstantSerializer::class) val at: Instant,
    val place: String = "",
    val notes: String? = null,
)

/** A row of `GET /accounts/{accountId}/applications`: no health data, no tryout, no phone. Course and kurum names are the ones at the time of applying. */
@Serializable
public data class ApplicationSummary(
    val id: String,
    val version: Int = 0,
    val status: ApplicationStatus = ApplicationStatus.UNKNOWN,
    val courseId: String? = null,
    val courseType: CourseType? = null,
    val courseName: String = "",
    val providerName: String = "",
    val applicantFirstName: String = "",
    val applicantLastName: String = "",
    val applicantAge: Int = 0,
    val applicantGrade: Int? = null,
    val relationship: ApplicationRelationship = ApplicationRelationship.UNKNOWN,
    @Serializable(with = InstantSerializer::class) val submittedAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val updatedAt: Instant? = null,
    val conversationId: String? = null,
) {
    override fun toString(): String = "ApplicationSummary(id=$id, status=$status)"
}

/** The applicant as the API stores it, with the age on the day of applying. */
@Serializable
public data class ApplicantAnswer(
    val firstName: String = "",
    val lastName: String = "",
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate? = null,
    val age: Int = 0,
    val gender: ApplicantGender? = null,
    val phone: String? = null,
    val grade: Int? = null,
) {
    override fun toString(): String = "ApplicantAnswer()"
}

/** `ApplicationResponse`: every answer as it was sent (the applicant's own view). */
@Serializable
public data class ApplicationDetail(
    val id: String,
    val conversationId: String? = null,
    val version: Int = 0,
    val status: ApplicationStatus = ApplicationStatus.UNKNOWN,
    val courseId: String? = null,
    val courseType: CourseType? = null,
    val courseName: String = "",
    val providerId: String? = null,
    val providerName: String = "",
    val applicant: ApplicantAnswer = ApplicantAnswer(),
    val relationship: ApplicationRelationship = ApplicationRelationship.UNKNOWN,
    val guardian: GuardianBlock? = null,
    val notes: String? = null,
    val healthWarningsAcknowledged: Boolean = false,
    val health: HealthBlock? = null,
    val tryout: ApplicationTryout? = null,
    val rejectionReason: RejectionReason? = null,
    val rejectionNote: String? = null,
    val removalNote: String? = null,
    @Serializable(with = InstantSerializer::class) val submittedAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val updatedAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val acceptedAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val finalStatusAt: Instant? = null,
    /** Every status the application went through with its time, newest first (API doc 19 `history`, 2026-12-23); empty from an older API. */
    val history: List<ApplicationStep> = emptyList(),
) {
    override fun toString(): String = "ApplicationDetail(id=$id, status=$status)"
}

/** One step of an application: the status it moved to and when. */
@Serializable
public data class ApplicationStep(
    val status: ApplicationStatus,
    @Serializable(with = InstantSerializer::class) val at: Instant,
)
