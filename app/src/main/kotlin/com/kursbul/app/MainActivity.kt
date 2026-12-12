package com.kursbul.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.ui.navigation.KursbulRoot
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.auth.AppleAuthorize
import com.kursbul.core.auth.AppleReturn

/** singleTop (manifest): the Apple sign-in App Link arrives here, in [onCreate] or [onNewIntent]. */
class MainActivity : ComponentActivity() {
    private val container: AppContainer get() = (application as KursbulApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a rotation the same intent is delivered again: only a fresh start reads it.
        if (savedInstanceState == null) offerAppleReturn(intent)
        setContent {
            KursbulTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    KursbulRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerAppleReturn(intent)
    }

    /** Hands the end of Apple sign-in to the sign-in screen. The address holds a one-time code: never logged. */
    private fun offerAppleReturn(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val link = intent.dataString ?: return
        if (AppleAuthorize.parseReturn(link) != AppleReturn.Invalid) container.appleReturns.offer(link)
    }
}
