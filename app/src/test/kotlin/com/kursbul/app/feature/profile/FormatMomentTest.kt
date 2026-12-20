package com.kursbul.app.feature.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class FormatMomentTest {
    private val moment = Instant.parse("2026-12-20T11:30:00Z")

    @Test
    fun aMissingMomentIsNothing() {
        assertNull(formatMoment(null, Locale.forLanguageTag("tr")))
    }

    @Test
    fun theMomentIsShownInTheDevicesZoneAndTheAppsLanguage() {
        val tr = formatMoment(moment, Locale.forLanguageTag("tr"), ZoneId.of("Europe/Istanbul"))!!
        val en = formatMoment(moment, Locale.forLanguageTag("en"), ZoneId.of("Europe/Istanbul"))!!
        assertEquals(true, tr.contains("Ara") && tr.contains("14:30"))
        assertEquals(true, en.contains("Dec") && en.contains("14:30") || en.contains("2:30"))
    }
}
