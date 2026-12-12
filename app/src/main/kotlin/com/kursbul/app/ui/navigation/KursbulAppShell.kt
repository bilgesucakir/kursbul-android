package com.kursbul.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.kursbul.app.feature.applications.ApplicationsScreen
import com.kursbul.app.feature.messages.MessagesScreen
import com.kursbul.app.feature.mycourses.MyCoursesScreen
import com.kursbul.app.feature.panel.PanelScreen
import com.kursbul.app.feature.profile.ProfileScreen
import com.kursbul.app.feature.search.SearchScreen
import com.kursbul.app.ui.theme.KursbulTheme
import androidx.compose.material3.MaterialTheme

/**
 * The frame of the signed-in app: a bottom bar for the current [side] and one nested graph per tab.
 * A tab keeps its own back stack (state is saved and restored when you switch tabs); the system back
 * pops inside the tab, then goes to the first tab, then leaves the app. Rotation keeps all of it.
 */
@Composable
fun KursbulAppShell(side: Side, onSideChange: (Side) -> Unit) {
    // A new side gets a new controller (and so new back stacks).
    key(side) {
        val navController = rememberNavController()
        val tabs = side.tabs()
        val entry by navController.currentBackStackEntryAsState()
        Scaffold(
            containerColor = KursbulTheme.colors.bg,
            bottomBar = {
                KursbulNavigationBar(
                    tabs = tabs,
                    current = entry?.destination,
                    onSelect = { navController.switchTo(it) },
                )
            },
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = tabs.first().graphRoute,
                modifier = Modifier.padding(padding),
            ) {
                for (tab in tabs) {
                    navigation(route = tab.graphRoute, startDestination = tab.route) {
                        composable(tab.route) { TabRoot(tab, side, onSideChange) }
                    }
                }
            }
        }
    }
}

private fun NavHostController.switchTo(tab: Tab) {
    navigate(tab.graphRoute) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun KursbulNavigationBar(tabs: List<Tab>, current: NavDestination?, onSelect: (Tab) -> Unit) {
    val colors = KursbulTheme.colors
    // No divider line, no tonal tint: the bar is the surface colour, the selected tab gets a soft blue pill.
    NavigationBar(containerColor = colors.surface, contentColor = colors.ink, tonalElevation = 0.dp) {
        for (tab in tabs) {
            NavigationBarItem(
                selected = current?.hierarchy?.any { it.route == tab.graphRoute } == true,
                onClick = { onSelect(tab) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = {
                    Text(
                        text = stringResource(tab.label),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.primaryText,
                    selectedTextColor = colors.primaryText,
                    indicatorColor = colors.primarySoft.compositeOver(colors.surface),
                    unselectedIconColor = colors.faint,
                    unselectedTextColor = colors.faint,
                ),
            )
        }
    }
}

@Composable
private fun TabRoot(tab: Tab, side: Side, onSideChange: (Side) -> Unit) {
    when (tab) {
        Tab.EXPLORE -> SearchScreen()
        Tab.MY_COURSES -> MyCoursesScreen()
        Tab.APPLICATIONS -> ApplicationsScreen()
        Tab.MESSAGES -> MessagesScreen()
        Tab.PROFILE -> ProfileScreen(side = side, onSideChange = onSideChange)
        Tab.PANEL -> PanelScreen()
    }
}
