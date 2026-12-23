package com.kursbul.core.panel

import com.kursbul.core.model.CourseDisabilityApproach
import com.kursbul.core.model.CourseGender
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.model.LocationMode
import com.kursbul.core.model.PeriodType
import com.kursbul.core.model.ProviderType
import com.kursbul.core.panel.FormProblem.Code
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertTrue
import org.junit.Test

/** The course form follows web src/panel/courseForm.ts: the same checks, type rules, money and request. */
class CourseFormTest {
    private val ready = CourseForm(
        type = CourseType.SPORTS,
        lessonFormat = LessonFormat.GROUP,
        name = "Voleybol",
        branch = "12",
        locationMode = LocationMode.ONLINE,
        ageMin = "8",
        disabilityApproach = CourseDisabilityApproach.STANDARD,
        periodType = PeriodType.ALL_YEAR,
        slots = listOf(SlotForm(2, "17:30", "18:30")),
        free = false,
        priceAmount = "1900",
        billingPeriod = com.kursbul.core.model.BillingPeriod.MONTHLY,
        equipmentNeeded = false,
        hasOtherFees = false,
    )

    @Test
    fun anEmptyFormNamesEveryRequiredAnswer() {
        val e = CourseFormRules.validate(CourseForm())
        for (key in listOf("type", "lessonFormat", "name", "locationMode", "disabilityApproach", "periodType", "slot.0", "free", "equipment", "otherFees")) {
            assertTrue(key in e, key)
        }
        assertTrue(CourseFormRules.validate(ready).isEmpty())
    }

    @Test
    fun slotsMustBeInOrderAndNotOverlapOnOneDay() {
        val e = CourseFormRules.validateSlots(
            listOf(SlotForm(1, "10:00", "11:00"), SlotForm(1, "10:30", "11:00"), SlotForm(1, "11:00", "12:00"), SlotForm(2, "12:00", "11:00")),
        )
        assertEquals(Code.SLOT_OVERLAP, e["slot.1"]?.code)
        assertFalse("slot.2" in e) // back to back is fine
        assertEquals(Code.SLOT_ORDER, e["slot.3"]?.code)
    }

    @Test
    fun moneyAndDiscountsRoundAsTheApi() {
        assertEquals(120050L, CourseFormRules.parseDecimal2("1200,5"))
        assertEquals(null, CourseFormRules.parseDecimal2("1.200,50"))
        assertEquals(PricePreview(1900.0, 1615.0), CourseFormRules.pricePreview(ready.copy(discountChoice = DiscountChoice.PERCENT, discountValue = "15")))
        assertEquals(null, CourseFormRules.pricePreview(ready.copy(discountChoice = DiscountChoice.AMOUNT, discountValue = "1900")))
        val e = CourseFormRules.validate(ready.copy(discountChoice = DiscountChoice.PERCENT, discountValue = "100"))
        assertEquals(Code.PERCENT_RANGE, e["discountValue"]?.code)
    }

    @Test
    fun changingTheTypeClearsWhatBelongsToTheOldOne() {
        val sports = ready.copy(gender = CourseGender.FEMALE, para = true, subBranchIds = listOf(3))
        val edu = CourseFormRules.changeType(sports, CourseType.EDUCATION)
        assertEquals("", edu.branch)
        assertEquals(CourseGender.ALL, edu.gender)
        assertFalse(edu.para)
        assertEquals("", edu.ageMin)
        assertEquals(Code.GRADES_REQUIRED, CourseFormRules.validate(edu)["grades"]?.code)
        assertEquals(listOf(LocationMode.VENUE, LocationMode.ONLINE), CourseFormRules.allowedLocationModes(ProviderType.CLUB))
        assertEquals(5, CourseFormRules.allowedLocationModes(ProviderType.INDIVIDUAL).size)
    }

    @Test
    fun theRequestSendsOnlyWhatTheTypeAllows() {
        val r = CourseFormRules.toRequest(ready.copy(gradeMin = 3, version = 7, discountChoice = DiscountChoice.PERCENT, discountValue = "10,5"))
        assertEquals(null, r.gradeMin)
        assertEquals(12, r.branchId)
        assertEquals(1900.0, r.priceAmount)
        assertEquals(10.5, r.discountValue)
        assertEquals(7, r.version)
        val free = CourseFormRules.toRequest(CourseFormRules.changeFree(ready, true))
        assertEquals(null, free.priceAmount)
        assertEquals(null, free.billingPeriod)
        assertEquals("discountValue", CourseFormRules.fieldForCode("INVALID_DISCOUNT"))
        assertEquals(CourseFormTab.SCHEDULE, CourseFormRules.firstTabWithErrors(mapOf("slot.0" to FormProblem(Code.SLOT_TIMES))))
    }

    /** KursbulJson leaves defaults out; the API needs gender, and a PUT must send empty lists to clear them. */
    @Test
    fun theRequestBodySendsDefaultedFields() {
        val json = com.kursbul.core.api.KursbulJson.encodeToString(CourseRequest.serializer(), CourseFormRules.toRequest(ready))
        for (part in listOf("\"gender\":\"ALL\"", "\"currency\":\"TRY\"", "\"subBranchIds\":[]", "\"otherFees\":[]", "\"para\":false", "\"scheduleSlots\":[")) {
            assertTrue(part in json, part)
        }
    }
}
