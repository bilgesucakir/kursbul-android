package com.kursbul.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.kursbul.app.ui.components.StatusBarScrim
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.platform.AppearanceStore
import com.kursbul.app.ui.navigation.KursbulRoot
import com.kursbul.app.ui.theme.DarkKursbulColors
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.LightKursbulColors
import com.kursbul.core.auth.AppleAuthorize
import com.kursbul.core.auth.AppleReturn

/** singleTop (manifest): the Apple sign-in App Link arrives here, in [onCreate] or [onNewIntent]. */
class MainActivity : ComponentActivity() {
    private val container: AppContainer get() = (application as KursbulApp).container

    /** Below Android 13 the saved language is applied here, before anything is drawn. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppearanceStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The saved theme paints the window before the first Compose frame, so a forced Koyu or Açık does not flash.
        paintWindow(container.appearance.state.value.theme.isDark(isSystemDark()))
        super.onCreate(savedInstanceState)
        // After a rotation the same intent is delivered again: only a fresh start reads it.
        if (savedInstanceState == null) offerAppleReturn(intent)
        // A tapped push; its extras are taken once, so a rotation does not open the page again.
        container.pushTaps.offer(intent)
        setContent {
            val appearance by container.appearance.state.collectAsStateWithLifecycle()
            val dark = appearance.theme.isDark(isSystemInDarkTheme())
            DisposableEffect(dark) {
                paintWindow(dark)
                onDispose {}
            }
            KursbulTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    Box {
                        KursbulRoot()
                        StatusBarScrim(Modifier.align(Alignment.TopCenter))
                    }
                }
            }
        }
    }

    private fun isSystemDark(): Boolean =
        resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** The window colour behind the screens and the bar icons for the theme that is shown. */
    @Suppress("UseKtx")
    private fun paintWindow(dark: Boolean) {
        val bg = (if (dark) DarkKursbulColors else LightKursbulColors).bg.toArgb()
        window.setBackgroundDrawable(ColorDrawable(bg))
        // Every page starts with the navy band, so the status bar always gets light icons; the bottom bar follows the theme.
        val statusBar = SystemBarStyle.dark(Color.TRANSPARENT)
        val navigationBar = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = statusBar, navigationBarStyle = navigationBar)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerAppleReturn(intent)
        // A tapped push while the app is open (singleTop): its page opens like a Bildirimler row.
        container.pushTaps.offer(intent)
    }

    /** Hands the end of Apple sign-in to the sign-in screen. The address holds a one-time code: never logged. */
    private fun offerAppleReturn(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val link = intent.dataString ?: return
        if (AppleAuthorize.parseReturn(link) != AppleReturn.Invalid) container.appleReturns.offer(link)
    }
}
