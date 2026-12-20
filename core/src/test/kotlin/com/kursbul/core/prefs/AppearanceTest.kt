package com.kursbul.core.prefs

import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test

class AppearanceTest {
    @Test
    fun deviceFollowsTheSystemAndTheOthersForceIt() {
        assertTrue(ThemeChoice.DEVICE.isDark(true))
        assertFalse(ThemeChoice.DEVICE.isDark(false))
        assertTrue(ThemeChoice.DARK.isDark(false))
        assertFalse(ThemeChoice.LIGHT.isDark(true))
    }

    @Test
    fun aStoredThemeRoundTripsAndAnythingElseIsDevice() {
        for (choice in ThemeChoice.entries) assertEquals(choice, ThemeChoice.fromStored(choice.stored))
        assertEquals(ThemeChoice.DEVICE, ThemeChoice.fromStored(null))
        assertEquals(ThemeChoice.DEVICE, ThemeChoice.fromStored("purple"))
    }

    @Test
    fun theLanguageReadsTagsAndFallsBackToTheDeviceThenTurkish() {
        assertEquals(LanguageChoice.TR, LanguageChoice.fromTag("tr-TR"))
        assertEquals(LanguageChoice.EN, LanguageChoice.fromTag("en_GB"))
        assertNull(LanguageChoice.fromTag("de"))
        assertNull(LanguageChoice.fromTag(null))
        assertEquals(LanguageChoice.EN, LanguageChoice.resolve("en", "tr"))
        assertEquals(LanguageChoice.EN, LanguageChoice.resolve(null, "en-US"))
        assertEquals(LanguageChoice.TR, LanguageChoice.resolve(null, "de-DE"))
        assertEquals(LanguageChoice.TR, LanguageChoice.resolve("xx", null))
    }
}
