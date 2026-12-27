package com.kursbul.core.panel

import com.kursbul.core.model.BillingPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DuesRulesTest {
    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun periods() {
        assertEquals("2026-12-01", DuesRules.normalize(BillingPeriod.MONTHLY, today))
        assertEquals("2026-12-24", DuesRules.normalize(BillingPeriod.PER_SESSION, today))
        assertNull(DuesRules.normalize(BillingPeriod.ONE_TIME, today))
        assertEquals("2027-01-01", DuesRules.step(BillingPeriod.MONTHLY, "2026-12-01", 1))
        assertEquals("2025-12-01", DuesRules.step(BillingPeriod.YEARLY, "2026-12-01", -1))
        assertTrue(DuesRules.allowed(BillingPeriod.MONTHLY, "2028-12-01", today))
        assertFalse(DuesRules.allowed(BillingPeriod.MONTHLY, "2029-01-01", today))
        assertFalse(DuesRules.allowed(BillingPeriod.MONTHLY, "1999-12-01", today))
    }

    @Test
    fun amounts() {
        assertEquals(DuesRules.Result.Ok(1800.0), DuesRules.parseAmount("1800"))
        assertEquals(DuesRules.Result.Ok(1250.5), DuesRules.parseAmount("1.250,50"))
        assertEquals(DuesRules.Result.Ok(1250.5), DuesRules.parseAmount("1,250.5"))
        assertEquals(DuesRules.Result.Ok(1200.0), DuesRules.parseAmount("1.200"))
        assertEquals(DuesRules.Result.Bad(DuesRules.AmountProblem.EMPTY), DuesRules.parseAmount(" "))
        assertEquals(DuesRules.Result.Bad(DuesRules.AmountProblem.INVALID), DuesRules.parseAmount("12a"))
        assertEquals(DuesRules.Result.Bad(DuesRules.AmountProblem.RANGE), DuesRules.parseAmount("0"))
        assertEquals(DuesRules.Result.Bad(DuesRules.AmountProblem.RANGE), DuesRules.parseAmount("1.000.001"))
        assertEquals("1250,50", DuesRules.amountText(1250.5))
        assertEquals("1800", DuesRules.amountText(1800.0))
    }

    @Test
    fun paidOn() {
        assertEquals(DuesRules.PaidOnProblem.REQUIRED, DuesRules.checkPaidOn("", today))
        assertEquals(DuesRules.PaidOnProblem.FUTURE, DuesRules.checkPaidOn("2026-12-25", today))
        assertEquals(DuesRules.PaidOnProblem.PAST, DuesRules.checkPaidOn("1999-12-31", today))
        assertNull(DuesRules.checkPaidOn("2026-12-24", today))
        assertEquals(1500.0, DuesRules.quickAmount(null, null, 1500.0))
    }

    @Test
    fun aRecordUsesTheStudentsOwnPeriod() {
        assertEquals("2026-03-01", DuesRules.periodFor(BillingPeriod.YEARLY, "2026-03-01", "2026-12-01"))
        assertEquals("2026-12-01", DuesRules.periodFor(BillingPeriod.MONTHLY, null, "2026-12-01"))
        assertNull(DuesRules.periodFor(BillingPeriod.ONE_TIME, "2026-03-01", "2026-12-01"))
    }

    @Test
    fun aTermIsWholeMonths() {
        assertEquals("2026-05-31", DuesRules.endOfMonth("2026-05-01"))
        assertEquals("2027-02-28", DuesRules.movedEnd("2026-09-01", "2027-01-31", "2026-10-01"))
        assertEquals(true, DuesRules.termAllowed("2026-03-01", "2026-05-31", today))
        assertEquals(false, DuesRules.termAllowed("2026-03-01", "2026-02-28", today))
        assertEquals(false, DuesRules.termAllowed("2026-03-01", "2028-03-31", today))
        assertEquals(true, DuesRules.overlap("2026-03-01", "2026-05-31", "2026-05-01", "2026-08-31"))
        assertEquals(false, DuesRules.overlap("2026-03-01", "2026-05-31", "2026-06-01", "2026-08-31"))
        assertEquals(false, DuesRules.wholeMonths("2026-03-10", "2026-05-31"))
    }

    @Test
    fun severalPeriods() {
        assertEquals(listOf("2026-11-01", "2026-12-01", "2027-01-01"), DuesRules.run(BillingPeriod.MONTHLY, "2026-11-15", 3))
        assertEquals(listOf("2026-11-15"), DuesRules.run(BillingPeriod.PER_SESSION, "2026-11-15", 3))
        assertEquals(emptyList<String>(), DuesRules.run(BillingPeriod.MONTHLY, "", 3))
        assertEquals(DuesRules.MAX_PERIODS, DuesRules.run(BillingPeriod.MONTHLY, "2024-01-01", 99).size)
        assertEquals(listOf("2026-11-01", "2026-12-01") to false, DuesRules.merge(listOf("2026-12-01"), listOf("2026-11-01", "2026-12-01")))
        val full = DuesRules.run(BillingPeriod.MONTHLY, "2024-01-01", 36)
        assertEquals(full to true, DuesRules.merge(full, listOf("2027-01-01")))
    }
}
