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
        assertEquals(120050L, CourseFormRules.parseDecimal2("1.200,50"))
        assertEquals(120000L, CourseFormRules.parseDecimal2("1.200"))
        assertEquals(PricePreview(1900.0, 1615.0), CourseFormRules.pricePreview(ready.copy(discountChoice = DiscountChoice.PERCENT, discountValue = "15")))
        assertEquals(null, CourseFormRules.pricePreview(ready.copy(discountChoice = DiscountChoice.AMOUNT, discountValue = "1900")))
        val e = CourseFormRules.validate(ready.copy(discountChoice = DiscountChoice.PERCENT, discountValue = "100"))
        assertEquals(Code.PERCENT_RANGE, e["discountValue"]?.code)
    }

    @Test
    fun everyNumberSaysWhatIsWrongWithIt() {
        fun price(v: String) = CourseFormRules.validate(ready.copy(priceAmount = v))["price"]?.code
        for (v in listOf("", "0", "0,00", "-5", "abc", "1,2,3")) assertEquals(Code.PRICE_REQUIRED, price(v), v)
        for (v in listOf("1000000,01", "1000000000", "10000000000", "1.000.000.000", "1000001")) assertEquals(Code.AMOUNT_TOO_LARGE, price(v), v)
        for (v in listOf("12,345", "0,001")) assertEquals(Code.AMOUNT_DECIMALS, price(v), v)
        for (v in listOf("1", "0,5", "1.200", "1.200,50", "1000000", "1.000.000", "1500 TL")) assertEquals(null, price(v), v)

        fun discount(c: DiscountChoice, v: String) = CourseFormRules.validate(ready.copy(discountChoice = c, discountValue = v))["discountValue"]?.code
        assertEquals(Code.AMOUNT_REQUIRED, discount(DiscountChoice.AMOUNT, ""))
        assertEquals(Code.PRICE_REQUIRED, discount(DiscountChoice.AMOUNT, "0"))
        assertEquals(Code.AMOUNT_TOO_LARGE, discount(DiscountChoice.AMOUNT, "10000000000"))
        assertEquals(Code.AMOUNT_BELOW_PRICE, discount(DiscountChoice.AMOUNT, "1900"))
        assertEquals(Code.AMOUNT_DECIMALS, discount(DiscountChoice.PERCENT, "10,555"))
        for (v in listOf("0", "-1", "100", "10000000000")) assertEquals(Code.PERCENT_RANGE, discount(DiscountChoice.PERCENT, v), v)

        for (v in listOf("0", "-1", "201", "1,5")) assertEquals(Code.WHOLE_NUMBER, CourseFormRules.validate(ready.copy(instructorCount = v))["instructorCount"]?.code, v)
        for (v in listOf("", "1", "200")) assertEquals(null, CourseFormRules.validate(ready.copy(instructorCount = v))["instructorCount"], v)
        for (v in listOf("0", "-1", "100001")) assertEquals(Code.WHOLE_NUMBER, CourseFormRules.validate(ready.copy(capacity = v))["capacity"]?.code, v)
    }

    @Test
    fun theApproximateCostIsTextButItsAmountIsChecked() {
        val f = ready.copy(equipmentNeeded = true, equipmentProvided = true)
        fun cost(v: String) = CourseFormRules.validate(f.copy(equipmentCostNote = v))["equipmentCostNote"]?.code
        for (v in listOf("", "3000", "3.000 TL", "Satın almak için yaklaşık 3000 TL.", "1.500-2.000 TL", "Fiyatı değişir")) assertEquals(null, cost(v), v)
        for (v in listOf("0", "0 TL", "-5")) assertEquals(Code.PRICE_REQUIRED, cost(v), v)
        for (v in listOf("1000000000", "1 000 000 000 TL", "Yaklaşık 1.000.000.000 TL")) assertEquals(Code.AMOUNT_TOO_LARGE, cost(v), v)
        assertEquals(Code.AMOUNT_DECIMALS, cost("10,555"))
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
