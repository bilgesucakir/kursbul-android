package com.kursbul.app.ui

import com.kursbul.app.ui.components.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class InitialsTest {
    private val tr = Locale.forLanguageTag("tr-TR")

    @Test
    fun twoWordsGiveTwoCapitals() {
        assertEquals("MS", initialsOf("Moda Spor Kulübü", tr))
    }

    @Test
    fun oneWordGivesOneAndTurkishDottedIKeepsItsDot() {
        assertEquals("İ", initialsOf("istanbul", tr))
        assertEquals("A", initialsOf("  akademi ", tr))
    }

    @Test
    fun aSeparatorIsNotAWord() {
        // the demo kurum names: "Demo · ..." showed "D·"
        assertEquals("DÇ", initialsOf("Demo · Çankaya Sanat ve Müzik Atölyesi", tr))
        assertEquals("KV", initialsOf("- Kadıköy & Voleybol", tr))
    }

    @Test
    fun anEmptyNameGivesNothing() {
        assertEquals("", initialsOf("   ", tr))
    }
}
