package com.kursbul.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kursbul.app.R
import com.kursbul.app.feature.applications.ApplicationDetailScreen
import com.kursbul.app.feature.applications.ApplicationsScreen
import com.kursbul.app.feature.applications.ApplyScreen
import com.kursbul.app.feature.messages.MessagesScreen
import com.kursbul.app.feature.mycourses.MyCoursesScreen
import com.kursbul.app.feature.panel.PanelScreen
import com.kursbul.app.feature.profile.ProfileScreen
import com.kursbul.app.feature.profile.SavedScreen
import com.kursbul.app.feature.profile.SessionsScreen
import com.kursbul.app.feature.search.CourseScreen
import com.kursbul.app.feature.search.ProviderScreen
import com.kursbul.app.feature.search.SearchScreen
import com.kursbul.app.ui.components.SignInPrompt
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Account
import com.kursbul.app.feature.notifications.NotificationsPage
import com.kursbul.core.model.AccountType
import com.kursbul.app.feature.notifications.NotificationsScreen
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme

/**
 * The tabs: a bottom bar for the current [side] and one nested graph per tab. Signed out ([account] is null) it is the user side;
 * the tabs that need an account show a "sign in" prompt.
 * A tab keeps its own back stack (state is saved and restored when you switch tabs); the system back
 * pops inside the tab, then goes to the first tab, then leaves the app. Rotation keeps all of it.
 */
@Composable
fun KursbulAppShell(
    side: Side,
    account: Account?,
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    onSignOut: suspend () -> Unit,
) {
    // A new side gets a new controller (and so new back stacks).
    key(side) {
        val navController = rememberNavController()
        val tabs = side.tabs()
        // Only a USER account saves, applies and writes; a kurum manager browses.
        val userId = account?.takeIf { it.accountType == AccountType.USER }?.id
        var coming by rememberSaveable { mutableStateOf<ComingSoon?>(null) }
        val entry by navController.currentBackStackEntryAsState()
        Scaffold(
            containerColor = KursbulTheme.colors.bg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                        composable(tab.route) {
                            TabRoot(
                                userId,
                                tab, account, onSignIn, onSignUp, onSignOut,
                                onOpenCourse = { navController.navigate("${tab.route}-$COURSE/$it") { launchSingleTop = true } },
                                onOpenNotifications = { navController.navigate("${tab.route}-$NOTIFICATIONS") { launchSingleTop = true } },
                                onOpenSaved = { navController.navigate("${tab.route}-$SAVED") { launchSingleTop = true } },
                                onOpenSessions = { navController.navigate("${tab.route}-$SESSIONS") { launchSingleTop = true } },
                                onOpenApplication = { navController.navigate("${tab.route}-$APPLICATION/$it?sent=false") { launchSingleTop = true } },
                                onFindCourses = { navController.switchTo(Tab.EXPLORE) },
                            )
                        }
                        if (tab == Tab.PROFILE) {
                            composable("${tab.route}-$SAVED") {
                                SavedScreen(
                                    accountId = account?.id.orEmpty(),
                                    onOpenCourse = { navController.navigate("${tab.route}-$COURSE/$it") { launchSingleTop = true } },
                                    onOpenSearch = { navController.switchTo(Tab.EXPLORE) },
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("${tab.route}-$SESSIONS") { SessionsScreen(accountId = account?.id.orEmpty(), onBack = { navController.popBackStack() }) }
                        }
                        if (tab == Tab.EXPLORE || tab == Tab.MY_COURSES) {
                            composable("${tab.route}-$NOTIFICATIONS") { NotificationsPage(onBack = { navController.popBackStack() }) }
                        }
                        if (tab == Tab.APPLICATIONS) {
                            composable(
                                "${tab.route}-$APPLICATION/{id}?sent={sent}",
                                arguments = listOf(
                                    navArgument("id") { type = NavType.StringType },
                                    navArgument("sent") { type = NavType.BoolType; defaultValue = false },
                                ),
                            ) { backStack ->
                                ApplicationDetailScreen(
                                    accountId = account?.id.orEmpty(),
                                    applicationId = backStack.arguments?.getString("id").orEmpty(),
                                    sent = backStack.arguments?.getBoolean("sent") == true,
                                    onBack = { navController.popBackStack() },
                                    onOpenCourse = { navController.navigate("${tab.route}-$COURSE/$it") { launchSingleTop = true } },
                                    onMessage = { coming = ComingSoon.MESSAGE },
                                )
                            }
                        }
                        if (tab == Tab.EXPLORE || tab == Tab.PROFILE || tab == Tab.APPLICATIONS) {
                            // Başvur: only a signed-in USER gets here (the course page asks guests to sign in first)
                            composable("${tab.route}-$APPLY/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                if (account != null && userId != null) {
                                    ApplyScreen(
                                        courseId = backStack.arguments?.getString("id").orEmpty(),
                                        account = account,
                                        onBack = { navController.popBackStack() },
                                        onSent = { id ->
                                            // The form is done: leave it, go to Başvurularım, and show the new application there
                                            navController.popBackStack()
                                            navController.switchTo(Tab.APPLICATIONS)
                                            navController.navigate("${Tab.APPLICATIONS.route}-$APPLICATION/$id?sent=true") { launchSingleTop = true }
                                        },
                                        onOpenApplications = {
                                            navController.popBackStack()
                                            navController.switchTo(Tab.APPLICATIONS)
                                        },
                                    )
                                }
                            }
                        }
                        if (tab == Tab.EXPLORE || tab == Tab.FIND || tab == Tab.PROFILE || tab == Tab.APPLICATIONS) {
                            // The public pages open inside the Ara tab, so the bottom bar stays and back returns to the list.
                            composable("${tab.route}-$COURSE/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                CourseScreen(
                                    courseId = backStack.arguments?.getString("id").orEmpty(),
                                    guest = null,
                                    userId = userId,
                                    onApply = { navController.navigate("${tab.route}-$APPLY/$it") { launchSingleTop = true } },
                                    onMessage = { coming = ComingSoon.MESSAGE },
                                    onBack = { navController.popBackStack() },
                                    onOpenProvider = { navController.navigate("${tab.route}-$PROVIDER/$it") { launchSingleTop = true } },
                                )
                            }
                            composable("${tab.route}-$PROVIDER/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                ProviderScreen(
                                    providerId = backStack.arguments?.getString("id").orEmpty(),
                                    guest = null,
                                    userId = userId,
                                    onMessage = { coming = ComingSoon.MESSAGE },
                                    onBack = { navController.popBackStack() },
                                    onOpenCourse = { navController.navigate("${tab.route}-$COURSE/$it") { launchSingleTop = true } },
                                )
                            }
                        }
                    }
                }
            }
        }
        coming?.let { ComingSoonDialog(it, onDismiss = { coming = null }) }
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
private fun TabRoot(
    userId: String?,
    tab: Tab,
    account: Account?,
    onSignIn: () -> Unit,
    onSignUp: () -> Unit,
    onSignOut: suspend () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenApplication: (String) -> Unit,
    onFindCourses: () -> Unit,
) {
    when (tab) {
        Tab.EXPLORE -> SearchScreen(onOpenCourse = onOpenCourse, userId = userId, onOpenNotifications = onOpenNotifications)
        Tab.FIND -> SearchScreen(onOpenCourse = onOpenCourse, userId = userId)
        Tab.NOTIFICATIONS -> NotificationsScreen()
        Tab.MY_COURSES -> if (account == null) Prompt(R.string.tab_my_courses, R.string.prompt_my_courses, onSignIn, onSignUp) else MyCoursesScreen(onOpenNotifications)
        Tab.APPLICATIONS -> if (account == null) Prompt(R.string.tab_applications, R.string.prompt_applications, onSignIn, onSignUp) else if (userId != null) ApplicationsScreen(userId, onOpenApplication, onFindCourses)
        Tab.MESSAGES -> if (account == null) Prompt(R.string.tab_messages, R.string.prompt_messages, onSignIn, onSignUp) else MessagesScreen()
        Tab.PROFILE -> if (account == null) Prompt(R.string.tab_profile, R.string.prompt_profile, onSignIn, onSignUp) else ProfileScreen(account, onSignOut, onOpenSaved, onOpenSessions)
        Tab.PANEL -> PanelScreen()
    }
}

@Composable
private fun Prompt(@StringRes title: Int, @StringRes text: Int, onSignIn: () -> Unit, onSignUp: () -> Unit) {
    SignInPrompt(stringResource(title), stringResource(text), onSignIn, onSignUp)
}

private const val COURSE = "course"
private const val PROVIDER = "provider"
private const val NOTIFICATIONS = "notifications"
private const val SAVED = "saved"
private const val SESSIONS = "sessions"
private const val APPLY = "apply"
private const val APPLICATION = "application"
