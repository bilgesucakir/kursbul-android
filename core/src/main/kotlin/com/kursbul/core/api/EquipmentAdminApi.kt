package com.kursbul.core.api

import kotlinx.serialization.Serializable

@Serializable
public data class EquipmentItem(
    val id: String,
    val name: String = "",
    val note: String? = null,
    val totalQuantity: Int = 0,
    val outQuantity: Int = 0,
    val availableQuantity: Int = 0,
    val version: Int = 0,
)

@Serializable
public data class EquipmentLoan(
    val id: String,
    val itemId: String = "",
    val itemName: String = "",
    val studentId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val quantity: Int = 0,
    val returnable: Boolean = true,
    val status: String = "OPEN",
    val givenOn: String = "",
    val expectedBackOn: String? = null,
    val outstandingQuantity: Int = 0,
    val overdue: Boolean = false,
    val returnedOn: String? = null,
    val note: String? = null,
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** The equipment pages are 0-based; totalPages may be missing, so [totalElements] and [size] say whether more follow. */
@Serializable
public data class EquipmentPage<T>(val items: List<T> = emptyList(), val page: Int = 0, val size: Int = 0, val totalElements: Long = 0, val totalPages: Int? = null) {
    val pages: Int get() = totalPages ?: if (size <= 0) 1 else ((totalElements + size - 1) / size).toInt()
}

@Serializable public data class EquipmentCreate(val name: String, val quantity: Int, val note: String? = null)
@Serializable public data class EquipmentUpdate(val version: Int, val name: String, val note: String? = null)
@Serializable public data class EquipmentIncrease(val quantity: Int, val note: String? = null)
/** [reason] LOST, DAMAGED (delta below 0) or COUNT_CORRECTION (any delta but 0). */
@Serializable public data class EquipmentAdjust(val delta: Int, val reason: String, val note: String? = null)
@Serializable public data class EquipmentGiveStudent(val studentId: String, val quantity: Int)
@Serializable public data class EquipmentGive(
    val returnable: Boolean,
    val givenOn: String? = null,
    val expectedBackOn: String? = null,
    val note: String? = null,
    val students: List<EquipmentGiveStudent>,
)
@Serializable public data class EquipmentGiveCourse(
    val courseId: String,
    val quantity: Int,
    val returnable: Boolean,
    val givenOn: String? = null,
    val expectedBackOn: String? = null,
    val note: String? = null,
)
/** [condition] SAGLAM, HASARLI or KAYIP. */
@Serializable public data class EquipmentReturn(val quantity: Int, val condition: String, val returnedOn: String? = null)
@Serializable public data class EquipmentGiveResult(val item: EquipmentItem? = null)
@Serializable public data class EquipmentStockResult(val item: EquipmentItem? = null)

/** The orders of the item list, as the API names them. */
public enum class EquipmentSort { NAME_ASC, NAME_DESC, TOTAL_DESC, TOTAL_ASC }

/** Kurum › Malzeme (API doc 34). Reads are open; writes need EQUIPMENT (403 PLAN_FEATURE_NOT_INCLUDED). */
public interface EquipmentAdmin {
    public suspend fun list(providerId: String, q: String, page: Int, sort: EquipmentSort = EquipmentSort.NAME_ASC): EquipmentPage<EquipmentItem>
    public suspend fun create(providerId: String, body: EquipmentCreate): EquipmentItem
    public suspend fun get(providerId: String, itemId: String): EquipmentItem
    public suspend fun update(providerId: String, itemId: String, body: EquipmentUpdate): EquipmentItem
    public suspend fun remove(providerId: String, itemId: String)
    public suspend fun increase(providerId: String, itemId: String, body: EquipmentIncrease): EquipmentStockResult
    public suspend fun adjust(providerId: String, itemId: String, body: EquipmentAdjust): EquipmentStockResult
    public suspend fun give(providerId: String, itemId: String, body: EquipmentGive): EquipmentGiveResult
    public suspend fun giveCourse(providerId: String, itemId: String, body: EquipmentGiveCourse): EquipmentGiveResult
    public suspend fun returnLoan(providerId: String, itemId: String, loanId: String, body: EquipmentReturn)
    public suspend fun openLoans(providerId: String, itemId: String, size: Int = 100): EquipmentPage<EquipmentLoan>
    /** Loans and adjustments, newest first. */
    public suspend fun history(providerId: String, itemId: String, page: Int): EquipmentPage<EquipmentHistoryEntry>
    public suspend fun overdue(providerId: String, page: Int): EquipmentPage<EquipmentLoan>
    /** Who holds what in the whole kurum. */
    public suspend fun allLoans(providerId: String, filter: EquipmentLoanFilter, page: Int): EquipmentPage<EquipmentLoan>
    /** The items by name, for the filter of the loans. */
    public suspend fun choices(providerId: String): List<EquipmentItem>
}

public enum class EquipmentLoanStatus { OPEN, LATE, CLOSED, ALL }
public enum class EquipmentLoanSort { GIVEN_DESC, GIVEN_ASC, EXPECTED_ASC, EXPECTED_DESC, ITEM_ASC, ITEM_DESC, STUDENT_ASC, STUDENT_DESC, QUANTITY_DESC, QUANTITY_ASC }

/** What "Verilenler" shows; it opens on what is with the students now. */
public data class EquipmentLoanFilter(
    val itemId: String? = null,
    val q: String = "",
    val status: EquipmentLoanStatus = EquipmentLoanStatus.OPEN,
    val sort: EquipmentLoanSort = EquipmentLoanSort.GIVEN_DESC,
) {
    /** The order is not a filter. */
    val narrowed: Boolean get() = itemId != null || q.isNotBlank() || status != EquipmentLoanStatus.OPEN
}

public class EquipmentAdminApi(private val api: ApiClient) : EquipmentAdmin {
    private fun base(providerId: String, vararg more: String) = listOf("providers", providerId, "equipment") + more
    private fun paging(page: Int, size: Int = StudentAdmin.LIST_SIZE) = listOf("page" to page.toString(), "size" to size.toString())

    override suspend fun list(providerId: String, q: String, page: Int, sort: EquipmentSort): EquipmentPage<EquipmentItem> =
        api.get(base(providerId), listOfNotNull(q.trim().takeIf { it.isNotEmpty() }?.let { "q" to it.take(100) }, "sort" to sort.name) + paging(page))
    override suspend fun create(providerId: String, body: EquipmentCreate): EquipmentItem = api.post(base(providerId), body)
    override suspend fun get(providerId: String, itemId: String): EquipmentItem = api.get(base(providerId, itemId))
    override suspend fun update(providerId: String, itemId: String, body: EquipmentUpdate): EquipmentItem = api.put(base(providerId, itemId), body)
    override suspend fun remove(providerId: String, itemId: String): Unit = api.delete(base(providerId, itemId))
    override suspend fun increase(providerId: String, itemId: String, body: EquipmentIncrease): EquipmentStockResult = api.post(base(providerId, itemId, "increase"), body)
    override suspend fun adjust(providerId: String, itemId: String, body: EquipmentAdjust): EquipmentStockResult = api.post(base(providerId, itemId, "adjustments"), body)
    override suspend fun give(providerId: String, itemId: String, body: EquipmentGive): EquipmentGiveResult = api.post(base(providerId, itemId, "loans"), body)
    override suspend fun giveCourse(providerId: String, itemId: String, body: EquipmentGiveCourse): EquipmentGiveResult = api.post(base(providerId, itemId, "loans", "course"), body)
    override suspend fun returnLoan(providerId: String, itemId: String, loanId: String, body: EquipmentReturn) {
        api.post<EquipmentReturn, EquipmentStockResult>(base(providerId, itemId, "loans", loanId, "return"), body)
    }
    override suspend fun openLoans(providerId: String, itemId: String, size: Int): EquipmentPage<EquipmentLoan> =
        api.get(base(providerId, itemId, "loans"), paging(0, size) + ("status" to "OPEN"))
    override suspend fun history(providerId: String, itemId: String, page: Int): EquipmentPage<EquipmentHistoryEntry> =
        api.get(base(providerId, itemId, "history"), paging(page))
    override suspend fun overdue(providerId: String, page: Int): EquipmentPage<EquipmentLoan> = api.get(base(providerId, "overdue"), paging(page))
    override suspend fun allLoans(providerId: String, filter: EquipmentLoanFilter, page: Int): EquipmentPage<EquipmentLoan> = api.get(
        base(providerId, "loans"),
        listOfNotNull(
            filter.itemId?.let { "itemId" to it },
            filter.q.trim().takeIf { it.isNotEmpty() }?.let { "q" to it.take(100) },
            // A late loan is an open one
            "status" to (if (filter.status == EquipmentLoanStatus.LATE) EquipmentLoanStatus.OPEN else filter.status).name,
            "overdueOnly" to (filter.status == EquipmentLoanStatus.LATE).toString(),
            "sort" to filter.sort.name,
        ) + paging(page),
    )
    override suspend fun choices(providerId: String): List<EquipmentItem> =
        api.get<EquipmentPage<EquipmentItem>>(base(providerId), listOf("sort" to "NAME_ASC") + paging(0, 200)).items
}
