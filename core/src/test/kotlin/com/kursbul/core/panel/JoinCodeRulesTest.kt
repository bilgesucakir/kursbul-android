package com.kursbul.core.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class JoinCodeRulesTest {
    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun endDateRules() {
        assertEquals(JoinCodeRules.Problem.REQUIRED, JoinCodeRules.check("", today))
        assertEquals(JoinCodeRules.Problem.INVALID, JoinCodeRules.check("2026-02-31", today))
        assertEquals(JoinCodeRules.Problem.PAST, JoinCodeRules.check("2026-12-23", today))
        assertNull(JoinCodeRules.check("2026-12-24", today))
        assertNull(JoinCodeRules.check(JoinCodeRules.maxDate(today).toString(), today))
        assertEquals(JoinCodeRules.Problem.TOO_FAR, JoinCodeRules.check(JoinCodeRules.maxDate(today).plusDays(1).toString(), today))
    }

    @Test
    fun endsAtTheEndOfTheTurkishDay() {
        assertEquals("2027-01-10T20:59:00Z", JoinCodeRules.endInstant("2027-01-10"))
        assertEquals("2027-01-10", JoinCodeRules.toField(Instant.parse("2027-01-10T20:59:00Z")))
    }
}
