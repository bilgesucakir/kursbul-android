package com.kursbul.core.panel

import com.kursbul.core.model.ApplicationStatus
import java.time.Instant
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class PanelApplicationsTest {
    @Test
    fun `Yeni asks for the unseen ones, Tüm durumlar for all, a status for that status`() {
        val new = PanelApplicationRules.query(StatusFilter.NEW, ApplicationSort.OLDEST, null, 0, 10)
        assertEquals(true, new.unseen)
        assertNull(new.status)
        val all = PanelApplicationRules.query(StatusFilter.ALL, ApplicationSort.NEWEST, "c1", 2, 10, "ali")
        assertEquals("ali", all.q)
        assertNull(all.unseen)
        assertNull(all.status)
        assertEquals("c1", all.courseId)
        assertEquals(2, all.page)
        val accepted = PanelApplicationRules.query(StatusFilter(ApplicationStatus.ACCEPTED.name), ApplicationSort.NEWEST, null, 0, 10)
        assertEquals(ApplicationStatus.ACCEPTED, accepted.status)
        assertNull(accepted.unseen)
    }

    @Test
    fun `the new ones start oldest first, the rest newest first`() {
        assertEquals(ApplicationSort.OLDEST, PanelApplicationRules.defaultSort(StatusFilter.NEW))
        assertEquals(ApplicationSort.NEWEST, PanelApplicationRules.defaultSort(StatusFilter.ALL))
    }

    @Test
    fun `the buttons follow the status and the tryout`() {
        val withTryout = PanelApplicationRules.actions(ApplicationStatus.SUBMITTED, tryoutRequired = true)
        assertTrue(withTryout.review && withTryout.tryout && withTryout.reject)
        assertFalse(withTryout.accept)
        val noTryout = PanelApplicationRules.actions(ApplicationStatus.IN_REVIEW, tryoutRequired = false)
        assertTrue(noTryout.accept && noTryout.reject)
        assertFalse(noTryout.review || noTryout.tryout)
        assertTrue(PanelApplicationRules.actions(ApplicationStatus.TRYOUT_PENDING, true).accept)
        assertTrue(PanelApplicationRules.actions(ApplicationStatus.ACCEPTED, false).remove)
        assertFalse(PanelApplicationRules.actions(ApplicationStatus.REJECTED, false).any)
    }

    @Test
    fun `a tryout needs a future date, a time and a place`() {
        val now = Instant.parse("2026-12-24T09:00:00Z")
        assertEquals(setOf(TryoutProblem.DATE, TryoutProblem.TIME, TryoutProblem.PLACE), PanelApplicationRules.validateTryout("", "", " ", "", now))
        assertEquals(setOf(TryoutProblem.PAST), PanelApplicationRules.validateTryout("2026-12-24", "11:00", "Salon", "", now))
        assertTrue(PanelApplicationRules.validateTryout("2026-12-24", "13:00", "Salon", "", now).isEmpty())
        val req = PanelApplicationRules.tryoutRequest("2026-12-24", "13:00", " Salon ", "", 3)
        assertEquals(Instant.parse("2026-12-24T10:00:00Z"), req.tryoutAt)
        assertEquals("Salon", req.tryoutPlace)
        assertNull(req.tryoutNotes)
    }
}
