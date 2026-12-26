package com.kursbul.core.panel

import com.kursbul.core.api.ImportCheck
import com.kursbul.core.api.ImportRow
import com.kursbul.core.panel.ExcelRules.RangeProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ExcelRulesTest {
    @Test
    fun theRangeIsAtMost366Days() {
        assertNull(ExcelRules.rangeProblem("2026-01-01", "2027-01-01"))
        assertEquals(RangeProblem.TOO_LONG, ExcelRules.rangeProblem("2026-01-01", "2027-01-02"))
        assertEquals(RangeProblem.TO_BEFORE_FROM, ExcelRules.rangeProblem("2026-01-02", "2026-01-01"))
        assertEquals(RangeProblem.FROM_REQUIRED, ExcelRules.rangeProblem("", "2026-01-01"))
        assertNull(ExcelRules.rangeProblem("2026-01-01", ""))
    }

    @Test
    fun theFileNameCarriesTheCourseAndTheDay() {
        val day = LocalDate.of(2026, 12, 5)
        assertEquals("yoklama-05-12-2026.xlsx", ExcelRules.fileName("yoklama", null, day))
        assertEquals("basvurular-cocuk-isigi-9-12-yas-05-12-2026.xlsx", ExcelRules.fileName("basvurular", "Çocuk IŞIĞI (9-12 yaş)", day))
        assertEquals("aidat-05-12-2026.xlsx", ExcelRules.fileName("aidat", "!!!", day))
    }

    @Test
    fun onlyExcelAndCsvAreTaken() {
        assertEquals(ExcelRules.XLSX, ExcelRules.mimeType("Malzeme.XLSX"))
        assertEquals("text/csv", ExcelRules.mimeType("a.csv"))
        assertNull(ExcelRules.mimeType("a.pdf"))
        assertNull(ExcelRules.mimeType("xlsx"))
    }

    private val check = ImportCheck(
        "t", 4,
        listOf(
            ImportRow(2, "Top", 5, status = "NEW"),
            ImportRow(3, "Çanta", 2, status = "EXISTS", currentTotal = 1, newTotal = 3),
            ImportRow(4, "Forma", 0, status = "EXISTS", currentTotal = 4),
            ImportRow(5, null, null, status = "ERROR", message = "Satır 5: ad yok"),
        ),
    )

    @Test
    fun thePlanFollowsTheSkippedRows() {
        assertEquals(ExcelRules.Plan(1, 1, 1, 0, 1), ExcelRules.plan(check, emptySet()))
        assertFalse(ExcelRules.plan(check, setOf(2, 3)).canConfirm)
    }

    @Test
    fun confirmLeavesOutErrorsAndMarksSkips() {
        val body = ExcelRules.confirm(check, setOf(3))
        assertEquals(listOf(2, 3, 4), body.rows.map { it.line })
        assertEquals(listOf(false, true, false), body.rows.map { it.skip })
    }
}
