package com.kursbul.core.api

import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderDetailTest {
    /**
     * The answer of `POST /providers` for a kurum with only a name and a phone: the API writes empty fields as null, `socialLinks` too. The app
     * could not read it, so the kurum was created but the page said "Bir şeyler ters gitti" (owner's phone test, 2026-12-29).
     */
    @Test
    fun aBrandNewKurumWithNullFieldsIsRead() {
        val p = KursbulJson.decodeFromString<ProviderDetail>(
            """{"id":"p1","version":0,"active":true,"monthlySummaryEmail":true,"providerType":"CLUB","name":"Deneme","description":null,
            "phone":"+902120000000","email":null,"website":null,"socialLinks":null,"workingHours":null,"workingHoursText":null,"ageMin":null,
            "ageMax":null,"activitiesText":null,"activeAthleteCount":null,"worksWithDisabilities":null,"disabilityApproach":null,
            "disabilityTypes":[],"disabilityOtherText":null,"staffExperienceText":null,"disabilityNotes":null,"keyPeople":[],
            "planCode":"DEFAULT","logo":null,"myRole":"OWNER","completeness":{"complete":false,"missing":["PRIMARY_LOCATION"]},
            "createdAt":null,"updatedAt":null}""",
        )
        assertEquals("p1", p.id)
        assertTrue(p.socialLinks.isEmpty())
    }
}
