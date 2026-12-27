package com.kursbul.app.ui

import com.kursbul.app.R
import com.kursbul.app.feature.panel.PanelPage
import com.kursbul.app.feature.panel.courses.CourseTab
import com.kursbul.core.model.Membership
import com.kursbul.app.ui.navigation.Side
import com.kursbul.app.ui.navigation.Tab
import com.kursbul.app.ui.navigation.tabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TabsTest {
    @Test
    fun theUserSideHasFiveTabsInTheDecidedOrder() {
        assertEquals(
            listOf(Tab.EXPLORE, Tab.MY_COURSES, Tab.APPLICATIONS, Tab.MESSAGES, Tab.PROFILE),
            Side.USER.tabs(),
        )
    }

    @Test
    fun theKurumSideHasFourTabs() {
        assertEquals(listOf(Tab.FIND, Tab.PANEL, Tab.NOTIFICATIONS, Tab.PROFILE), Side.KURUM.tabs())
    }

    @Test
    fun everyTabHasItsOwnGraphRoute() {
        val routes = Tab.entries.map { it.graphRoute }
        assertEquals(routes.size, routes.toSet().size)
        for (tab in Tab.entries) assertNotEquals(tab.route, tab.graphRoute)
    }

    @Test
    fun thePanelPagesFollowTheWebMenuOrder() {
        assertEquals(
            listOf(PanelPage.COURSES, PanelPage.STUDENTS, PanelPage.DUES, PanelPage.EQUIPMENT, PanelPage.APPLICATIONS, PanelPage.MESSAGES, PanelPage.STATS, PanelPage.MEMBERSHIP),
            PanelPage.MAIN,
        )
        assertEquals(listOf(PanelPage.INFO, PanelPage.LOCATIONS, PanelPage.TEAM, PanelPage.SETTINGS), PanelPage.PROVIDER)
    }

    @Test
    fun starterHidesTheProPagesAndTeamWhileProShowsAll() {
        val starter = Membership(state = "ACTIVE", planCode = "STARTER")
        val pro = Membership(state = "ACTIVE", planCode = "PRO")
        assertEquals(
            listOf(PanelPage.COURSES, PanelPage.APPLICATIONS, PanelPage.MESSAGES, PanelPage.STATS, PanelPage.MEMBERSHIP, PanelPage.INFO, PanelPage.LOCATIONS, PanelPage.SETTINGS, PanelPage.HELP),
            PanelPage.entries.filter { it.shownFor(starter, "OWNER") },
        )
        assertEquals(PanelPage.entries.toList(), PanelPage.entries.filter { it.shownFor(pro) })
        assertEquals(PanelPage.entries.toList(), PanelPage.entries.filter { it.shownFor(null) })
    }

    @Test
    fun starterCourseTabsLeaveOutMembersAttendanceAndDues() {
        val starter = Membership(state = "ACTIVE", planCode = "STARTER")

        assertEquals(
            listOf(CourseTab.INFO, CourseTab.SCHEDULE, CourseTab.CALENDAR, CourseTab.APPLICATIONS, CourseTab.SPACE),
            CourseTab.shownFor(starter),
        )
        assertEquals(CourseTab.entries.toList(), CourseTab.shownFor(Membership(state = "ACTIVE", planCode = "PRO")))
        assertEquals(CourseTab.entries.toList(), CourseTab.shownFor(null))
    }
}
