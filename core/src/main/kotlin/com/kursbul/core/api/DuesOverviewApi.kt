package com.kursbul.core.api

import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.Page
import kotlinx.serialization.Serializable

/** One student in one course whose period of today, or a past lesson, has no payment (Aidat › Ödenmeyenler). Dates are "yyyy-MM-dd". */
@Serializable
public data class DuesStatusRow(
    val enrolmentId: String = "",
    val courseId: String,
    val courseName: String = "",
    val billingPeriod: BillingPeriod? = null,
    val studentId: String,
    val firstName: String = "",
    val lastName: String = "",
    val currentPeriodStart: String? = null,
    val currentPeriodEnd: String? = null,
    val lastPaidPeriodStart: String? = null,
    val paidUntil: String? = null,
    /** The price of one period. */
    val amount: Double? = null,
    /** Only for a course paid per lesson: how many past lessons are unpaid, and the day of the first. */
    val unpaidLessons: Int? = null,
    val unpaidSince: String? = null,
    /** Everything unpaid: [amount], for lessons times [unpaidLessons]. */
    val openAmount: Double? = null,
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** [overdueStudentCount] and [overdueAmount] are over every match, not only this page. */
@Serializable
public data class DuesStatusPage(
    val items: List<DuesStatusRow> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val overdueStudentCount: Int = 0,
    val overdueAmount: Double = 0.0,
) {
    public fun asPage(): Page<DuesStatusRow> = Page(items, page, size, totalElements, totalPages)
}

/** Aidat › Ödemeler; [totalAmount] is over every match. */
@Serializable
public data class DuesRecordPage(
    val items: List<DuesRecord> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val totalAmount: Double = 0.0,
) {
    public fun asPage(): Page<DuesRecord> = Page(items, page, size, totalElements, totalPages)
}

/** The names the API sorts by, the default first. */
public enum class DuesStatusSort { PAID_UNTIL_ASC, PAID_UNTIL_DESC, NAME_ASC, NAME_DESC, COURSE_ASC, COURSE_DESC, AMOUNT_ASC, AMOUNT_DESC }
public enum class DuesRecordSort { PAID_ON_DESC, PAID_ON_ASC, AMOUNT_ASC, AMOUNT_DESC, NAME_ASC, NAME_DESC }

/** Kurum › Aidat (API doc 33 sections 8, 8a and 8b): reads only, open on every plan. Blank filters are left out. */
public interface DuesOverview {
    /** The students with no payment for the period of today. */
    public suspend fun unpaid(providerId: String, courseId: String?, q: String, sort: DuesStatusSort, page: Int, size: Int = StudentAdmin.LIST_SIZE): DuesStatusPage

    /** Every payment, with the paid-on range [from]–[to]. */
    public suspend fun records(providerId: String, courseId: String?, q: String, from: String, to: String, sort: DuesRecordSort, page: Int, size: Int = StudentAdmin.LIST_SIZE): DuesRecordPage
}

public class DuesOverviewApi(private val api: ApiClient) : DuesOverview {
    override suspend fun unpaid(providerId: String, courseId: String?, q: String, sort: DuesStatusSort, page: Int, size: Int): DuesStatusPage =
        api.get(listOf("providers", providerId, "dues", "status"), common(courseId, q, sort.name, page, size) + ("overdueOnly" to "true"))

    override suspend fun records(providerId: String, courseId: String?, q: String, from: String, to: String, sort: DuesRecordSort, page: Int, size: Int): DuesRecordPage =
        api.get(
            listOf("providers", providerId, "dues", "records"),
            common(courseId, q, sort.name, page, size) + listOf("from" to from, "to" to to).filter { it.second.isNotBlank() },
        )

    private fun common(courseId: String?, q: String, sort: String, page: Int, size: Int) =
        listOfNotNull(courseId?.let { "courseId" to it }, q.takeIf { it.isNotBlank() }?.let { "q" to it }) +
            listOf("sort" to sort, "page" to page.toString(), "size" to size.toString())
}
