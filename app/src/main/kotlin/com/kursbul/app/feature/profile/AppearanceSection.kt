package com.kursbul.app.feature.profile

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.platform.AppearanceStore
import com.kursbul.app.ui.components.ChoiceTiles
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.core.prefs.LanguageChoice
import com.kursbul.core.prefs.ThemeChoice

/**
 * Görünüm (the web `AppearanceSection`; the card heading comes from the page): Dil (Türkçe / English) and Tema (Cihaz / Koyu / Açık) as segmented buttons. Both are saved on the device
 * and applied at once; Cihaz follows the system dark mode. The language reaches the whole app through the system's per-app language (Android 13
 * and up) or a screen restart (older).
 */
@Composable
fun AppearanceSection(modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val activity = LocalActivity.current
    val appearance by container.appearance.state.collectAsStateWithLifecycle()
    val language = AppearanceStore.currentLanguage(context, appearance.language)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        ChoiceTiles(
            label = stringResource(R.string.appearance_language),
            options = listOf(LanguageChoice.TR to stringResource(R.string.language_tr), LanguageChoice.EN to stringResource(R.string.language_en)),
            selected = language,
            onSelect = { choice ->
                if (choice != language) {
                    container.appearance.setLanguage(choice)
                    if (!AppearanceStore.applyLanguage(context, choice)) activity?.recreate()
                }
            },
        )
        ChoiceTiles(
            label = stringResource(R.string.appearance_theme),
            options = listOf(
                ThemeChoice.DEVICE to stringResource(R.string.theme_device),
                ThemeChoice.DARK to stringResource(R.string.theme_dark),
                ThemeChoice.LIGHT to stringResource(R.string.theme_light),
            ),
            selected = appearance.theme,
            onSelect = container.appearance::setTheme,
        )
    }
}
