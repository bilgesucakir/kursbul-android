package com.kursbul.core.panel

import com.kursbul.core.model.Entitlement
import com.kursbul.core.model.Membership
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.model.PanelLocation
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Plan gating (web planAccess.test.ts) and the Genel bakış lines (web overview.test.ts). */
class PanelLogicTest {
    private val now = Instant.parse("2026-12-23T12:00:00Z")

    @Test
    fun planLimitsFollowTheWeb() {
        // Başlangıç and no membership: the Başlangıç numbers, also while the rules are off
        assertEquals(10, PlanAccess.limit(Membership(state = "ACTIVE", planCode = "STARTER", enforce = false), "MAX_COURSES"))
        assertEquals(2, PlanAccess.limit(Membership(state = "NONE", planCode = null, enforce = false), "MAX_LOCATIONS"))
        // Profesyonel: nothing to show until the rules are enforced, then the API number
        assertEquals(null, PlanAccess.limit(Membership(state = "ACTIVE", planCode = "PRO", enforce = false), "MAX_COURSES"))
        val pro = Membership(state = "ACTIVE", planCode = "PRO", enforce = true, entitlements = listOf(Entitlement("MAX_COURSES", true, 100, 3)))
        assertEquals(100, PlanAccess.limit(pro, "MAX_COURSES"))
        assertEquals(null, PlanAccess.limit(null, "MAX_COURSES"))
    }

    @Test
    fun courseCountsReadEachStatus() {
        val counts = com.kursbul.core.model.CourseCounts(total = 5, byStatus = mapOf("PUBLISHED" to 3, "DRAFT" to 1, "ARCHIVED" to 1))
        assertEquals(5, counts.of(null))
        assertEquals(3, counts.of(com.kursbul.core.model.CourseStatus.PUBLISHED))
        assertEquals(0, com.kursbul.core.model.CourseCounts().of(com.kursbul.core.model.CourseStatus.DRAFT))
    }

    @Test
    fun starterHidesTheProPagesAndTeamEvenBeforeLaunch() {
        val starter = Membership(state = "ACTIVE", planCode = "STARTER", enforce = false)
        assertTrue(PlanAccess.hides(starter, PanelFeature.STUDENT_MANAGEMENT))
        assertTrue(PlanAccess.hides(starter, PanelFeature.DUES))
        assertTrue(PlanAccess.hides(starter, PanelFeature.EQUIPMENT))
        assertTrue(PlanAccess.hidesTeam(starter))
    }

    @Test
    fun proShowsEverythingAndUnknownHidesNothing() {
        val pro = Membership(state = "ACTIVE", planCode = "PRO", enforce = true, entitlements = PanelFeature.entries.map { Entitlement(it.key, true) })
        PanelFeature.entries.forEach { assertFalse(PlanAccess.hides(pro, it)) }
        assertFalse(PlanAccess.hidesTeam(pro))
        assertFalse(PlanAccess.hides(null, PanelFeature.DUES))
        // before launch a non-Başlangıç plan is not limited by the entitlements
        assertFalse(PlanAccess.hides(Membership(state = "NONE", planCode = null, enforce = false), PanelFeature.DUES))
        // enforced with the switch off: hidden
        assertTrue(PlanAccess.hides(Membership(state = "NONE", planCode = null, enforce = true), PanelFeature.DUES))
    }

    @Test
    fun courseAndLocationLinesCountAboveThree() {
        val drafts = (1..2).map { PanelCourse("d$it", "Taslak $it", "DRAFT") }
        val closed = (1..4).map { PanelCourse("c$it", "Kapalı $it", "PUBLISHED", acceptingApplications = false) }
        val open = PanelCourse("o", "Açık", "PUBLISHED", acceptingApplications = true)
        assertEquals(
            listOf(OverviewLine.DraftOne("d1", "Taslak 1"), OverviewLine.DraftOne("d2", "Taslak 2"), OverviewLine.NotAcceptingMany(4)),
            Overview.courses(drafts + closed + open),
        )
        val locs = listOf(PanelLocation("l1", label = "Merkez"), PanelLocation("l2", districtName = "Nilüfer"), PanelLocation("l3", hasCoordinates = true))
        assertEquals(listOf(OverviewLine.NoPinOne("Merkez"), OverviewLine.NoPinOne("Nilüfer")), Overview.locations(locs))
    }

    @Test
    fun messagesAndApplications() {
        assertEquals(listOf(OverviewLine.UnreadThreads(2, more = true)), Overview.messages(listOf(1, 0, 3), totalElements = 120))
        assertEquals(emptyList<OverviewLine>(), Overview.messages(listOf(0, 0), totalElements = 2))
        assertEquals(listOf(OverviewLine.NewApplications(5)), Overview.applications(5))
        assertEquals(emptyList<OverviewLine>(), Overview.tryouts(0))
    }

    @Test
    fun membershipOnlyWhenEnforcedAndSomethingNeedsAnAnswer() {
        val soon = now.plus(Duration.ofDays(10))
        val later = now.plus(Duration.ofDays(60))
        assertEquals(emptyList<OverviewLine>(), Overview.membership(Membership(state = "NONE", enforce = false), now))
        assertEquals(listOf(OverviewLine.FreeEnds(soon)), Overview.membership(Membership(state = "ACTIVE", freeTrial = true, expiresAt = soon, enforce = true), now))
        assertEquals(listOf(OverviewLine.EndsSoon(soon)), Overview.membership(Membership(state = "ACTIVE", autoRenew = false, expiresAt = soon, enforce = true), now))
        assertEquals(emptyList<OverviewLine>(), Overview.membership(Membership(state = "ACTIVE", autoRenew = true, expiresAt = soon, enforce = true), now))
        assertEquals(emptyList<OverviewLine>(), Overview.membership(Membership(state = "ACTIVE", autoRenew = false, expiresAt = later, enforce = true), now))
        assertEquals(listOf(OverviewLine.Grace), Overview.membership(Membership(state = "GRACE", enforce = true), now))
        assertEquals(listOf(OverviewLine.NoMembership), Overview.membership(Membership(state = "NONE", enforce = true), now))
    }
}
