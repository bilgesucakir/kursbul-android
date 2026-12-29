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
import androidx.compose.runtime.collectAsState
import com.kursbul.app.feature.panel.courses.PanelCourseViewModel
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
import com.kursbul.app.feature.messages.BlockedProvidersScreen
import com.kursbul.app.feature.messages.ConversationScreen
import com.kursbul.app.feature.messages.MessagesScreen
import com.kursbul.app.feature.messages.NewMessageScreen
import com.kursbul.app.feature.mycourses.CourseSpaceScreen
import com.kursbul.app.feature.mycourses.SpaceView
import com.kursbul.app.feature.profile.LoginsScreen
import com.kursbul.core.notifications.NotificationTarget
import com.kursbul.app.feature.mycourses.JoinCourseScreen
import com.kursbul.app.feature.mycourses.MyCoursesScreen
import com.kursbul.app.feature.panel.PanelPage
import com.kursbul.app.feature.panel.PanelScreen
import com.kursbul.app.feature.panel.PanelSoonPage
import com.kursbul.app.feature.profile.ProfileScreen
import com.kursbul.app.feature.profile.SavedScreen
import com.kursbul.app.feature.profile.DataExportScreen
import com.kursbul.app.feature.profile.InterestsScreen
import com.kursbul.app.feature.profile.NotificationPrefsScreen
import com.kursbul.app.feature.profile.SecurityScreen
import com.kursbul.app.feature.profile.SessionsScreen
import com.kursbul.app.feature.search.CourseScreen
import com.kursbul.app.feature.search.ProviderScreen
import com.kursbul.app.feature.search.SearchScreen
import com.kursbul.app.ui.components.SignInPrompt
import com.kursbul.app.platform.LocationPermissionGate
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Account
import com.kursbul.app.feature.notifications.NotificationsPage
import com.kursbul.core.model.AccountType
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
        // A USER is asked for the approximate location once after sign-in; the answer is recorded at the API (owner 2026-12-23)
        if (userId != null) LocationPermissionGate(userId, com.kursbul.app.feature.auth.LocalAppContainer.current.locationPermission)
        val container = com.kursbul.app.feature.auth.LocalAppContainer.current
        // Push (API doc 35): the permission is asked after a first application or message, not here at sign-in
        com.kursbul.app.push.PushPermissionGate(container.push)
        // A kurum manager neither applies nor usually writes first: the permission is offered once the panel opens, when new
        // applications and messages are what the pushes bring (once per account, like the user side).
        val panelNow = container.panel.state.collectAsState().value as? com.kursbul.app.feature.panel.PanelState.Ready
        val panelReady = panelNow != null
        // A membership paid for but not confirmed yet (the app closed right after paying) is handed in once the panel opens.
        val ownerOf = panelNow?.provider?.takeIf { it.myRole != "STAFF" }?.id
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { container.panel.refreshMembership() }
        androidx.compose.runtime.LaunchedEffect(ownerOf) {
            if (ownerOf != null) container.purchaseSync.run(ownerOf) { m -> container.panel.syncMembership(ownerOf, m) }
        }
        androidx.compose.runtime.LaunchedEffect(account?.id, panelReady) {
            val a = account ?: return@LaunchedEffect
            if (panelReady && a.accountType == AccountType.PROVIDER_MANAGER) container.push.offerPermission(a.id)
        }
        val entry by navController.currentBackStackEntryAsState()
        // The number on the bell (web useUnreadNotifications): read at sign-in, on every page change and every 60 s while the app is in front;
        // only for a verified account (the API answers others with 403); cleared at sign-out
        val unread = com.kursbul.app.feature.auth.LocalAppContainer.current.unreadNotifications
        val countFor = account?.takeIf { it.emailVerified }?.id
        androidx.compose.runtime.LaunchedEffect(countFor, entry?.destination?.route) { if (countFor != null) unread.refresh(countFor) else unread.reset() }
        if (countFor != null) com.kursbul.app.feature.messages.PollWhileResumed(com.kursbul.app.feature.notifications.UnreadNotifications.POLL_MS) { unread.refresh(countFor) }
        // A tapped push opens its page like a Bildirimler row, and counts as read (the kurum side lands on Bildirimler).
        // Collected as a stream: taking the tap must not restart this effect (it did, and the page never opened).
        androidx.compose.runtime.LaunchedEffect(account?.id) {
            val signedIn = account ?: return@LaunchedEffect
            container.pushTaps.tap.collect { pending ->
            val tap = pending ?: return@collect
            container.pushTaps.take()
            androidx.compose.runtime.withFrameNanos { } // the NavHost has its graph by the next frame
            runCatching { container.notifications.markRead(signedIn.id, tap.notification.id) }.onFailure { if (it is kotlin.coroutines.cancellation.CancellationException) throw it }
            val target = com.kursbul.core.notifications.Inbox.target(tap.notification)
            when {
                !tap.manager && userId != null && target != null -> {
                    // A message opens inside Mesajlar, so the bar shows where the person is (applications and course spaces pick their tab themselves).
                    val home = if (target is NotificationTarget.Conversation && Tab.MESSAGES in tabs) Tab.MESSAGES.also { navController.switchTo(it) } else tabs.first()
                    navController.openNotification(home, target, true)
                }
                // A kurum push opens its panel page (web notificationLink, manager side); one with nowhere to go lands on Bildirimler.
                tap.manager && Tab.PANEL in tabs -> {
                    val kurumTarget = com.kursbul.core.notifications.Inbox.target(tap.notification, manager = true)
                    if (kurumTarget != null) navController.openKurumNotification(kurumTarget) else if (Tab.NOTIFICATIONS in tabs) navController.switchTo(Tab.NOTIFICATIONS)
                }
                Tab.NOTIFICATIONS in tabs -> navController.switchTo(Tab.NOTIFICATIONS)
            }
            }
        }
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
                                onOpenBlocked = { navController.navigate("${tab.route}-$BLOCKED") { launchSingleTop = true } },
                                onOpenPage = { page -> navController.navigate("${tab.route}-$page") { launchSingleTop = true } },
                                onOpenConversation = { navController.navigate("${tab.route}-$CONVERSATION/$it") { launchSingleTop = true } },
                                onOpenApplication = { navController.navigate("${tab.route}-$APPLICATION/$it?sent=false") { launchSingleTop = true } },
                                onFindCourses = { navController.switchTo(Tab.EXPLORE) },
                                onOpenKurumNotification = { target -> navController.openKurumNotification(target) },
                            )
                        }
                        if (tab == Tab.PANEL) {
                            composable(
                                "${tab.route}-$PANEL_PAGE/{page}?status={status}",
                                arguments = listOf(navArgument("page") { type = NavType.StringType }, navArgument("status") { type = NavType.StringType; nullable = true; defaultValue = null }),
                            ) { backStack ->
                                val page = backStack.arguments?.getString("page")?.let { name -> PanelPage.entries.firstOrNull { it.name == name } } ?: PanelPage.COURSES
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (page == PanelPage.COURSES && ready != null) {
                                    com.kursbul.app.feature.panel.courses.PanelCoursesScreen(
                                        providerId = ready.provider.id,
                                        courseLimit = com.kursbul.core.panel.PlanAccess.limit(ready.membership, "MAX_COURSES"),
                                        onBack = { navController.popBackStack() },
                                        onOpen = { id, t -> navController.navigate("${tab.route}-$PANEL_COURSE/$id" + t?.let { "?tab=${it.name}" }.orEmpty()) },
                                        onAdd = { navController.navigate("${tab.route}-$PANEL_COURSE_NEW") },
                                    )
                                } else if (page == PanelPage.DUES && ready != null) {
                                    com.kursbul.app.feature.panel.duespage.DuesPageScreen(
                                        providerId = ready.provider.id,
                                        canWrite = !com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.DUES),
                                        onBack = { navController.popBackStack() },
                                        onOpenCourse = { id -> navController.navigate("${tab.route}-$PANEL_COURSE/$id?tab=$DUES_TAB") },
                                        onEnter = { id, student -> navController.navigate("${tab.route}-$PANEL_COURSE/$id?tab=$DUES_TAB" + student?.let { "&student=$it" }.orEmpty()) },
                                        onOpenPayment = { id, dues -> navController.navigate("${tab.route}-$PANEL_COURSE/$id?tab=$DUES_TAB&row=$dues") },
                                        onOpenStudent = { sid -> navController.navigate("${tab.route}-$PANEL_STUDENT/$sid") },
                                    )
                                } else if (page == PanelPage.MEMBERSHIP && ready != null) {
                                    com.kursbul.app.feature.panel.membership.MembershipScreen(
                                        providerId = ready.provider.id,
                                        isOwner = ready.provider.myRole != "STAFF",
                                        onLoaded = { m -> container.panel.syncMembership(ready.provider.id, m) },
                                        onBack = { navController.popBackStack() },
                                    )
                                } else if (page == PanelPage.MESSAGES && ready != null) {
                                    com.kursbul.app.feature.panel.messages.PanelMessagesScreen(
                                        providerId = ready.provider.id,
                                        onBack = { navController.popBackStack() },
                                        onOpen = { id -> navController.navigate("${tab.route}-$PANEL_CONVERSATION/$id") },
                                    )
                                } else if (page == PanelPage.EQUIPMENT && ready != null) {
                                    val refresh by backStack.savedStateHandle.getStateFlow(EQUIPMENT_REFRESH, 0).collectAsState()
                                    com.kursbul.app.feature.panel.equipment.EquipmentScreen(
                                        providerId = ready.provider.id,
                                        canWrite = !com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.EQUIPMENT),
                                        refreshKey = refresh,
                                        onBack = { navController.popBackStack() },
                                        onOpen = { id -> navController.navigate("${tab.route}-$PANEL_EQUIPMENT/$id") },
                                        onAction = { id, a -> navController.navigate("${tab.route}-$PANEL_EQUIPMENT/$id?action=${a.name}") },
                                        onOverdue = { navController.navigate("${tab.route}-$PANEL_EQUIPMENT_OVERDUE") },
                                        onImport = { navController.navigate("${tab.route}-$PANEL_EQUIPMENT_IMPORT") },
                                        onOpenStudent = { sid -> navController.navigate("${tab.route}-$PANEL_STUDENT/$sid") },
                                        onTakeBack = { item, loan -> navController.navigate("${tab.route}-$PANEL_EQUIPMENT/$item?loan=$loan") },
                                    )
                                } else if (page == PanelPage.STUDENTS && ready != null) {
                                    val refresh by backStack.savedStateHandle.getStateFlow(STUDENTS_REFRESH, 0).collectAsState()
                                    com.kursbul.app.feature.panel.students.StudentsScreen(
                                        providerId = ready.provider.id,
                                        canWrite = !com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.STUDENT_MANAGEMENT),
                                        refreshKey = refresh,
                                        onBack = { navController.popBackStack() },
                                        onOpen = { id -> navController.navigate("${tab.route}-$PANEL_STUDENT/$id") },
                                        onAdd = { navController.navigate("${tab.route}-$PANEL_STUDENT_NEW") },
                                    )
                                } else if (page == PanelPage.APPLICATIONS && ready != null) {
                                    com.kursbul.app.feature.panel.applications.PanelApplicationsScreen(
                                        providerId = ready.provider.id,
                                        startStatus = backStack.arguments?.getString("status"),
                                        onBack = { navController.popBackStack() },
                                        onOpen = { id -> navController.navigate("${tab.route}-$PANEL_APPLICATION/$id") },
                                        onOpenConversation = { cid -> navController.navigate("${tab.route}-$PANEL_CONVERSATION/$cid") },
                                    )
                                } else if (page == PanelPage.STATS && ready != null) {
                                    com.kursbul.app.feature.panel.stats.PanelStatsScreen(
                                        providerId = ready.provider.id,
                                        funnelHidden = com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.STATS_FUNNEL),
                                        demandHidden = com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.STATS_DEMAND_INSIGHTS),
                                        pdfHidden = com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.REPORT_PDF),
                                        onBack = { navController.popBackStack() },
                                    )
                                } else if (page == PanelPage.INFO && ready != null) {
                                    com.kursbul.app.feature.panel.info.ProviderInfoScreen(
                                        providerId = ready.provider.id,
                                        role = ready.provider.myRole,
                                        summaryHidden = com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.REPORT_PDF),
                                        onBack = { navController.popBackStack() },
                                        onLocations = { navController.navigate("${tab.route}-$PANEL_PAGE/${PanelPage.LOCATIONS.name}") },
                                        onProviderChanged = { container.panel.reload() },
                                        onPublicPage = { navController.navigate("${tab.route}-$PROVIDER/${ready.provider.id}") { launchSingleTop = true } },
                                    )
                                } else if (page == PanelPage.LOCATIONS && ready != null) {
                                    com.kursbul.app.feature.panel.locations.LocationsScreen(
                                        providerId = ready.provider.id,
                                        locationLimit = com.kursbul.core.panel.PlanAccess.limit(ready.membership, "MAX_LOCATIONS"),
                                        onBack = { navController.popBackStack() },
                                    )
                                } else if (page == PanelPage.TEAM && ready != null) {
                                    com.kursbul.app.feature.panel.team.TeamScreen(
                                        providerId = ready.provider.id,
                                        owner = ready.provider.myRole == "OWNER",
                                        myAccountId = account?.id.orEmpty(),
                                        membership = ready.membership,
                                        onBack = { navController.popBackStack() },
                                        onMyRoleChanged = { container.panel.reload(); navController.popBackStack() },
                                    )
                                } else if (page == PanelPage.SETTINGS && ready != null) {
                                    com.kursbul.app.feature.panel.settings.ProviderSettingsScreen(
                                        providerId = ready.provider.id,
                                        providerName = ready.provider.name,
                                        owner = ready.provider.myRole == "OWNER",
                                        hasPassword = account?.hasPassword ?: true,
                                        onBack = { navController.popBackStack() },
                                        onDeleted = { container.panel.reload(); navController.popBackStack() },
                                    )
                                } else {
                                    // Yardım, and any page while the kurum is still loading
                                    if (page == PanelPage.HELP) com.kursbul.app.feature.panel.help.HelpScreen(onBack = { navController.popBackStack() })
                                    else PanelSoonPage(page, onBack = { navController.popBackStack() })
                                }
                            }
                            composable(
                                "${tab.route}-$PANEL_COURSE/{id}?tab={tab}&row={row}&student={student}",
                                arguments = listOf(
                                    navArgument("id") { type = NavType.StringType },
                                    navArgument("tab") { type = NavType.StringType; nullable = true; defaultValue = null },
                                    navArgument("row") { type = NavType.StringType; nullable = true; defaultValue = null },
                                    navArgument("student") { type = NavType.StringType; nullable = true; defaultValue = null },
                                ),
                            ) { backStack ->
                                val id = backStack.arguments?.getString("id").orEmpty()
                                val startTab = backStack.arguments?.getString("tab")?.let { t -> com.kursbul.app.feature.panel.courses.CourseTab.entries.firstOrNull { it.name == t } }
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                val incoming by backStack.savedStateHandle.getStateFlow<String?>(COURSE_NOTICE, null).collectAsState()
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.courses.PanelCourseScreen(
                                        providerId = ready.provider.id,
                                        courseId = id,
                                        membership = ready.membership,
                                        onBack = { navController.popBackStack() },
                                        onOpenCopy = { copy ->
                                            navController.navigate("${tab.route}-$PANEL_COURSE/$copy") { popUpTo("${tab.route}-$PANEL_COURSE/{id}?tab={tab}&row={row}&student={student}") { inclusive = true } }
                                            navController.currentBackStackEntry?.savedStateHandle?.set(COURSE_NOTICE, PanelCourseViewModel.INCOMING_DUPLICATED)
                                        },
                                        onEdit = { navController.navigate("${tab.route}-$PANEL_COURSE_EDIT/$id") },
                                        onOpenApplication = { app -> navController.navigate("${tab.route}-$PANEL_APPLICATION/$app") },
                                        onOpenConversation = { cid -> navController.navigate("${tab.route}-$PANEL_CONVERSATION/$cid") },
                                        onOpenStudent = { sid -> navController.navigate("${tab.route}-$PANEL_STUDENT/$sid") },
                                        incoming = incoming,
                                        onIncomingShown = { backStack.savedStateHandle[COURSE_NOTICE] = null },
                                        startTab = startTab ?: com.kursbul.app.feature.panel.courses.CourseTab.INFO,
                                        openRow = backStack.arguments?.getString("row"),
                                        openStudent = backStack.arguments?.getString("student"),
                                    )
                                }
                            }
                            composable("${tab.route}-$PANEL_APPLICATION/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                val id = backStack.arguments?.getString("id").orEmpty()
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.applications.PanelApplicationScreen(
                                        providerId = ready.provider.id,
                                        applicationId = id,
                                        starter = com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.STUDENT_MANAGEMENT),
                                        onBack = { navController.popBackStack() },
                                        onOpenCourse = { cid -> navController.navigate("${tab.route}-$PANEL_COURSE/$cid?tab=${com.kursbul.app.feature.panel.courses.CourseTab.APPLICATIONS.name}") { launchSingleTop = true } },
                                        onOpenConversation = { cid -> navController.navigate("${tab.route}-$PANEL_CONVERSATION/$cid") { launchSingleTop = true } },
                                    )
                                }
                            }
                            // One student; "?created=true" after Öğrenci ekle shows "Öğrenci eklendi."
                            composable(
                                "${tab.route}-$PANEL_STUDENT/{id}?created={created}",
                                arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("created") { type = NavType.BoolType; defaultValue = false }),
                            ) { backStack ->
                                val id = backStack.arguments?.getString("id").orEmpty()
                                val created = backStack.arguments?.getBoolean("created") == true
                                val equipmentRefresh by backStack.savedStateHandle.getStateFlow(EQUIPMENT_REFRESH, 0).collectAsState()
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.students.StudentScreen(
                                        providerId = ready.provider.id,
                                        studentId = id,
                                        canWrite = !com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.STUDENT_MANAGEMENT),
                                        equipmentWrite = !com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.EQUIPMENT),
                                        created = created,
                                        equipmentRefresh = equipmentRefresh,
                                        links = com.kursbul.app.feature.panel.students.StudentLinks(
                                            onCourse = { navController.navigate("${tab.route}-$PANEL_COURSE/$it") },
                                            onAttendance = { cid, row -> navController.navigate("${tab.route}-$PANEL_COURSE/$cid?tab=${com.kursbul.app.feature.panel.courses.CourseTab.ATTENDANCE.name}&row=$row") },
                                            onDues = { cid, row -> navController.navigate("${tab.route}-$PANEL_COURSE/$cid?tab=${com.kursbul.app.feature.panel.courses.CourseTab.DUES.name}&row=$row") },
                                            onEquipment = { item, loan -> navController.navigate("${tab.route}-$PANEL_EQUIPMENT/$item" + loan?.let { "?loan=$it" }.orEmpty()) },
                                        ),
                                        onBack = { changed ->
                                            navController.popBackStack()
                                            if (changed) navController.currentBackStackEntry?.savedStateHandle?.let { h -> h[STUDENTS_REFRESH] = (h.get<Int>(STUDENTS_REFRESH) ?: 0) + 1 }
                                        },
                                    )
                                }
                            }
                            composable("${tab.route}-$PANEL_CONVERSATION/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                val me = account?.id
                                if (ready != null && me != null) {
                                    ConversationScreen(
                                        accountId = me,
                                        conversationId = backStack.arguments?.getString("id").orEmpty(),
                                        onBack = { navController.popBackStack() },
                                        onOpenCourse = { navController.navigate("${tab.route}-$PANEL_COURSE/$it") { launchSingleTop = true } },
                                        onOpenProvider = {},
                                        onOpenApplication = { navController.navigate("${tab.route}-$PANEL_APPLICATION/$it") { launchSingleTop = true } },
                                        kurumId = ready.provider.id,
                                    )
                                }
                            }
                            composable(
                                "${tab.route}-$PANEL_EQUIPMENT/{id}?loan={loan}&action={action}",
                                arguments = listOf(
                                    navArgument("id") { type = NavType.StringType },
                                    navArgument("loan") { type = NavType.StringType; nullable = true; defaultValue = null },
                                    navArgument("action") { type = NavType.StringType; nullable = true; defaultValue = null },
                                ),
                            ) { backStack ->
                                val id = backStack.arguments?.getString("id").orEmpty()
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.equipment.EquipmentItemScreen(
                                        providerId = ready.provider.id,
                                        itemId = id,
                                        returnLoan = backStack.arguments?.getString("loan"),
                                        action = backStack.arguments?.getString("action")?.let { a -> com.kursbul.app.feature.panel.equipment.ItemAction.entries.firstOrNull { it.name == a } },
                                        onOpenStudent = { sid -> navController.navigate("${tab.route}-$PANEL_STUDENT/$sid") },
                                        canWrite = !com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.EQUIPMENT),
                                        onBack = { changed ->
                                            navController.popBackStack()
                                            if (changed) navController.currentBackStackEntry?.savedStateHandle?.let { h -> h[EQUIPMENT_REFRESH] = (h.get<Int>(EQUIPMENT_REFRESH) ?: 0) + 1 }
                                        },
                                    )
                                }
                            }
                            composable("${tab.route}-$PANEL_EQUIPMENT_OVERDUE") { backStack ->
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                val refresh by backStack.savedStateHandle.getStateFlow(EQUIPMENT_REFRESH, 0).collectAsState()
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.equipment.EquipmentOverdueScreen(
                                        providerId = ready.provider.id,
                                        canWrite = !com.kursbul.core.panel.PlanAccess.hides(ready.membership, com.kursbul.core.panel.PanelFeature.EQUIPMENT),
                                        refreshKey = refresh,
                                        // Something may have been taken back here, so the list behind reloads its red label
                                        onBack = {
                                            navController.popBackStack()
                                            if (refresh > 0) navController.currentBackStackEntry?.savedStateHandle?.let { h -> h[EQUIPMENT_REFRESH] = (h.get<Int>(EQUIPMENT_REFRESH) ?: 0) + 1 }
                                        },
                                        onOpenStudent = { sid -> navController.navigate("${tab.route}-$PANEL_STUDENT/$sid") },
                                        onOpenItem = { item -> navController.navigate("${tab.route}-$PANEL_EQUIPMENT/$item") },
                                        onTakeBack = { item, loan -> navController.navigate("${tab.route}-$PANEL_EQUIPMENT/$item?loan=$loan") },
                                    )
                                }
                            }
                            composable("${tab.route}-$PANEL_EQUIPMENT_IMPORT") {
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.excel.EquipmentImportScreen(
                                        providerId = ready.provider.id,
                                        onBack = { changed ->
                                            navController.popBackStack()
                                            if (changed) navController.currentBackStackEntry?.savedStateHandle?.let { h -> h[EQUIPMENT_REFRESH] = (h.get<Int>(EQUIPMENT_REFRESH) ?: 0) + 1 }
                                        },
                                    )
                                }
                            }
                            composable("${tab.route}-$PANEL_STUDENT_NEW") {
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.students.StudentNewScreen(
                                        providerId = ready.provider.id,
                                        onBack = { navController.popBackStack() },
                                        onCreated = { sid ->
                                            navController.navigate("${tab.route}-$PANEL_STUDENT/$sid?created=true") { popUpTo("${tab.route}-$PANEL_STUDENT_NEW") { inclusive = true } }
                                        },
                                    )
                                }
                            }
                            // Kurs ekle and Düzenle: one form; a new course opens as a draft, a saved edit goes back to the course
                            composable("${tab.route}-$PANEL_COURSE_NEW") {
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.courses.CourseFormScreen(
                                        providerId = ready.provider.id,
                                        providerType = ready.provider.providerType,
                                        courseId = null,
                                        onBack = { navController.popBackStack() },
                                        onCreated = { created ->
                                            navController.navigate("${tab.route}-$PANEL_COURSE/$created") { popUpTo("${tab.route}-$PANEL_COURSE_NEW") { inclusive = true } }
                                            navController.currentBackStackEntry?.savedStateHandle?.set(COURSE_NOTICE, PanelCourseViewModel.INCOMING_CREATED)
                                        },
                                        onSaved = {},
                                        onLocations = { navController.navigate("${tab.route}-$PANEL_PAGE/${PanelPage.LOCATIONS.name}") },
                                    )
                                }
                            }
                            composable("${tab.route}-$PANEL_COURSE_EDIT/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                val id = backStack.arguments?.getString("id").orEmpty()
                                val panel by container.panel.state.collectAsState()
                                val ready = panel as? com.kursbul.app.feature.panel.PanelState.Ready
                                if (ready != null) {
                                    com.kursbul.app.feature.panel.courses.CourseFormScreen(
                                        providerId = ready.provider.id,
                                        providerType = ready.provider.providerType,
                                        courseId = id,
                                        onBack = { navController.popBackStack() },
                                        onCreated = {},
                                        onSaved = {
                                            navController.previousBackStackEntry?.savedStateHandle?.set(COURSE_NOTICE, PanelCourseViewModel.INCOMING_SAVED)
                                            navController.popBackStack()
                                        },
                                        onLocations = { navController.navigate("${tab.route}-$PANEL_PAGE/${PanelPage.LOCATIONS.name}") },
                                    )
                                }
                            }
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
                            if (userId != null) composable("${tab.route}-$BLOCKED") { BlockedProvidersScreen(accountId = userId, onBack = { navController.popBackStack() }) }
                            if (account != null) {
                                composable("${tab.route}-$SECURITY") { SecurityScreen(account, onBack = { navController.popBackStack() }) }
                                composable("${tab.route}-$LOGINS") { LoginsScreen(account.id, onBack = { navController.popBackStack() }) }
                                composable("${tab.route}-$PREFS") { NotificationPrefsScreen(account, onBack = { navController.popBackStack() }) }
                                composable("${tab.route}-$DATA") { DataExportScreen(account.id, onBack = { navController.popBackStack() }) }
                            }
                            if (userId != null) composable("${tab.route}-$INTERESTS") { InterestsScreen(userId, onBack = { navController.popBackStack() }) }
                        }
                        if (tab == Tab.MY_COURSES && account != null) {
                            // The kurs alanı of one course, and joining with an invite code
                            composable(
                                "${tab.route}-$SPACE/{id}?view={view}",
                                arguments = listOf(
                                    navArgument("id") { type = NavType.StringType },
                                    navArgument("view") { type = NavType.StringType; nullable = true; defaultValue = null },
                                ),
                            ) { backStack ->
                                CourseSpaceScreen(
                                    account = account,
                                    courseId = backStack.arguments?.getString("id").orEmpty(),
                                    onBack = { navController.popBackStack() },
                                    onOpenCourse = { navController.navigate("${tab.route}-$COURSE/$it") { launchSingleTop = true } },
                                    onOpenProvider = { navController.navigate("${tab.route}-$PROVIDER/$it") { launchSingleTop = true } },
                                    onMessage = { navController.navigate("${tab.route}-$NEW?courseId=$it") { launchSingleTop = true } },
                                    onLeft = { navController.popBackStack() },
                                    initialView = if (backStack.arguments?.getString("view") == "events") SpaceView.EVENTS else SpaceView.PROGRAM,
                                )
                            }
                            composable("${tab.route}-$JOIN") {
                                JoinCourseScreen(account = account, onBack = { navController.popBackStack() }, onSent = { navController.popBackStack() })
                            }
                        }
                        if (tab != Tab.NOTIFICATIONS && tab != Tab.PANEL) {
                            if (account != null) {
                                composable("${tab.route}-$NOTIFICATIONS") {
                                    NotificationsPage(
                                        accountId = account.id,
                                        onBack = { navController.popBackStack() },
                                        onOpen = { target -> navController.openNotification(tab, target, userId != null) },
                                    )
                                }
                            }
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
                                    onOpenProvider = { navController.navigate("${tab.route}-$PROVIDER/$it") { launchSingleTop = true } },
                                    onMessage = { courseId, conversationId ->
                                        // The thread that exists, or a new message about this course
                                        val to = if (conversationId != null) "${tab.route}-$CONVERSATION/$conversationId" else "${tab.route}-$NEW?courseId=$courseId"
                                        navController.navigate(to) { launchSingleTop = true }
                                    },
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
                                            // The kurum's answer comes later: now is when a notification permission makes sense (API doc 35)
                                            container.push.offerPermission(userId)
                                        },
                                        onOpenApplications = {
                                            navController.popBackStack()
                                            navController.switchTo(Tab.APPLICATIONS)
                                        },
                                    )
                                }
                            }
                        }
                        if (userId != null && (tab == Tab.EXPLORE || tab == Tab.PROFILE || tab == Tab.APPLICATIONS || tab == Tab.MESSAGES || tab == Tab.MY_COURSES)) {
                            // Mesaj gönder: a new message about a course or a kurum, and one conversation. Each tab has its own copy, so back returns to the page
                            // the person came from (the course, the kurum, the application) and not to another tab.
                            composable(
                                "${tab.route}-$NEW?providerId={providerId}&courseId={courseId}",
                                arguments = listOf(
                                    navArgument("providerId") { type = NavType.StringType; nullable = true; defaultValue = null },
                                    navArgument("courseId") { type = NavType.StringType; nullable = true; defaultValue = null },
                                ),
                            ) { backStack ->
                                NewMessageScreen(
                                    accountId = userId,
                                    providerId = backStack.arguments?.getString("providerId"),
                                    courseId = backStack.arguments?.getString("courseId"),
                                    onBack = { navController.popBackStack() },
                                    onFindCourses = { navController.switchTo(Tab.EXPLORE) },
                                    onOpened = { id ->
                                        navController.popBackStack()
                                        navController.navigate("${tab.route}-$CONVERSATION/$id") { launchSingleTop = true }
                                    },
                                )
                            }
                            composable("${tab.route}-$CONVERSATION/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                ConversationScreen(
                                    accountId = userId,
                                    conversationId = backStack.arguments?.getString("id").orEmpty(),
                                    onBack = { navController.popBackStack() },
                                    onOpenCourse = { navController.navigate("${tab.route}-$COURSE/$it") { launchSingleTop = true } },
                                    onOpenProvider = { navController.navigate("${tab.route}-$PROVIDER/$it") { launchSingleTop = true } },
                                    onOpenApplication = {
                                        navController.switchTo(Tab.APPLICATIONS)
                                        navController.navigate("${Tab.APPLICATIONS.route}-$APPLICATION/$it?sent=false") { launchSingleTop = true }
                                    },
                                )
                            }
                        }
                        if (tab == Tab.EXPLORE || tab == Tab.FIND || tab == Tab.PANEL || tab == Tab.PROFILE || tab == Tab.APPLICATIONS || tab == Tab.MESSAGES || tab == Tab.MY_COURSES) {
                            // The public pages open inside the Ara tab, so the bottom bar stays and back returns to the list.
                            composable("${tab.route}-$COURSE/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                CourseScreen(
                                    courseId = backStack.arguments?.getString("id").orEmpty(),
                                    guest = null,
                                    userId = userId,
                                    onApply = { navController.navigate("${tab.route}-$APPLY/$it") { launchSingleTop = true } },
                                    onMessage = { navController.navigate("${tab.route}-$NEW?courseId=$it") { launchSingleTop = true } },
                                    onBack = { navController.popBackStack() },
                                    onOpenProvider = { navController.navigate("${tab.route}-$PROVIDER/$it") { launchSingleTop = true } },
                                )
                            }
                            composable("${tab.route}-$PROVIDER/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                                ProviderScreen(
                                    providerId = backStack.arguments?.getString("id").orEmpty(),
                                    guest = null,
                                    userId = userId,
                                    onMessage = { navController.navigate("${tab.route}-$NEW?providerId=$it") { launchSingleTop = true } },
                                    onBack = { navController.popBackStack() },
                                    onOpenCourse = { navController.navigate("${tab.route}-$COURSE/$it") { launchSingleTop = true } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Where a notification goes (web notificationLink): pages of this tab when it has them, else the tab that owns the page. */
private fun NavHostController.openNotification(tab: Tab, target: NotificationTarget, user: Boolean) {
    when (target) {
        NotificationTarget.MyCourses -> switchTo(Tab.MY_COURSES)
        is NotificationTarget.Space -> {
            switchTo(Tab.MY_COURSES)
            navigate("${Tab.MY_COURSES.route}-$SPACE/${target.courseId}" + if (target.events) "?view=events" else "") { launchSingleTop = true }
        }
        is NotificationTarget.Conversation -> {
            val id = target.conversationId
            if (id != null && user) navigate("${tab.route}-$CONVERSATION/$id") { launchSingleTop = true } else switchTo(Tab.MESSAGES)
        }
        is NotificationTarget.Course -> navigate("${tab.route}-$COURSE/${target.courseId}") { launchSingleTop = true }
        // The kurum side only (openKurumNotification); never a user target.
        is NotificationTarget.CourseMembers -> Unit
        is NotificationTarget.Application -> {
            switchTo(Tab.APPLICATIONS)
            navigate("${Tab.APPLICATIONS.route}-$APPLICATION/${target.applicationId}?sent=false") { launchSingleTop = true }
        }
    }
}

/** Where a kurum notification goes (web notificationLink, manager side): the panel's application, conversation or course Üyeler. */
private fun NavHostController.openKurumNotification(target: NotificationTarget) {
    val panel = Tab.PANEL.route
    when (target) {
        is NotificationTarget.Application -> { switchTo(Tab.PANEL); navigate("$panel-$PANEL_APPLICATION/${target.applicationId}") { launchSingleTop = true } }
        is NotificationTarget.Conversation -> {
            switchTo(Tab.PANEL)
            val id = target.conversationId
            navigate(if (id != null) "$panel-$PANEL_CONVERSATION/$id" else "$panel-$PANEL_PAGE/${com.kursbul.app.feature.panel.PanelPage.MESSAGES.name}") { launchSingleTop = true }
        }
        is NotificationTarget.CourseMembers -> {
            switchTo(Tab.PANEL)
            navigate("$panel-$PANEL_COURSE/${target.courseId}?tab=${com.kursbul.app.feature.panel.courses.CourseTab.MEMBERS.name}") { launchSingleTop = true }
        }
        // A public course page (a match): the kurum side browses it under Kurs ara.
        is NotificationTarget.Course -> { switchTo(Tab.FIND); navigate("${Tab.FIND.route}-$COURSE/${target.courseId}") { launchSingleTop = true } }
        NotificationTarget.MyCourses, is NotificationTarget.Space -> Unit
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
    onOpenBlocked: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenPage: (String) -> Unit,
    onFindCourses: () -> Unit,
    onOpenKurumNotification: (NotificationTarget) -> Unit = {},
) {
    when (tab) {
        Tab.EXPLORE -> SearchScreen(onOpenCourse = onOpenCourse, userId = userId, onOpenNotifications = onOpenNotifications)
        Tab.FIND -> SearchScreen(onOpenCourse = onOpenCourse, userId = userId)
        // Kurum side (owner 2026-12-23): the same list as the user's bell page, as a tab; its rows open the panel pages (web, manager side).
        Tab.NOTIFICATIONS -> if (account != null) NotificationsPage(accountId = account.id, onBack = null, onOpen = onOpenKurumNotification, userSide = false)
        Tab.MY_COURSES -> if (account == null) Prompt(R.string.tab_my_courses, R.string.prompt_my_courses, onSignIn, onSignUp) else MyCoursesScreen(
            account = account,
            onOpenNotifications = onOpenNotifications,
            onOpenSpace = { onOpenPage("$SPACE/$it") },
            onJoin = { onOpenPage(JOIN) },
            onFindCourses = onFindCourses,
        )
        Tab.APPLICATIONS -> if (account == null) Prompt(R.string.tab_applications, R.string.prompt_applications, onSignIn, onSignUp) else if (userId != null) ApplicationsScreen(userId, onOpenApplication, onFindCourses, onOpenNotifications)
        Tab.MESSAGES -> if (account == null) Prompt(R.string.tab_messages, R.string.prompt_messages, onSignIn, onSignUp) else if (userId != null) MessagesScreen(userId, onOpenConversation, onFindCourses, onOpenNotifications)
        Tab.PROFILE -> if (account == null) Prompt(R.string.tab_profile, R.string.prompt_profile, onSignIn, onSignUp) else ProfileScreen(
            account, onSignOut, onOpenSaved, onOpenSessions, onOpenBlocked,
            onOpenSecurity = { onOpenPage(SECURITY) },
            onOpenLogins = { onOpenPage(LOGINS) },
            onOpenNotifications = { onOpenPage(PREFS) },
            onOpenInterests = { onOpenPage(INTERESTS) },
            onOpenData = { onOpenPage(DATA) },
            onOpenInbox = onOpenNotifications,
        )
        Tab.PANEL -> PanelScreen(onOpen = { page -> onOpenPage("$PANEL_PAGE/${page.name}") }, onOpenCourse = { onOpenPage("$PANEL_COURSE/$it") }, onOpenTryouts = { onOpenPage("$PANEL_PAGE/${PanelPage.APPLICATIONS.name}?status=TRYOUT_PENDING") })
    }
}

@Composable
private fun Prompt(@StringRes title: Int, @StringRes text: Int, onSignIn: () -> Unit, onSignUp: () -> Unit) {
    SignInPrompt(stringResource(title), stringResource(text), onSignIn, onSignUp)
}

private const val COURSE = "course"
private const val PROVIDER = "provider"
private const val PANEL_PAGE = "page"
private const val PANEL_COURSE = "pcourse"
private val DUES_TAB = com.kursbul.app.feature.panel.courses.CourseTab.DUES.name
private const val PANEL_COURSE_NEW = "pcourse-new"
private const val PANEL_COURSE_EDIT = "pcourse-edit"
private const val PANEL_APPLICATION = "papp"
private const val PANEL_STUDENT = "pstudent"
private const val PANEL_STUDENT_NEW = "pstudent-new"
private const val PANEL_EQUIPMENT = "pequipment"
private const val PANEL_EQUIPMENT_IMPORT = "pequipimport"
private const val PANEL_EQUIPMENT_OVERDUE = "pequipoverdue"
private const val PANEL_CONVERSATION = "pconversation"

/** The saved-state key the Malzeme page reads: it goes up when an item page changed something. */
private const val EQUIPMENT_REFRESH = "equipment-refresh"

/** The saved-state key the Öğrenciler page reads: it goes up when a student page saved something. */
private const val STUDENTS_REFRESH = "students-refresh"

/** The saved-state key a page sets on the course page it opens (created, saved, duplicated). */
private const val COURSE_NOTICE = "course-notice"
private const val NOTIFICATIONS = "notifications"
private const val SAVED = "saved"
private const val SESSIONS = "sessions"
private const val APPLY = "apply"
private const val APPLICATION = "application"
private const val SPACE = "space"
private const val JOIN = "join"
private const val CONVERSATION = "conversation"
private const val NEW = "new"
private const val BLOCKED = "blocked"
private const val SECURITY = "security"
private const val LOGINS = "logins"
private const val PREFS = "notification-settings"
private const val INTERESTS = "interests"
private const val DATA = "data"
