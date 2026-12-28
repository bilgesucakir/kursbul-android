package com.kursbul.app.feature.panel

import com.kursbul.app.R
import com.kursbul.app.feature.panel.applications.MessageApplicantViewModel
import com.kursbul.app.feature.panel.dues.CourseDuesViewModel
import com.kursbul.app.feature.panel.dues.DuesNotice
import com.kursbul.app.feature.panel.duespage.DuesPageViewModel
import com.kursbul.app.feature.panel.equipment.EquipmentItemViewModel
import com.kursbul.app.feature.panel.equipment.EquipmentLoansViewModel
import com.kursbul.app.feature.panel.students.StudentViewModel
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.DuesMultiPeriodRequest
import com.kursbul.core.api.DuesOverview
import com.kursbul.core.api.DuesRecord
import com.kursbul.core.api.DuesRecordPage
import com.kursbul.core.api.DuesRecordRequest
import com.kursbul.core.api.DuesRecordSort
import com.kursbul.core.api.DuesStaff
import com.kursbul.core.api.DuesStatusPage
import com.kursbul.core.api.DuesStatusSort
import com.kursbul.core.api.DuesStudent
import com.kursbul.core.api.DuesStudentPeriod
import com.kursbul.core.api.DuesStudentsView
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
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Proxy

/** An API of which only the overridden calls are used; any other one fails, which the view models handle as a load error. */
internal inline fun <reified T : Any> unused(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ -> throw IllegalStateException("unused ${m.name}") } as T

/** The kurum pages brought in line with the web (docs/comparison-investigation-kurum.md): what is sent and what is refused. */
class PanelRowsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class FakeDues(private val view: DuesStudentsView) : DuesStaff by unused() {
        val records = mutableListOf<DuesRecordRequest>()
        val sent = mutableListOf<DuesMultiPeriodRequest>()
        var refuse: Pair<String, Int>? = null
        var asked: Pair<String?, String?>? = null
        override suspend fun students(providerId: String, courseId: String, period: String?, periodEnd: String?): DuesStudentsView = view.also { asked = period to periodEnd }
        override suspend fun get(providerId: String, courseId: String, duesId: String): DuesRecord = DuesRecord(duesId)
        override suspend fun record(providerId: String, courseId: String, body: DuesRecordRequest): DuesRecord = DuesRecord("r").also { records += body }
        override suspend fun multiPeriod(providerId: String, courseId: String, body: DuesMultiPeriodRequest): List<DuesRecord> {
            refuse?.let { (id, status) -> if (id == body.studentId) throw ApiError(status, "DUES_ALREADY_RECORDED") }
            sent += body
            return body.periods.map { DuesRecord(it) }
        }
    }

    private val month = DuesRules.today().withDayOfMonth(1)
    private fun student(id: String, vararg starts: LocalDate) =
        DuesStudent(id, id, amount = 500.0, periods = starts.map { DuesStudentPeriod(it.toString(), it.plusMonths(1).minusDays(1).toString()) })
    private fun dues(api: FakeDues, billing: BillingPeriod = BillingPeriod.MONTHLY) = CourseDuesViewModel("p", "c", api, billing, canWrite = true)

    @Test
    fun oneSaveSendsEachStudentWithTheirOwnPeriods() {
        val ali = student("ali", month.minusMonths(1), month)
        val ece = student("ece", month)
        val api = FakeDues(DuesStudentsView(students = listOf(ali, ece)))
        val vm = dues(api)
        vm.toggle(ali, month.toString())
        vm.toggle(ali, month.minusMonths(1).toString())
        vm.toggle(ece, month.toString())
        vm.editDraft("ece") { it.copy(amount = "450", note = " elden ") }
        assertEquals(1450.0, vm.state.value.draftTotal, 0.0)
        vm.save()
        assertEquals(listOf(month.minusMonths(1).toString(), month.toString()), api.sent[0].periods)
        // The student's own price is left to the API
        assertNull(api.sent[0].amount)
        assertEquals(450.0, api.sent[1].amount)
        assertEquals("elden", api.sent[1].note)
        val s = vm.state.value
        assertEquals(Triple(DuesNotice.SAVED, 2, 3), Triple(s.notice, s.savedStudents, s.savedPeriods))
        assertTrue(s.drafts.isEmpty())
    }

    @Test
    fun aRefusedStudentStaysTickedWithTheReasonAndTheOthersAreSaved() {
        val all = listOf(student("ali", month), student("ece", month))
        val api = FakeDues(DuesStudentsView(students = all)).apply { refuse = "ali" to 409 }
        val vm = dues(api)
        vm.selectAll(true)
        vm.save()
        assertEquals("ece", api.sent.single().studentId)
        assertEquals(1, vm.state.value.refused)
        assertNotNull(vm.state.value.drafts.getValue("ali").error)
    }

    @Test
    fun aServerErrorStopsTheSaveAndKeepsWhatIsLeft() {
        val all = listOf(student("ali", month), student("ece", month))
        val api = FakeDues(DuesStudentsView(students = all)).apply { refuse = "ali" to 500 }
        val vm = dues(api)
        vm.selectAll(true)
        vm.save()
        assertTrue(api.sent.isEmpty())
        assertEquals(setOf("ali", "ece"), vm.state.value.drafts.keys)
        assertNotNull(vm.state.value.error)
    }

    @Test
    fun aWrongDayIsSaidUnderItsStudentAndNothingIsSent() {
        val ali = student("ali", month)
        val api = FakeDues(DuesStudentsView(students = listOf(ali)))
        val vm = dues(api)
        vm.toggle(ali, month.toString())
        vm.editDraft("ali") { it.copy(paidOn = DuesRules.today().plusDays(1).toString()) }
        vm.save()
        assertEquals(DuesRules.PaidOnProblem.FUTURE, vm.state.value.drafts.getValue("ali").fields.paidOnProblem)
        assertTrue(vm.state.value.fixFirst)
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun aOneTimePriceIsSentWithoutAPeriod() {
        val ali = DuesStudent("ali", "Ali", amount = 900.0, periods = listOf(DuesStudentPeriod()))
        val api = FakeDues(DuesStudentsView(students = listOf(ali)))
        val vm = dues(api, BillingPeriod.ONE_TIME)
        vm.toggle(ali, "once")
        vm.save()
        assertEquals("ali", api.records.single().studentId)
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun aRowOfTheStudentPageOpensThatPayment() {
        val vm = CourseDuesViewModel("p", "c", FakeDues(DuesStudentsView()), BillingPeriod.MONTHLY, canWrite = true, openRecord = "r9")
        assertEquals("r9", vm.state.value.open?.record?.id)
    }

    @Test
    fun aTermIsSentAsItsMonths() {
        val ali = student("ali", month)
        val api = FakeDues(DuesStudentsView(students = listOf(ali)))
        val vm = dues(api, BillingPeriod.PER_TERM)
        val start = checkNotNull(vm.state.value.period)
        val third = LocalDate.parse(start).plusMonths(2).toString()
        vm.pickTermEnd(third)
        val end = checkNotNull(DuesRules.endOfMonth(third))
        assertEquals(start to end, api.asked)
        vm.toggle(ali, start)
        vm.save()
        assertEquals(listOf(end), api.sent.single().periodEnds)
    }

    @Test
    fun theOtherAidatListKeepsTheCourseAndTheNameOnly() {
        var records: List<Any?> = emptyList()
        val api = object : DuesOverview by unused() {
            override suspend fun unpaid(providerId: String, courseId: String?, q: String, sort: DuesStatusSort, page: Int, size: Int) = DuesStatusPage(overdueStudentCount = 4, overdueAmount = 80.0)
            override suspend fun records(providerId: String, courseId: String?, q: String, from: String, to: String, sort: DuesRecordSort, page: Int, size: Int) =
                DuesRecordPage(totalElements = 2, totalAmount = 30.0).also { records = listOf(courseId, q, from, to, sort) }
        }
        val vm = DuesPageViewModel("p", api, unused<Providers>())
        assertEquals(4L to 80.0, vm.state.value.let { it.count to it.sum })
        vm.show(payments = true)
        vm.course("c1")
        vm.typing(" ali ")
        vm.search()
        vm.dates("2026-01-01", "2026-02-01")
        vm.sortPayments(DuesRecordSort.AMOUNT_ASC)
        assertEquals(listOf("c1", "ali", "2026-01-01", "2026-02-01", DuesRecordSort.AMOUNT_ASC), records)
        assertEquals(2L to 30.0, vm.state.value.let { it.count to it.sum })
        vm.show(payments = false)
        vm.show(payments = true)
        assertEquals(listOf("c1", "ali", "", "", DuesRecordSort.PAID_ON_DESC), records)
    }

    @Test
    fun lateLoansAreOpenOnesAndClearingKeepsTheOrder() {
        val asked = mutableListOf<EquipmentLoanFilter>()
        val api = object : EquipmentAdmin by unused() {
            override suspend fun choices(providerId: String): List<EquipmentItem> = emptyList()
            override suspend fun allLoans(providerId: String, filter: EquipmentLoanFilter, page: Int): EquipmentPage<EquipmentLoan> = EquipmentPage<EquipmentLoan>().also { asked += filter }
        }
        val vm = EquipmentLoansViewModel("p", api)
        // Nothing with the students now: one more question finds that nothing was ever given, so the page shows no tools
        assertEquals(listOf(EquipmentLoanStatus.OPEN, EquipmentLoanStatus.ALL), asked.map { it.status })
        assertTrue(vm.state.value.none)
        vm.sort(EquipmentLoanSort.STUDENT_ASC)
        vm.status(EquipmentLoanStatus.LATE)
        assertTrue(asked.last().narrowed)
        assertFalse("a filter that finds nothing keeps the tools", vm.state.value.none)
        asked.clear()
        vm.clear()
        assertEquals(EquipmentLoanFilter(sort = EquipmentLoanSort.STUDENT_ASC), asked.first())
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
