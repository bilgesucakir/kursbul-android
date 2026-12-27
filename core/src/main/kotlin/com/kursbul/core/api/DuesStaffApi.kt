package com.kursbul.core.api

import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.DuesReminder
import com.kursbul.core.model.InstantSerializer
import java.time.Instant
import kotlinx.serialization.Serializable

/** `DuesRecordResponse`: Kursbul only records, nothing is a debt or a charge. Dates are "yyyy-MM-dd". */
@Serializable
public data class DuesRecord(
    val id: String,
    val courseId: String = "",
    val courseName: String = "",
    val studentId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val version: Int = 0,
    val billingPeriod: BillingPeriod? = null,
    val periodStart: String? = null,
    val periodEnd: String? = null,
    val periodLabel: String? = null,
    val amount: Double = 0.0,
    val prefillAmount: Double? = null,
    val differentAmountEntered: Boolean = false,
    val paidOn: String = "",
    val note: String? = null,
    /** RECORDED or CANCELLED. */
    val status: String = "",
    /** Paid after the last day; null when that day is not known. */
    val paidLate: Boolean? = null,
    val cancelReason: String? = null,
    val cancelledByName: String? = null,
    val recordedByName: String? = null,
    val updatedByName: String? = null,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val updatedAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val cancelledAt: Instant? = null,
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
    val cancelled: Boolean get() = status == "CANCELLED"
}

/** The payment of a period: enough to show and open it. */
@Serializable
public data class DuesPaid(val duesId: String, val amount: Double = 0.0, val paidOn: String = "", val periodLabel: String? = null)

/** One period of one student. A one-time price has a single one without days. [paid] is null while there is no payment. */
@Serializable
public data class DuesStudentPeriod(val start: String? = null, val end: String? = null, val paid: DuesPaid? = null)

@Serializable
public data class DuesStudent(
    val studentId: String,
    val firstName: String = "",
    val lastName: String = "",
    val passive: Boolean = false,
    /** What the student pays per period; [personalAmount] when it is their own price. */
    val amount: Double? = null,
    val personalAmount: Double? = null,
    /** The student's own periods, oldest first. */
    val periods: List<DuesStudentPeriod> = emptyList(),
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** When a one-time price is expected (Ödeme tarihleri). */
@Serializable
public data class DuesWindow(val enabled: Boolean = false, val startDate: String? = null, val endDate: String? = null)

@Serializable
public data class DuesWindowRequest(val startDate: String, val endDate: String)

/** What the payment entry shows (API doc 33 section 8c). */
@Serializable
public data class DuesStudentsView(
    val billingPeriod: BillingPeriod? = null,
    val today: String? = null,
    /** The course became free: only old payments, nothing can be entered. */
    val courseFree: Boolean = false,
    val reminder: DuesReminder? = null,
    val paymentWindow: DuesWindow? = null,
    val students: List<DuesStudent> = emptyList(),
)

/** The old payments of a course that became free. */
@Serializable
public data class DuesCourseView(val records: List<DuesRecord> = emptyList())

@Serializable
public data class DuesRecordRequest(
    val studentId: String,
    val amount: Double? = null,
    val paidOn: String? = null,
    val note: String? = null,
)

/** One student, up to 36 periods, one record for each; all or nothing. [periodEnds] are the last days of the terms, parallel to [periods] (PER_TERM only). */
@Serializable
public data class DuesMultiPeriodRequest(
    val studentId: String,
    val periods: List<String>,
    val periodEnds: List<String>? = null,
    val amount: Double? = null,
    val paidOn: String? = null,
    val note: String? = null,
)

@Serializable
public data class DuesCorrectRequest(val version: Int, val amount: Double, val paidOn: String, val note: String? = null)

@Serializable
public data class DuesCancelRequest(val version: Int, val reason: String)

@Serializable
public data class DuesReminderRequest(val startDay: Int, val endDay: Int)

/**
 * Course › Aidat on the kurum side (API doc 33). Reads are open on every plan; every write needs DUES
 * (403 PLAN_FEATURE_NOT_INCLUDED). A record is never deleted: it is corrected or cancelled with a reason.
 */
public interface DuesStaff {
    /** [period] (and [periodEnd] for a term) only for courses without a calendar: a term or a lesson. */
    public suspend fun students(providerId: String, courseId: String, period: String?, periodEnd: String?): DuesStudentsView
    public suspend fun course(providerId: String, courseId: String): DuesCourseView
    public suspend fun get(providerId: String, courseId: String, duesId: String): DuesRecord
    /** One payment of a one-time price; every other billing period uses [multiPeriod]. */
    public suspend fun record(providerId: String, courseId: String, body: DuesRecordRequest): DuesRecord
    public suspend fun multiPeriod(providerId: String, courseId: String, body: DuesMultiPeriodRequest): List<DuesRecord>
    public suspend fun correct(providerId: String, courseId: String, duesId: String, body: DuesCorrectRequest): DuesRecord
    public suspend fun cancel(providerId: String, courseId: String, duesId: String, body: DuesCancelRequest): DuesRecord
    public suspend fun saveReminder(providerId: String, courseId: String, body: DuesReminderRequest): DuesReminder
    public suspend fun removeReminder(providerId: String, courseId: String)
    public suspend fun saveWindow(providerId: String, courseId: String, body: DuesWindowRequest): DuesWindow
    public suspend fun removeWindow(providerId: String, courseId: String)
}

public class DuesStaffApi(private val api: ApiClient) : DuesStaff {
    private fun base(providerId: String, courseId: String, vararg more: String) = listOf("providers", providerId, "courses", courseId, "dues") + more

    override suspend fun course(providerId: String, courseId: String): DuesCourseView = api.get(base(providerId, courseId))

    override suspend fun students(providerId: String, courseId: String, period: String?, periodEnd: String?): DuesStudentsView =
        api.get(base(providerId, courseId, "students"), listOfNotNull(period?.let { "period" to it }, periodEnd?.let { "periodEnd" to it }))

    override suspend fun get(providerId: String, courseId: String, duesId: String): DuesRecord = api.get(base(providerId, courseId, duesId))

    override suspend fun record(providerId: String, courseId: String, body: DuesRecordRequest): DuesRecord = api.post(base(providerId, courseId), body)

    override suspend fun multiPeriod(providerId: String, courseId: String, body: DuesMultiPeriodRequest): List<DuesRecord> =
        api.post(base(providerId, courseId, "multi-period"), body)

    override suspend fun correct(providerId: String, courseId: String, duesId: String, body: DuesCorrectRequest): DuesRecord =
        api.put(base(providerId, courseId, duesId), body)

    override suspend fun cancel(providerId: String, courseId: String, duesId: String, body: DuesCancelRequest): DuesRecord =
        api.post(base(providerId, courseId, duesId, "cancel"), body)

    override suspend fun saveReminder(providerId: String, courseId: String, body: DuesReminderRequest): DuesReminder = api.put(base(providerId, courseId, "reminder"), body)

    override suspend fun removeReminder(providerId: String, courseId: String): Unit = api.delete(base(providerId, courseId, "reminder"))

    override suspend fun saveWindow(providerId: String, courseId: String, body: DuesWindowRequest): DuesWindow = api.put(base(providerId, courseId, "payment-window"), body)

    override suspend fun removeWindow(providerId: String, courseId: String): Unit = api.delete(base(providerId, courseId, "payment-window"))
}
