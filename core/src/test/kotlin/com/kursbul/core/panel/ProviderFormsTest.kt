package com.kursbul.core.panel

import com.kursbul.core.api.ProviderDetail
import com.kursbul.core.model.ProviderType
import com.kursbul.core.model.WorkingDay
import com.kursbul.core.model.WorkingHours
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderFormsTest {
    private fun wh(vararg open: Int, opens: String = "09:00:00", closes: String = "18:00:00") =
        WorkingHours(Hours.DAYS.mapIndexed { i, d -> if (i in open) WorkingDay(d, true, opens, closes) else WorkingDay(d, false) }, true)

    @Test
    fun hoursModes() {
        assertEquals(Hours.Mode.WEEKDAYS, Hours.fromApi(wh(0, 1, 2, 3, 4)).mode)
        assertEquals(Hours.Mode.WEEKEND, Hours.fromApi(wh(5, 6)).mode)
        assertEquals(Hours.Mode.EVERY_DAY, Hours.fromApi(wh(0, 1, 2, 3, 4, 5, 6)).mode)
        assertEquals(Hours.Mode.CUSTOM, Hours.fromApi(wh(0, 2)).mode)
        assertFalse(Hours.fromApi(null).enabled)
        val f = Hours.fromApi(wh(0, 1, 2, 3, 4))
        assertEquals(Hours.Range("09:00", "18:00"), f.range)
        val custom = Hours.changeMode(f, Hours.Mode.CUSTOM)
        assertEquals(listOf(true, true, true, true, true, false, false), custom.days.map { it.open })
        assertEquals(mapOf("range" to Hours.Problem.ORDER), Hours.validate(f.copy(range = Hours.Range("18:00", "09:00"))))
    }

    @Test
    fun createChecksOnlyItsOwnFieldsAndSendsNoVersion() {
        val f = ProviderForms.Form(name = " Kulüp ", email = "Bilgi@Kulup.com", website = "ftp://x")
        assertTrue(ProviderForms.validateNew(f).isEmpty())
        assertEquals(setOf("name", "phone", "email"), ProviderForms.validateNew(ProviderForms.Form()).keys)
        val body = ProviderForms.createRequest(f)
        assertFalse("version" in body)
        assertFalse("monthlySummaryEmail" in body)
        assertEquals("\"Kulüp\"", body["name"].toString())
        assertEquals("\"bilgi@kulup.com\"", body["email"].toString())
    }

    @Test
    fun validation() {
        val ok = ProviderForms.Form(name = "Kulüp", phone = "0212")
        assertTrue(ProviderForms.validate(ok).isEmpty())
        val e = ProviderForms.validate(ProviderForms.Form(name = " ", website = "ftp://x", ageMin = "10", ageMax = "5", works = true))
        assertEquals(FormProblem(FormProblem.Code.REQUIRED), e["name"])
        assertEquals(FormProblem(FormProblem.Code.CONTACT_REQUIRED), e["phone"])
        assertEquals(FormProblem(FormProblem.Code.URL_INVALID), e["website"])
        assertEquals(FormProblem(FormProblem.Code.AGE_RANGE), e["ageMax"])
        assertEquals(FormProblem(FormProblem.Code.APPROACH_REQUIRED), e["approach"])
        assertTrue(ProviderForms.isValidUrl("https://kulup.com/a"))
        assertFalse(ProviderForms.isValidUrl("https://user:pw@kulup.com"))
    }

    @Test
    fun requestIsAFullReplace() {
        val p = ProviderDetail(id = "p", version = 3, providerType = ProviderType.INDIVIDUAL, name = "Ali", email = "ALI@X.COM", worksWithDisabilities = false, disabilityTypes = listOf("VISUAL"))
        val body = ProviderForms.request(ProviderForms.fromProvider(p), 3, "STAFF")
        assertEquals(JsonNull, body["description"])
        assertEquals("ali@x.com", body["email"]!!.jsonPrimitive.content)
        assertEquals(0, body["disabilityTypes"]!!.jsonArray.size)
        assertEquals(0, body["keyPeople"]!!.jsonArray.size)
        assertFalse("workingHours" in body)
        assertFalse("monthlySummaryEmail" in body)
        val owner = ProviderForms.request(ProviderForms.fromProvider(p).copy(hours = Hours.start(Hours.Form())), 3, "OWNER")
        assertEquals(7, owner["workingHours"]!!.jsonObject["days"]!!.jsonArray.size)
        assertTrue("monthlySummaryEmail" in owner)
    }
}
