package com.kursbul.app.feature.panel

import com.kursbul.app.R
import com.kursbul.app.feature.panel.applications.MessageApplicantViewModel
import com.kursbul.app.feature.panel.dues.CourseDuesViewModel
import com.kursbul.app.feature.panel.dues.DuesNotice
import com.kursbul.app.feature.panel.dues.SeveralProblem
import com.kursbul.app.feature.panel.equipment.EquipmentItemViewModel
import com.kursbul.app.feature.panel.equipment.EquipmentLoansViewModel
import com.kursbul.app.feature.panel.students.StudentViewModel
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.DuesBulkRequest
import com.kursbul.core.api.DuesBulkResult
import com.kursbul.core.api.DuesCourseView
import com.kursbul.core.api.DuesMultiPeriodRequest
import com.kursbul.core.api.DuesNotRecorded
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.DuesRecordRequest
import com.kursbul.core.api.DuesStaff
import com.kursbul.core.api.Enrolment
import com.kursbul.core.api.EquipmentAdmin
import com.kursbul.core.api.EquipmentAdjust
import com.kursbul.core.api.EquipmentItem
import com.kursbul.core.api.EquipmentLoan
import com.kursbul.core.api.EquipmentLoanFilter
import com.kursbul.core.api.EquipmentLoanSort
import com.kursbul.core.api.EquipmentLoanStatus
import com.kursbul.core.api.EquipmentPage
import com.kursbul.core.api.EquipmentReturn
import com.kursbul.core.api.EquipmentStockResult
import com.kursbul.core.api.ProviderApplications
import com.kursbul.core.api.Providers
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.api.StudentDetail
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.Conversation
import com.kursbul.core.panel.DuesRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Proxy

/** An API of which only the overridden calls are used; any other one fails, which the view models handle as a load error. */
private inline fun <reified T : Any> unused(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ -> throw IllegalStateException("unused ${m.name}") } as T

/** The kurum pages brought in line with the web (docs/comparison-investigation-kurum.md): what is sent and what is refused. */
class PanelRowsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class FakeDues(private val view: DuesCourseView) : DuesStaff by unused() {
        val records = mutableListOf<DuesRecordRequest>()
        val bulks = mutableListOf<DuesBulkRequest>()
        val several = mutableListOf<DuesMultiPeriodRequest>()
        var failOn: String? = null
        var asked: Pair<String?, String?>? = null
        override suspend fun course(providerId: String, courseId: String, period: String?, periodEnd: String?): DuesCourseView = view.also { asked = period to periodEnd }
        override suspend fun get(providerId: String, courseId: String, duesId: String): DuesRecord = DuesRecord(duesId)
        override suspend fun record(providerId: String, courseId: String, body: DuesRecordRequest): DuesRecord = DuesRecord("r").also { records += body }
        override suspend fun bulk(providerId: String, courseId: String, body: DuesBulkRequest): DuesBulkResult {
            if (body.period == failOn) throw ApiError(500, "X")
            bulks += body
            return DuesBulkResult(body.studentIds.map { DuesRecord(it) })
        }
        override suspend fun multiPeriod(providerId: String, courseId: String, body: DuesMultiPeriodRequest): List<DuesRecord> {
            several += body
            return body.periods.map { DuesRecord(it) }
        }
    }

    private val ali = DuesNotRecorded("s1", "Ali", periodStart = "2026-03-01")
    private val ece = DuesNotRecorded("s2", "Ece", periodStart = "2026-09-01")
    private val can = DuesNotRecorded("s3", "Can", periodStart = "2026-03-01")

    private fun yearly(api: FakeDues) = CourseDuesViewModel("p", "c", api, BillingPeriod.YEARLY, 1200.0, canWrite = true)

    @Test
    fun aYearlyRecordCarriesTheStudentsOwnPeriod() {
        val api = FakeDues(DuesCourseView(notRecorded = listOf(ali)))
        val vm = yearly(api)
        vm.startQuick(ali)
        vm.saveQuick()
        assertEquals("2026-03-01", api.records.single().period)
        assertEquals(1200.0, api.records.single().amount)
        assertEquals(DuesNotice.RECORDED, vm.state.value.notice)
    }

    @Test
    fun aBulkRecordGoesInGroupsOfTheSamePeriod() {
        val api = FakeDues(DuesCourseView(notRecorded = listOf(ali, ece, can)))
        val vm = yearly(api)
        vm.selectAll(true)
        vm.saveBulk()
        assertEquals(mapOf("2026-03-01" to listOf("s1", "s3"), "2026-09-01" to listOf("s2")), api.bulks.associate { it.period to it.studentIds })
        assertEquals(3, vm.state.value.bulkCount)
    }

    @Test
    fun aBulkThatStopsHalfwaySaysWhatWasSaved() {
        val api = FakeDues(DuesCourseView(notRecorded = listOf(ali, ece, can))).apply { failOn = "2026-09-01" }
        val vm = yearly(api)
        vm.selectAll(true)
        vm.saveBulk()
        assertEquals(2, vm.state.value.bulkCount)
        assertEquals(DuesNotice.BULK_DONE, vm.state.value.notice)
        assertNotNull(vm.state.value.error)
    }

    @Test
    fun aBulkWithAWrongDaySaysWhy() {
        val api = FakeDues(DuesCourseView(notRecorded = listOf(ali)))
        val vm = yearly(api)
        vm.selectAll(true)
        vm.editBulkPaidOn(DuesRules.today().plusDays(1).toString())
        vm.saveBulk()
        assertEquals(DuesRules.PaidOnProblem.FUTURE, vm.state.value.bulkPaidOnProblem)
        assertTrue(api.bulks.isEmpty())
    }

    @Test
    fun severalPeriodsNeedOneAndAreSentTogether() {
        val api = FakeDues(DuesCourseView(notRecorded = listOf(DuesNotRecorded("s1", "Ali"))))
        val vm = CourseDuesViewModel("p", "c", api, BillingPeriod.MONTHLY, 500.0, canWrite = true)
        vm.startSeveral(DuesNotRecorded("s1", "Ali"))
        vm.saveSeveral()
        assertEquals(SeveralProblem.NEED_ONE, vm.state.value.several?.problem)
        assertTrue(api.several.isEmpty())
        vm.editSeveral { it.copy(count = "3") }
        vm.addRun()
        val first = DuesRules.today().withDayOfMonth(1)
        val months = listOf(first, first.plusMonths(1), first.plusMonths(2)).map { it.toString() }
        assertEquals(months, vm.state.value.several?.periods)
        vm.saveSeveral()
        assertEquals(months, api.several.single().periods)
        assertNull(vm.state.value.several)
        assertEquals(DuesNotice.SEVERAL_DONE, vm.state.value.notice)
    }

    @Test
    fun aRowOfTheStudentPageOpensThatRecord() {
        val vm = CourseDuesViewModel("p", "c", FakeDues(DuesCourseView()), BillingPeriod.MONTHLY, null, canWrite = true, openRecord = "r9")
        assertEquals("r9", vm.state.value.open?.record?.id)
    }

    @Test
    fun aTermIsSentAsItsMonths() {
        val api = FakeDues(DuesCourseView(notRecorded = listOf(ali)))
        val vm = CourseDuesViewModel("p", "c", api, BillingPeriod.PER_TERM, 1200.0, canWrite = true)
        val start = checkNotNull(vm.state.value.period)
        val third = java.time.LocalDate.parse(start).plusMonths(2).toString()
        vm.pickTermEnd(third)
        val end = checkNotNull(DuesRules.endOfMonth(third))
        assertEquals(start to end, api.asked)
        vm.toggle("s1")
        vm.saveBulk()
        assertEquals(end, api.bulks.single().periodEnd)
    }

    @Test
    fun lateLoansAreOpenOnesAndClearingKeepsTheOrder() {
        val asked = mutableListOf<EquipmentLoanFilter>()
        val api = object : EquipmentAdmin by unused() {
            override suspend fun choices(providerId: String): List<EquipmentItem> = emptyList()
            override suspend fun allLoans(providerId: String, filter: EquipmentLoanFilter, page: Int): EquipmentPage<EquipmentLoan> = EquipmentPage<EquipmentLoan>().also { asked += filter }
        }
        val vm = EquipmentLoansViewModel("p", api)
        assertEquals(EquipmentLoanStatus.OPEN, asked.last().status)
        vm.sort(EquipmentLoanSort.STUDENT_ASC)
        vm.status(EquipmentLoanStatus.LATE)
        assertTrue(asked.last().narrowed)
        vm.clear()
        assertEquals(EquipmentLoanFilter(sort = EquipmentLoanSort.STUDENT_ASC), asked.last())
    }

    private class FakeEquipment : EquipmentAdmin by unused() {
        val returned = mutableListOf<EquipmentReturn>()
        val adjusted = mutableListOf<EquipmentAdjust>()
        override suspend fun get(providerId: String, itemId: String): EquipmentItem = EquipmentItem(itemId, "Forma", totalQuantity = 10, availableQuantity = 8, outQuantity = 2)
        override suspend fun openLoans(providerId: String, itemId: String, size: Int): EquipmentPage<EquipmentLoan> = EquipmentPage()
        override suspend fun returnLoan(providerId: String, itemId: String, loanId: String, body: EquipmentReturn) { returned += body }
        override suspend fun adjust(providerId: String, itemId: String, body: EquipmentAdjust): EquipmentStockResult {
            adjusted += body
            throw ApiError(500, "X")
        }
    }

    @Test
    fun givingAndTakingBackHaveNoAnswerBeforehand() {
        val api = FakeEquipment()
        val vm = EquipmentItemViewModel("p", "i", api, unused(), unused())
        vm.openGive(true)
        assertNull(vm.state.value.giving?.returnable)
        vm.confirmGive()
        assertTrue(vm.state.value.errors.isNotEmpty())
        vm.openGive(false)

        vm.openReturn(EquipmentLoan("l1", quantity = 2, outstandingQuantity = 2))
        vm.confirmReturn()
        assertTrue(vm.state.value.errors.containsValue(R.string.peq_condition_required))
        assertTrue(api.returned.isEmpty())
        vm.condition("GOOD")
        vm.confirmReturn()
        assertEquals("GOOD", api.returned.single().condition)
    }

    @Test
    fun aStockCorrectionNeedsAReason() {
        val api = FakeEquipment()
        val vm = EquipmentItemViewModel("p", "i", api, unused(), unused())
        vm.openDialog(com.kursbul.app.feature.panel.equipment.StockDialog.ADJUST)
        assertNull(vm.state.value.reason)
        vm.amount("1")
        vm.confirmDialog()
        assertTrue(vm.state.value.errors.isNotEmpty())
        assertTrue(api.adjusted.isEmpty())
    }

    private class FakeStudents : StudentAdmin by unused() {
        val ended = mutableListOf<String?>()
        var refuse: String? = null
        val enrolment = Enrolment("e1", "c1", "Yüzme", startDate = "2026-01-10", open = true)
        override suspend fun get(providerId: String, studentId: String): StudentDetail = StudentDetail(studentId, enrolments = listOf(enrolment))
        override suspend fun endEnrolment(providerId: String, studentId: String, enrolmentId: String, endDate: String?): Enrolment {
            refuse?.let { throw ApiError(400, it) }
            ended += endDate
            return enrolment
        }
    }

    @Test
    fun anEndDateIsCheckedInTheWindow() {
        val api = FakeStudents()
        val vm = StudentViewModel("p", "s", api, unused<Providers>())
        for (wrong in listOf(DuesRules.today().plusDays(1).toString(), "2026-01-09")) {
            vm.askEnd(api.enrolment)
            vm.endDate(wrong)
            vm.confirmEnd()
            assertEquals(R.string.pstu_err_end, vm.state.value.endError)
            assertNotNull(vm.state.value.ending)
        }
        assertTrue(api.ended.isEmpty())
        api.refuse = "INVALID_END_DATE"
        vm.endDate("2026-01-11")
        vm.confirmEnd()
        assertNotNull(vm.state.value.endError)
        assertNotNull(vm.state.value.ending)
        api.refuse = null
        vm.confirmEnd()
        assertEquals(listOf<String?>("2026-01-11"), api.ended)
        assertNull(vm.state.value.ending)
    }

    private class FakeApplications : ProviderApplications by unused() {
        val sent = mutableListOf<String>()
        var refuse: String? = null
        override suspend fun message(providerId: String, applicationId: String, body: String): Conversation {
            refuse?.let { throw ApiError(409, it) }
            sent += body
            return Conversation("cv1")
        }
    }

    @Test
    fun aMessageToAnApplicantOpensItsConversation() {
        val api = FakeApplications()
        val vm = MessageApplicantViewModel("p", "a", api)
        var opened: String? = null
        vm.edit("  ")
        vm.send { opened = it }
        assertNotNull(vm.state.value.error)
        assertTrue(api.sent.isEmpty())
        vm.edit(" Merhaba ")
        api.refuse = "APPLICATION_NOT_ACTIVE"
        vm.send { opened = it }
        assertNotNull(vm.state.value.error)
        assertNull(opened)
        api.refuse = null
        vm.send { opened = it }
        assertEquals(listOf("Merhaba"), api.sent)
        assertEquals("cv1", opened)
        assertEquals("", vm.state.value.body)
    }
}
