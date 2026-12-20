package com.kursbul.core.prefs

/** Tema: Cihaz follows the system dark mode, Koyu and Açık force one (the web `theme.ts`). */
public enum class ThemeChoice(public val stored: String) {
    DEVICE("device"),
    DARK("dark"),
    LIGHT("light"),
    ;

    /** Is the dark palette used, given what the system says? */
    public fun isDark(systemDark: Boolean): Boolean = when (this) {
        DEVICE -> systemDark
        DARK -> true
        LIGHT -> false
    }

    public companion object {
        /** An unknown or missing stored value means Cihaz (today's behaviour). */
        public fun fromStored(value: String?): ThemeChoice = entries.firstOrNull { it.stored == value } ?: DEVICE
    }
}

/** Dil: Türkçe or English. */
public enum class LanguageChoice(public val tag: String) {
    TR("tr"),
    EN("en"),
    ;

    public companion object {
        /** A stored value or a locale tag such as `tr-TR`; anything else is null. */
        public fun fromTag(tag: String?): LanguageChoice? {
            val language = tag?.substringBefore('-')?.substringBefore('_')?.lowercase()
            return entries.firstOrNull { it.tag == language }
        }

        /** The saved choice, else the device language when the app has it, else Türkçe (the main language). */
        public fun resolve(stored: String?, deviceTag: String?): LanguageChoice = fromTag(stored) ?: fromTag(deviceTag) ?: TR
    }
}

/** What the Görünüm section keeps on the device. */
public data class Appearance(val theme: ThemeChoice = ThemeChoice.DEVICE, val language: LanguageChoice? = null)
