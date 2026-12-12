package com.kursbul.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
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
import com.kursbul.app.session.AppState
import com.kursbul.app.ui.toErrorText

/** Destinations above the tabs. The tabs ([MAIN]) are the start; the auth screens are full screens on top of them. */
object Routes {
    const val MAIN = "main"
    const val SIGN_IN = "sign_in"
    const val SIGN_UP = "sign_up"
    const val FORGOT = "forgot_password"
    const val SOCIAL_SIGNUP = "social_signup"
}

/**
 * The root of the app. The tabs are always there (signed out the user tabs, signed in the side of the account); sign in,
 * sign up, forgot password and the social sign-up form are full-screen destinations above them (the system back returns).
 * The screens that must come first (splash, admin message, verify email, legal update, start failure) are drawn over all
 * of it and hide it from screen readers.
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

    // A sign-in worked: the auth screens go, back to the tabs (a gate screen, if any, is drawn over them).
    LaunchedEffect(signedIn) {
        if (signedIn) nav.popBackStack(Routes.MAIN, inclusive = false)
    }

    // The end of Apple sign-in arrived (App Link): the sign-in screen takes it. Nobody to take it when already signed in.
    LaunchedEffect(applePending, state, route) {
        if (applePending == null) return@LaunchedEffect
        if (signedIn) {
            container.appleReturns.clear()
        } else if (state is AppState.SignedOut && route != Routes.SIGN_IN) {
            nav.navigate(Routes.SIGN_IN) { launchSingleTop = true }
        }
    }

    val gated = state !is AppState.SignedOut && state !is AppState.Ready
    val account = (state as? AppState.Ready)?.account
    val side = (state as? AppState.Ready)?.side ?: Side.USER

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().then(if (gated) Modifier.clearAndSetSemantics { } else Modifier)) {
            NavHost(navController = nav, startDestination = Routes.MAIN) {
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
                        onSignUp = {
                            nav.navigate(Routes.SIGN_UP) {
                                popUpTo(Routes.SIGN_IN) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onSocialSignup = { nav.navigate(Routes.SOCIAL_SIGNUP) { launchSingleTop = true } },
                    )
                }
                composable(Routes.SIGN_UP) {
                    RegisterScreen(
                        onSignIn = {
                            nav.navigate(Routes.SIGN_IN) {
                                popUpTo(Routes.SIGN_UP) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(Routes.FORGOT) { ForgotPasswordScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.SOCIAL_SIGNUP) { SocialSignupScreen(onBack = { nav.popBackStack() }) }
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
