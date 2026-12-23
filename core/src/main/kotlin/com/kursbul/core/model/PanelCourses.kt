package com.kursbul.core.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

// The kurum's own courses (API doc 16, web api/courses.ts): every status, every field, for the Kurslar pages of the panel.

/** The course statuses the panel filters by (web `CourseStatus`). */
public enum class CourseStatus { DRAFT, PUBLISHED, ARCHIVED }

/** The list order (web `CourseSort`): the API's `sort` values. */
public enum class CourseSort { NEWEST, OLDEST, NAME_ASC, NAME_DESC }

/** `GET /providers/{id}/courses/counts`: every status is present (0 when none), [total] is their sum. */
@Serializable
public data class CourseCounts(val total: Int = 0, val byStatus: Map<String, Int> = emptyMap()) {
    public fun of(status: CourseStatus?): Int = if (status == null) total else byStatus[status.name] ?: 0
}

/** `CourseResponse` (web `Course`): one course of the kurum with all its fields. Dates are calendar dates, never instants. */
@Serializable
public data class ProviderCourse(
    val id: String,
    val version: Int = 0,
    val providerId: String = "",
    val status: String = "",
    val type: CourseType = CourseType.UNKNOWN,
    val lessonFormat: LessonFormat = LessonFormat.UNKNOWN,
    val name: String = "",
    val description: String? = null,
    val branch: NamedRef? = null,
    val customBranchName: String? = null,
    val subBranches: List<NamedRef> = emptyList(),
    val para: Boolean = false,
    val locationMode: LocationMode = LocationMode.UNKNOWN,
    val locationId: String? = null,
    val gender: CourseGender = CourseGender.ALL,
    val ageMin: Int? = null,
    val ageMax: Int? = null,
    val gradeMin: Int? = null,
    val gradeMax: Int? = null,
    val allGradeLevels: Boolean = false,
    val level: CourseLevel? = null,
    val tryoutRequired: Boolean = false,
    val freeTrial: Boolean = false,
    val disabilityApproach: CourseDisabilityApproach = CourseDisabilityApproach.STANDARD,
    val disabilityTypes: List<DisabilityType> = emptyList(),
    val disabilityOtherText: String? = null,
    val adaptationsText: String? = null,
    val companionAllowed: Boolean? = null,
    val healthWarnings: String? = null,
    val healthReportRequired: Boolean = false,
    val periodType: PeriodType = PeriodType.ALL_YEAR,
    @Serializable(with = LocalDateSerializer::class) val startDate: LocalDate? = null,
    @Serializable(with = LocalDateSerializer::class) val endDate: LocalDate? = null,
    val scheduleSlots: List<ScheduleSlot> = emptyList(),
    val free: Boolean = false,
    val priceAmount: Double? = null,
    val currency: String? = null,
    val billingPeriod: BillingPeriod? = null,
    val priceNotes: String? = null,
    val discountType: DiscountType? = null,
    val discountValue: Double? = null,
    @Serializable(with = LocalDateSerializer::class) val discountEndsAt: LocalDate? = null,
    val discountedPriceAmount: Double? = null,
    val hasActiveDiscount: Boolean = false,
    val equipmentNeeded: Boolean = false,
    val equipmentProvided: Boolean = false,
    val equipmentBuy: Boolean = false,
    val equipmentRent: Boolean = false,
    val equipmentDescription: String? = null,
    val equipmentCostNote: String? = null,
    val hasOtherFees: Boolean = false,
    val otherFees: List<String> = emptyList(),
    val capacity: Int? = null,
    val acceptingApplications: Boolean = false,
    val instructorCount: Int? = null,
    val instructorNames: String? = null,
    val onAdminHold: Boolean = false,
    val adminHoldNote: String? = null,
    @Serializable(with = InstantSerializer::class) val updatedAt: Instant? = null,
) {
    val courseStatus: CourseStatus? get() = CourseStatus.entries.firstOrNull { it.name == status }
}

/** `PUT .../accepting-applications`. */
@Serializable
public data class AcceptingRequest(val accepting: Boolean, val version: Int)
