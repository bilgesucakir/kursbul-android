package com.kursbul.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kursbul.app.feature.auth.AdminAccountScreen
import com.kursbul.app.feature.auth.ForgotPasswordScreen
import com.kursbul.app.feature.auth.LegalUpdateScreen
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.feature.auth.RegisterScreen
import com.kursbul.app.feature.auth.SignInScreen
import com.kursbul.app.feature.auth.SocialSignupScreen
import com.kursbul.app.feature.auth.SplashScreen
import com.kursbul.app.feature.auth.StartFailedScreen
import com.kursbul.app.feature.auth.VerifyEmailScreen
import com.kursbul.app.feature.search.CourseScreen
import com.kursbul.app.feature.search.GuestMode
import com.kursbul.app.feature.search.ProviderScreen
import com.kursbul.app.feature.search.SearchScreen
import com.kursbul.app.session.AppState
import com.kursbul.app.ui.toErrorText

/**
 * Destinations of the root graph. A signed-out person starts on [SIGN_IN] (no tabs, no bottom bar); the tabs ([MAIN]) come only after
 * a sign-in. "Kurslara göz at" opens the guest search ([GUEST_SEARCH]) over the sign-in screen, and from there the public course and
 * kurum pages ([GUEST_COURSE], [GUEST_PROVIDER]); all of them are full screens without a bottom bar.
 */
object Routes {
    const val MAIN = "main"
    const val SIGN_IN = "sign_in"
    const val SIGN_UP = "sign_up"
    const val FORGOT = "forgot_password"
    const val SOCIAL_SIGNUP = "social_signup"
    const val GUEST_SEARCH = "guest_search"
    const val GUEST_COURSE = "guest_course/{id}"
    const val GUEST_PROVIDER = "guest_provider/{id}"

    fun guestCourse(id: String) = "guest_course/$id"

    fun guestProvider(id: String) = "guest_provider/$id"
}

/** Which route the app starts on once the session is known: signed out starts on sign-in, everyone else on the tabs. */
internal fun startRoute(state: AppState): String = if (state is AppState.SignedOut) Routes.SIGN_IN else Routes.MAIN

private fun NavHostController.currentRoute(): String? = currentBackStackEntry?.destination?.route

/**
 * The root of the app. Signed out it is the sign-in screen (with sign-up, forgot password, the social sign-up form and the guest search as
 * full screens above it); signed in it is the tabs of the account's side. The screens that must come first (splash, admin message, verify
 * email, legal update, start failure) are drawn over all of it and hide it from screen readers.
 */
@Composable
fun KursbulRoot() {
    val container = LocalAppContainer.current
    val manager = container.sessionManager
    val state by manager.state.collectAsStateWithLifecycle()
    val applePending by container.appleReturns.pending.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    val signedIn = state is AppState.Ready || state is AppState.Admin || state is AppState.NeedsVerification || state is AppState.NeedsLegal

    // A sign-in worked: every screen of the signed-out side goes (sign-in, guest pages), the tabs are the only screen left.
    LaunchedEffect(signedIn) {
        if (signedIn && nav.currentRoute() != null && nav.currentRoute() != Routes.MAIN) {
            nav.navigate(Routes.MAIN) {
                popUpTo(nav.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
    // Signed out from the tabs (sign-out, or a session the API ended): back to the sign-in screen, nothing to go back to.
    LaunchedEffect(state is AppState.SignedOut) {
        if (state is AppState.SignedOut && nav.currentRoute() == Routes.MAIN) {
            nav.navigate(Routes.SIGN_IN) {
                popUpTo(nav.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    // The end of Apple sign-in arrived (App Link): the sign-in screen takes it. Nobody to take it when already signed in.
    LaunchedEffect(applePending, state, route) {
        if (applePending == null) return@LaunchedEffect
        if (signedIn) {
            container.appleReturns.clear()
        } else if (state is AppState.SignedOut && route != null && route != Routes.SIGN_IN) {
            if (!nav.popBackStack(Routes.SIGN_IN, inclusive = false)) nav.navigate(Routes.SIGN_IN) { launchSingleTop = true }
        }
    }

    val gated = state !is AppState.SignedOut && state !is AppState.Ready
    val account = (state as? AppState.Ready)?.account
    val side = (state as? AppState.Ready)?.side ?: Side.USER

    // What a signed-out person does on the public pages: Giriş yap goes back to the sign-in screen, Kapat closes Ara.
    val guest = remember(nav) {
        GuestMode(
            onSignIn = { nav.popBackStack(Routes.SIGN_IN, inclusive = false) },
            onClose = { nav.popBackStack() },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().then(if (gated) Modifier.clearAndSetSemantics { } else Modifier)) {
            // The graph is built once the session is known, so a signed-out start never shows the tabs for a moment.
            val resolved = state !is AppState.Starting
            val start = remember(resolved) { startRoute(state) }
            if (resolved) {
                NavHost(navController = nav, startDestination = start) {
                    composable(Routes.MAIN) {
                        KursbulAppShell(
                            side = side,
                            account = account,
                            onSignIn = { nav.navigate(Routes.SIGN_IN) { launchSingleTop = true } },
                            onSignUp = { nav.navigate(Routes.SIGN_UP) { launchSingleTop = true } },
                            onSignOut = manager::signOut,
                        )
                    }
                    composable(Routes.SIGN_IN) {
                        SignInScreen(
                            onForgot = { nav.navigate(Routes.FORGOT) { launchSingleTop = true } },
                            onSignUp = { nav.navigate(Routes.SIGN_UP) { launchSingleTop = true } },
                            onSocialSignup = { nav.navigate(Routes.SOCIAL_SIGNUP) { launchSingleTop = true } },
                            onBrowse = { nav.navigate(Routes.GUEST_SEARCH) { launchSingleTop = true } },
                        )
                    }
                    composable(Routes.SIGN_UP) {
                        RegisterScreen(onSignIn = { if (!nav.popBackStack(Routes.SIGN_IN, inclusive = false)) nav.navigate(Routes.SIGN_IN) })
                    }
                    composable(Routes.FORGOT) { ForgotPasswordScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.SOCIAL_SIGNUP) { SocialSignupScreen(onBack = { nav.popBackStack() }) }
                    composable(Routes.GUEST_SEARCH) {
                        SearchScreen(onOpenCourse = { nav.navigate(Routes.guestCourse(it)) { launchSingleTop = true } }, guest = guest)
                    }
                    composable(Routes.GUEST_COURSE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                        CourseScreen(
                            courseId = backStack.arguments?.getString("id").orEmpty(),
                            guest = guest,
                            onBack = { nav.popBackStack() },
                            onOpenProvider = { nav.navigate(Routes.guestProvider(it)) { launchSingleTop = true } },
                        )
                    }
                    composable(Routes.GUEST_PROVIDER, arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                        ProviderScreen(
                            providerId = backStack.arguments?.getString("id").orEmpty(),
                            guest = guest,
                            onBack = { nav.popBackStack() },
                            onOpenCourse = { nav.navigate(Routes.guestCourse(it)) { launchSingleTop = true } },
                        )
                    }
                }
            }
        }
        when (val s = state) {
            AppState.Starting -> SplashScreen()
            is AppState.StartFailed -> StartFailedScreen(error = s.cause.toErrorText(), onRetry = manager::start, session = manager)
            is AppState.Admin -> AdminAccountScreen(manager)
            is AppState.NeedsVerification -> VerifyEmailScreen(s.account.id)
            is AppState.NeedsLegal -> LegalUpdateScreen(s.account.id)
            AppState.SignedOut, is AppState.Ready -> Unit
        }
    }
}
