package com.kursbul.app.ui

import com.kursbul.app.R
import com.kursbul.app.feature.panel.PanelPage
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
            listOf(
                R.string.panel_overview, R.string.panel_provider, R.string.panel_courses, R.string.panel_students, R.string.panel_dues,
                R.string.panel_equipment, R.string.panel_applications, R.string.panel_messages, R.string.panel_stats,
                R.string.panel_notifications,
            ),
            PanelPage.entries.map { it.label },
        )
    }
}
