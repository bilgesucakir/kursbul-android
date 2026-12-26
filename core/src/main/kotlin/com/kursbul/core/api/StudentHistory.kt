package com.kursbul.core.api

import kotlinx.serialization.Serializable

/** One yoklama the student was marked in (API doc 32 section 1a). */
@Serializable
public data class StudentAttendanceItem(
    val sessionId: String,
    val courseId: String = "",
    val courseName: String = "",
    val heldDate: String = "",
    val heldTime: String = "",
    val present: Boolean = false,
    val note: String? = null,
)

/** [summary] counts every match, not only this page. */
@Serializable
public data class StudentAttendancePage(
    val summary: AttendanceCounts = AttendanceCounts(),
    val items: List<StudentAttendanceItem> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
)

/** What the student holds now and a page of the loans (API doc 34). */
@Serializable
public data class StudentEquipment(val heldNowQuantity: Int = 0, val loans: EquipmentPage<EquipmentLoan> = EquipmentPage())

/** One line of an item's history: a LOAN or an ADJUSTMENT; the fields of the other kind stay null (API doc 34 section 2). */
@Serializable
public data class EquipmentHistoryEntry(
    val type: String = "",
    val id: String,
    val at: String = "",
    val byName: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val quantity: Int? = null,
    val returnable: Boolean? = null,
    val givenOn: String? = null,
    val returnedQuantity: Int? = null,
    val lostQuantity: Int? = null,
    val damagedQuantity: Int? = null,
    val reason: String? = null,
    val delta: Int? = null,
    val totalAfter: Int? = null,
    val adjustedOn: String? = null,
) {
    val isAdjustment: Boolean get() = type == "ADJUSTMENT"
    val name: String get() = listOfNotNull(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
    /** The day it happened (yyyy-MM-dd). */
    val day: String get() = (if (isAdjustment) adjustedOn else givenOn) ?: at.take(10)
}
