package com.kursbul.app.platform

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kursbul.core.prefs.Appearance
import com.kursbul.core.prefs.LanguageChoice
import com.kursbul.core.prefs.ThemeChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Locale

private val Context.appearanceDataStore: DataStore<Preferences> by preferencesDataStore(name = "kursbul_appearance")

private val THEME_KEY = stringPreferencesKey("theme")
private val LANGUAGE_KEY = stringPreferencesKey("language")

/**
 * Görünüm: the theme (Cihaz / Koyu / Açık) and the language (Türkçe / English), kept in DataStore preferences on the device (no secrets in
 * there, so not the secure store). The first read is blocking and tiny, done before the first frame, so there is no flash of the wrong
 * theme or language. Language: [LocaleManager] on Android 13 and up (the system keeps it and restarts the screen); older versions get the
 * saved language through [wrap] in `attachBaseContext` and an activity recreate.
 */
class AppearanceStore(context: Context, private val scope: CoroutineScope) {
    private val dataStore = context.applicationContext.appearanceDataStore
    private val _state = MutableStateFlow(readNow(context))
    val state: StateFlow<Appearance> = _state.asStateFlow()

    fun setTheme(choice: ThemeChoice) {
        _state.value = _state.value.copy(theme = choice)
        scope.launch { dataStore.edit { it[THEME_KEY] = choice.stored } }
    }

    /** Saves the language; the caller applies it with [applyLanguage]. */
    fun setLanguage(choice: LanguageChoice) {
        _state.value = _state.value.copy(language = choice)
        // Written before returning: an older Android recreates the screen right away and reads it back in attachBaseContext.
        runBlocking { dataStore.edit { it[LANGUAGE_KEY] = choice.tag } }
    }

    companion object {
        /** One small blocking read. */
        fun readNow(context: Context): Appearance {
            val prefs = runBlocking { context.applicationContext.appearanceDataStore.data.first() }
            return Appearance(ThemeChoice.fromStored(prefs[THEME_KEY]), LanguageChoice.fromTag(prefs[LANGUAGE_KEY]))
        }

        /** The language the app shows now: the saved one, else the device's, else Türkçe. */
        fun currentLanguage(context: Context, saved: LanguageChoice?): LanguageChoice =
            LanguageChoice.resolve(saved?.tag, context.resources.configuration.locales[0]?.toLanguageTag())

        /** Below Android 13: the base context with the saved language, so every string and format follows it. */
        fun wrap(base: Context): Context {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
            val choice = readNow(base).language ?: return base
            val config = Configuration(base.resources.configuration)
            val locale = Locale.forLanguageTag(choice.tag)
            Locale.setDefault(locale)
            config.setLocales(LocaleList(locale))
            return base.createConfigurationContext(config)
        }

        /** Android 13 and up: set the app language through the system (it restarts the screen). Returns false when the caller must recreate itself. */
        fun applyLanguage(context: Context, choice: LanguageChoice): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
            context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(choice.tag)
            return true
        }
    }
}
