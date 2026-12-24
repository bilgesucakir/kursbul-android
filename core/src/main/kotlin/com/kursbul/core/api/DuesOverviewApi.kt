package com.kursbul.core.api

import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.Page
import kotlinx.serialization.Serializable

/** One student in one course with aidat: up to which day the records run, and whether this period has none ("Gecikti"). */
@Serializable
public data class DuesStatusRow(
    val courseId: String,
    val courseName: String = "",
    val billingPeriod: BillingPeriod? = null,
    val studentId: String,
    val firstName: String = "",
    val lastName: String = "",
    val currentPeriodStart: String? = null,
    val paidUntil: String? = null,
    val lastPaidOn: String? = null,
    val overdue: Boolean? = null,
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

@Serializable
public data class DuesTotalsRow(val billingPeriod: BillingPeriod? = null, val periodStart: String? = null, val count: Int = 0, val total: Double = 0.0)

@Serializable
public data class DuesTotalsCourse(val courseId: String, val courseName: String = "", val count: Int = 0, val total: Double = 0.0)

@Serializable
public data class DuesTotals(
    val from: String = "",
    val to: String = "",
    val currency: String = "TRY",
    val rows: List<DuesTotalsRow> = emptyList(),
    val totalCount: Int = 0,
    val totalAmount: Double = 0.0,
    val courses: List<DuesTotalsCourse> = emptyList(),
)

/** Kurum › Aidat (API doc 33 sections 8 and 9): reads only, open on every plan. */
public interface DuesOverview {
    public suspend fun status(providerId: String, courseId: String?, overdueOnly: Boolean, page: Int, size: Int = StudentAdmin.LIST_SIZE): Page<DuesStatusRow>
    /** Empty [from] / [to] mean 1 January of this year up to today. */
    public suspend fun totals(providerId: String, from: String?, to: String?, courseId: String?): DuesTotals
}

public class DuesOverviewApi(private val api: ApiClient) : DuesOverview {
    override suspend fun status(providerId: String, courseId: String?, overdueOnly: Boolean, page: Int, size: Int): Page<DuesStatusRow> =
        api.get(
            listOf("providers", providerId, "dues", "status"),
            listOfNotNull(courseId?.let { "courseId" to it }, ("overdueOnly" to "true").takeIf { overdueOnly }) + listOf("page" to page.toString(), "size" to size.toString()),
        )

    override suspend fun totals(providerId: String, from: String?, to: String?, courseId: String?): DuesTotals =
        api.get(listOf("providers", providerId, "dues", "totals"), listOfNotNull(from?.let { "from" to it }, to?.let { "to" to it }, courseId?.let { "courseId" to it }))
}
