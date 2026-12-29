package com.kursbul.app.feature.panel.excel

import com.kursbul.app.R
import com.kursbul.app.feature.panel.applications.ApplicationsListState
import com.kursbul.app.feature.panel.attendance.CourseAttendanceState
import com.kursbul.app.feature.panel.equipment.EquipmentListState
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.api.ExcelFiles
import com.kursbul.core.api.FilePart
import com.kursbul.core.api.ImportCheck
import com.kursbul.core.api.ImportConfirm
import com.kursbul.core.api.ImportResult
import com.kursbul.core.api.ImportRow
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ExcelViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class FakeTarget : SaveTarget {
        var written: ByteArray? = null
        var discarded = false
        override suspend fun write(bytes: ByteArray) { written = bytes }
        override suspend fun discard() { discarded = true }
    }

    private class FakeExcel : ExcelFiles {
        var checks = 0
        var confirmFailure: Exception? = null
        val confirmed = mutableListOf<ImportConfirm>()
        override suspend fun attendance(providerId: String, courseId: String?, from: String, to: String?): ByteArray = error("unused")
        override suspend fun dues(providerId: String, courseId: String?, from: String, to: String?): ByteArray = error("unused")
        override suspend fun equipment(providerId: String): ByteArray = error("unused")
        override suspend fun applicants(providerId: String, courseId: String): ByteArray = error("unused")
        override suspend fun stats(providerId: String, from: String, to: String): ByteArray = error("unused")
        override suspend fun summary(providerId: String, from: String, to: String): ByteArray = error("unused")
        override suspend fun template(providerId: String, lang: String): ByteArray = byteArrayOf(9)
        override suspend fun check(providerId: String, file: FilePart, lang: String): ImportCheck {
            checks++
            return ImportCheck("t$checks", 2, listOf(ImportRow(2, "Top", 5, status = "NEW"), ImportRow(3, "Çanta", 1, status = "NEW")))
        }
        override suspend fun confirm(providerId: String, body: ImportConfirm, lang: String): ImportResult {
            confirmed += body
            confirmFailure?.let { throw it }
            return ImportResult(createdCount = 1, skippedCount = 1)
        }
    }

    private val excel = FakeExcel()
    private val import = ImportViewModel("p1", excel)

    @Test
    fun anExportNeedsTheTickAndAValidRange() {
        val vm = ExportViewModel(true) { byteArrayOf(1) }
        assertFalse(vm.ready())
        assertEquals(R.string.pxl_ack_required, vm.state.value.ackError)
        vm.acknowledge(true)
        vm.choose { it.copy(from = "2026-02-02", to = "2026-02-01") }
        assertFalse(vm.ready())
        assertEquals(R.string.pxl_to_before_from, vm.state.value.rangeError)
        vm.choose { it.copy(to = "2026-02-03") }
        assertTrue(vm.ready())
    }

    @Test
    fun aFileWithoutPersonsNeedsNoTick() {
        assertTrue(ExportViewModel(dated = true, needsTick = false) { byteArrayOf(1) }.ready())
    }

    @Test
    fun anExportIsWrittenToTheChosenPlace() {
        val vm = ExportViewModel(false) { byteArrayOf(1, 2) }
        val target = FakeTarget()
        vm.acknowledge(true)
        vm.save(target)
        assertArrayEquals(byteArrayOf(1, 2), target.written)
        assertTrue(vm.state.value.done)
    }

    @Test
    fun aRefusedExportLeavesNoEmptyFile() {
        val vm = ExportViewModel(false) { throw ApiError(400, "EXPORT_TOO_LARGE") }
        val target = FakeTarget()
        vm.acknowledge(true)
        vm.save(target)
        assertTrue(target.discarded)
        assertEquals(R.string.pxl_too_large, vm.state.value.failed)
    }

    @Test
    fun aLostConnectionIsNamed() {
        val vm = ExportViewModel(false) { throw ApiNetworkException(IOException("timeout")) }
        vm.acknowledge(true)
        vm.save(FakeTarget())
        assertEquals(R.string.error_network, vm.state.value.failed)
    }

    @Test
    fun theButtonIsOffOnlyWhenThereIsSurelyNothing() {
        var answer: () -> Boolean = { false }
        val vm = HasDataViewModel { answer() }
        assertTrue(vm.state.value)
        vm.check()
        assertFalse(vm.state.value)
        answer = { true }
        vm.check()
        assertTrue(vm.state.value)
        answer = { throw ApiError(500, "INTERNAL") }
        vm.check()
        assertTrue(vm.state.value)
    }

    @Test
    fun anEmptyListIsNothingToDownloadButAnEmptySearchIsNot() {
        assertFalse(EquipmentListState().none) // still loading
        assertTrue(EquipmentListState(loading = false).none)
        assertFalse(EquipmentListState(loading = false, q = "top").none)
        assertFalse(EquipmentListState(loading = false, failed = true).none)
        assertTrue(ApplicationsListState(loading = false).none)
        assertFalse(ApplicationsListState(loading = false, q = "ali").none)
        assertTrue(CourseAttendanceState(loading = false).none)
        assertFalse(CourseAttendanceState(loading = false, student = "s").none)
    }

    @Test
    fun aWrongOrTooBigFileIsNotSent() {
        import.picked("tr") { PickedFile("liste.pdf", ByteArray(3)) }
        assertEquals(R.string.pxl_bad_type, import.state.value.error)
        import.picked("tr") { PickedFile("liste.csv", ByteArray(1024 * 1024 + 1)) }
        assertEquals(R.string.pxl_too_big, import.state.value.error)
        assertEquals(0, excel.checks)
    }

    @Test
    fun skippedRowsAreSentAsSkipped() {
        import.picked("tr") { PickedFile("liste.xlsx", ByteArray(3)) }
        import.skip(3, true)
        import.confirm("tr")
        assertEquals(listOf(false, true), excel.confirmed.single().rows.map { it.skip })
        assertEquals(1, import.state.value.result?.createdCount)
    }

    @Test
    fun aChangedStockIsCheckedAgainAndNothingIsImported() {
        import.picked("tr") { PickedFile("liste.xlsx", ByteArray(3)) }
        import.skip(3, true)
        excel.confirmFailure = ApiError(409, "EQUIPMENT_STOCK_CHANGED")
        import.confirm("tr")
        val s = import.state.value
        assertNull(s.result)
        assertTrue(s.stockChanged)
        assertEquals("t2", s.check?.checkToken)
        assertEquals(setOf(3), s.skipped)
        assertFalse(s.busy)
    }
}
