package com.kursbul.core.panel

import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.CourseDisabilityApproach
import com.kursbul.core.model.CourseGender
import com.kursbul.core.model.CourseLevel
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.DisabilityType
import com.kursbul.core.model.DiscountType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.model.LocationMode
import com.kursbul.core.model.PeriodType
import com.kursbul.core.model.ProviderCourse
import com.kursbul.core.model.ProviderType
import com.kursbul.core.model.ScheduleSlot
import com.kursbul.core.panel.FormProblem.Code
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/*
 * The course form (web src/panel/courseForm.ts, API docs 16 and 02): state <-> request, the type rules, the discount
 * arithmetic and the checks. Pure, no network. The API repeats every rule; these checks only save a round trip.
 * A field is named by a key ("name", "age", "slot.2"...); [CourseFormRules.tabOf] says which tab holds it.
 */

public object CourseLimits {
    public const val NAME: Int = 150
    public const val DESCRIPTION: Int = 5000
    public const val CUSTOM_BRANCH: Int = 80
    public const val SUB_BRANCHES: Int = 10
    public const val DISABILITY_OTHER: Int = 200
    public const val ADAPTATIONS: Int = 1000
    public const val HEALTH_WARNINGS: Int = 1000
    public const val PRICE_NOTES: Int = 300
    public const val EQUIPMENT_DESCRIPTION: Int = 500
    public const val EQUIPMENT_COST_NOTE: Int = 200
    public const val OTHER_FEE_NAME: Int = 80
    public const val OTHER_FEES: Int = 20
    public const val SLOTS: Int = 21
    public const val CAPACITY: Int = 100_000
    public const val INSTRUCTOR_COUNT: Int = 200

    /** The highest price and discount in TL, as for aidat (API doc 16). */
    public const val PRICE: Int = 1_000_000
    public const val INSTRUCTOR_NAMES: Int = 300

    /** 1 to 12 are school grades, 13 is university (API doc 16). */
    public const val UNIVERSITY_GRADE: Int = 13
}

/** One weekly lesson: day 1 = Monday ... 7 = Sunday, times "HH:mm" ("" while not chosen). */
public data class SlotForm(val day: Int = 1, val start: String = "", val end: String = "")

public enum class DiscountChoice { NONE, PERCENT, AMOUNT }

/**
 * Everything the kurum can type, as typed. Yes/no questions that must be answered start as null (web Tri '').
 * [branch] is a branch id as text, [OTHER_BRANCH] for a typed name, or "" for nothing chosen.
 */
public data class CourseForm(
    /** The version the form was loaded with; null for a new course. */
    val version: Int? = null,
    val type: CourseType? = null,
    val lessonFormat: LessonFormat? = null,
    val name: String = "",
    val description: String = "",
    val branch: String = "",
    val customBranchName: String = "",
    val subBranchIds: List<Int> = emptyList(),
    val para: Boolean = false,
    val locationMode: LocationMode? = null,
    val locationId: String = "",
    val gender: CourseGender = CourseGender.ALL,
    val ageMin: String = "",
    val ageMax: String = "",
    val allGradeLevels: Boolean = false,
    val gradeMin: Int? = null,
    val gradeMax: Int? = null,
    val level: CourseLevel? = null,
    val tryoutRequired: Boolean = false,
    val freeTrial: Boolean = false,
    val healthReportRequired: Boolean = false,
    val disabilityApproach: CourseDisabilityApproach? = null,
    val disabilityTypes: List<DisabilityType> = emptyList(),
    val disabilityOtherText: String = "",
    val adaptationsText: String = "",
    val companionAllowed: Boolean = false,
    val healthWarnings: String = "",
    val instructorCount: String = "",
    val instructorNames: String = "",
    val periodType: PeriodType? = null,
    /** "yyyy-MM-dd" or "". */
    val startDate: String = "",
    val endDate: String = "",
    val slots: List<SlotForm> = listOf(SlotForm()),
    val capacity: String = "",
    val free: Boolean? = null,
    val priceAmount: String = "",
    val billingPeriod: BillingPeriod? = null,
    val priceNotes: String = "",
    val discountChoice: DiscountChoice = DiscountChoice.NONE,
    val discountValue: String = "",
    val discountEndsAt: String = "",
    val equipmentNeeded: Boolean? = null,
    val equipmentProvided: Boolean = false,
    val equipmentBuy: Boolean = false,
    val equipmentRent: Boolean = false,
    val equipmentDescription: String = "",
    val equipmentCostNote: String = "",
    val hasOtherFees: Boolean? = null,
    val otherFees: List<String> = emptyList(),
) {
    public val sports: Boolean get() = type == CourseType.SPORTS

    /** Eğitim uses grades instead of ages. */
    public val usesGrades: Boolean get() = type == CourseType.EDUCATION

    /** The same input, whatever version it was loaded with: two forms with equal [input] hold the same answers. */
    public val input: CourseForm get() = copy(version = null)

    public companion object {
        public const val OTHER_BRANCH: String = "OTHER"
    }
}

/** Why a field is wrong, turned into words by the app. [n] and [m] fill in limits. [SERVER] carries the API code. */
public data class FormProblem(val code: Code, val n: Int = 0, val m: Int = 0, val apiCode: String? = null) {
    public enum class Code {
        REQUIRED, MAX_LENGTH, WHOLE_NUMBER, AGE_RANGE,
        APPROACH_REQUIRED, DISABILITY_TYPES_REQUIRED, DISABILITY_OTHER_REQUIRED,
        TYPE_REQUIRED, FORMAT_REQUIRED, BRANCH_REQUIRED, SUB_BRANCHES_MAX, PLACE_REQUIRED, VENUE_REQUIRED,
        GRADES_REQUIRED, GRADE_ORDER, AGE_MIN_REQUIRED,
        SLOTS_MIN, SLOTS_MAX, SLOT_TIMES, SLOT_ORDER, SLOT_OVERLAP,
        PERIOD_REQUIRED, DATES_REQUIRED, DATE_ORDER,
        FREE_REQUIRED, PRICE_REQUIRED, AMOUNT_TOO_LARGE, AMOUNT_DECIMALS, BILLING_REQUIRED, PERCENT_RANGE, AMOUNT_REQUIRED, AMOUNT_BELOW_PRICE,
        EQUIPMENT_REQUIRED, EQUIPMENT_METHOD, FEES_REQUIRED, FEES_NAMES, FEES_MAX,
        CONTACT_REQUIRED, EMAIL_INVALID, URL_INVALID, KEY_PEOPLE_MAX, HOURS_TIMES, HOURS_ORDER,
        DISTRICT_REQUIRED, NEIGHBORHOOD_REQUIRED, ADDRESS_FOR_EXACT, PIN_FOR_EXACT, ACCESSIBILITY_INCOMPLETE,
        SERVER,
    }
}

public enum class CourseFormTab { INFO, SCHEDULE }

/** What the course page will show: the full price struck through and the price after the discount. */
public data class PricePreview(val old: Double, val now: Double)

/** `POST /providers/{id}/courses` and `PUT .../courses/{courseId}` (API doc 16). Only what the type allows is filled in. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
public data class CourseRequest(
    val type: String,
    val lessonFormat: String,
    val name: String,
    val description: String? = null,
    val branchId: Int? = null,
    val customBranchName: String? = null,
    @EncodeDefault val subBranchIds: List<Int> = emptyList(),
    @EncodeDefault val para: Boolean = false,
    val locationMode: String,
    val locationId: String? = null,
    @EncodeDefault val gender: String = "ALL",
    val ageMin: Int? = null,
    val ageMax: Int? = null,
    val gradeMin: Int? = null,
    val gradeMax: Int? = null,
    @EncodeDefault val allGradeLevels: Boolean = false,
    val level: String? = null,
    @EncodeDefault val tryoutRequired: Boolean = false,
    @EncodeDefault val freeTrial: Boolean = false,
    val disabilityApproach: String,
    @EncodeDefault val disabilityTypes: List<String> = emptyList(),
    val disabilityOtherText: String? = null,
    val adaptationsText: String? = null,
    @EncodeDefault val companionAllowed: Boolean = false,
    val healthWarnings: String? = null,
    @EncodeDefault val healthReportRequired: Boolean = false,
    val periodType: String,
    val startDate: String? = null,
    val endDate: String? = null,
    @EncodeDefault val scheduleSlots: List<ScheduleSlot> = emptyList(),
    val free: Boolean,
    val priceAmount: Double? = null,
    @EncodeDefault val currency: String = "TRY",
    val billingPeriod: String? = null,
    val priceNotes: String? = null,
    val discountType: String? = null,
    val discountValue: Double? = null,
    val discountEndsAt: String? = null,
    val equipmentNeeded: Boolean,
    @EncodeDefault val equipmentProvided: Boolean = false,
    @EncodeDefault val equipmentBuy: Boolean = false,
    @EncodeDefault val equipmentRent: Boolean = false,
    val equipmentDescription: String? = null,
    val equipmentCostNote: String? = null,
    val hasOtherFees: Boolean,
    @EncodeDefault val otherFees: List<String> = emptyList(),
    val capacity: Int? = null,
    val instructorCount: Int? = null,
    val instructorNames: String? = null,
    val version: Int? = null,
)

public object CourseFormRules {
    public val LOCATION_MODES: List<LocationMode> =
        listOf(LocationMode.VENUE, LocationMode.CLIENT_HOME, LocationMode.OUTDOORS, LocationMode.ONLINE, LocationMode.TO_BE_AGREED)

    /** A club, school or municipality has a venue or teaches online; an individual may use all five (doc 16). */
    public fun allowedLocationModes(providerType: ProviderType?): List<LocationMode> =
        if (providerType == ProviderType.INDIVIDUAL) LOCATION_MODES else listOf(LocationMode.VENUE, LocationMode.ONLINE)

    /** Picking a type clears the branch; sports-only answers reset when it is not Spor; ages and grades swap for Eğitim. */
    public fun changeType(f: CourseForm, type: CourseType): CourseForm {
        if (f.type == type) return f
        var n = f.copy(type = type, branch = "", customBranchName = "", subBranchIds = emptyList())
        if (type != CourseType.SPORTS) n = n.copy(gender = CourseGender.ALL, para = false, tryoutRequired = false, healthReportRequired = false)
        n = if (type == CourseType.EDUCATION) n.copy(ageMin = "", ageMax = "") else n.copy(allGradeLevels = false, gradeMin = null, gradeMax = null)
        return n
    }

    /** Another branch drops the sub-branches; a typed name has none. */
    public fun changeBranch(f: CourseForm, branch: String): CourseForm {
        if (f.branch == branch) return f
        return f.copy(branch = branch, subBranchIds = emptyList(), customBranchName = if (branch == CourseForm.OTHER_BRANCH) f.customBranchName else "")
    }

    /** Free: no price, no billing period, no discount. */
    public fun changeFree(f: CourseForm, free: Boolean): CourseForm =
        if (free) {
            f.copy(free = true, priceAmount = "", billingPeriod = null, discountChoice = DiscountChoice.NONE, discountValue = "", discountEndsAt = "")
        } else {
            f.copy(free = false)
        }

    // ---- numbers and money ----

    private val DECIMAL = Regex("""^(\d{1,8})(?:\.(\d{1,2}))?$""")

    private val MARKS = Regex("""\s|₺|TL""", RegexOption.IGNORE_CASE)
    private val GROUPED = Regex("""^[1-9]\d{0,2}(\.\d{3})+(,\d{1,2})?$""")
    private val NUMBER = Regex("""^(\d+)(?:\.(\d*))?$""")

    /** The amount with a dot before the decimals: "1.200,50 TL" is "1200.50". */
    private fun plain(raw: String): String {
        val s = raw.replace(MARKS, "")
        return if (GROUPED.matches(s)) s.replace(".", "").replace(',', '.') else s.replace(',', '.')
    }

    /** "1200", "1200,5", "1200.50", "1.200" and "1.200,50" are read. Hundredths, or null. At most 8 whole digits. */
    public fun parseDecimal2(raw: String): Long? {
        val m = DECIMAL.matchEntire(plain(raw)) ?: return null
        val whole = m.groupValues[1].toLong()
        val cents = m.groupValues[2].padEnd(2, '0').toLong()
        return whole * 100 + cents
    }

    /** What is wrong with an amount in TL: nothing above 0, more than [CourseLimits.PRICE], or more than two decimals. Null = fine. */
    private fun amountProblem(raw: String): Code? {
        val m = NUMBER.matchEntire(plain(raw)) ?: return Code.PRICE_REQUIRED
        val value = plain(raw).trimEnd('.').toBigDecimal()
        return when {
            value > CourseLimits.PRICE.toBigDecimal() -> Code.AMOUNT_TOO_LARGE
            m.groupValues[2].length > 2 -> Code.AMOUNT_DECIMALS
            value.signum() == 0 || parseDecimal2(raw) == null -> Code.PRICE_REQUIRED
            else -> null
        }
    }

    private val ONLY_AMOUNT = Regex("""^-?[\d.,]+$""")
    private val AMOUNT_IN_TEXT = Regex("""\d[\d.]*""")

    /** Yaklaşık maliyet is free text ("Satın almak için yaklaşık 3000 TL"): an amount alone follows [amountProblem], one in a sentence may not be too large. */
    private fun costProblem(note: String): Code? {
        if (ONLY_AMOUNT.matches(note.replace(MARKS, ""))) return amountProblem(note)
        val tooLarge = AMOUNT_IN_TEXT.findAll(note).any { it.value.replace(".", "").toBigDecimal() > CourseLimits.PRICE.toBigDecimal() }
        return if (tooLarge) Code.AMOUNT_TOO_LARGE else null
    }

    /** The price after the discount, in hundredths, rounded half up as the API does. Null when the pair is not valid. */
    public fun discountedHundredths(priceH: Long, choice: DiscountChoice, valueH: Long): Long? = when (choice) {
        DiscountChoice.PERCENT -> if (valueH < 100 || valueH > 9900) null else (priceH * (10000 - valueH) + 5000) / 10000
        DiscountChoice.AMOUNT -> if (valueH <= 0 || valueH >= priceH) null else priceH - valueH
        DiscountChoice.NONE -> null
    }

    /** Null while there is no valid discount (or the course is free). */
    public fun pricePreview(f: CourseForm): PricePreview? {
        if (f.free != false || f.discountChoice == DiscountChoice.NONE) return null
        val priceH = parseDecimal2(f.priceAmount) ?: return null
        val valueH = parseDecimal2(f.discountValue) ?: return null
        if (priceH <= 0) return null
        val nowH = discountedHundredths(priceH, f.discountChoice, valueH) ?: return null
        return PricePreview(priceH / 100.0, nowH / 100.0)
    }

    /** The end date is before [today] ("yyyy-MM-dd"): the discount would not show (the API still accepts it). */
    public fun discountEnded(endsAt: String, today: String): Boolean = endsAt.isNotEmpty() && endsAt < today

    // ---- schedule ----

    private val TIME = Regex("""^([01]\d|2[0-3]):[0-5]\d$""")

    private fun minutes(v: String) = v.substring(0, 2).toInt() * 60 + v.substring(3, 5).toInt()

    /** "17:00:00" to "17:00". */
    public fun shortTime(v: String): String = if (v.length >= 5) v.substring(0, 5) else v

    /** 1 to 21 rows, each with a day and times, the end after the start, no overlap on one day (back to back is fine). */
    public fun validateSlots(slots: List<SlotForm>): Map<String, FormProblem> {
        val e = LinkedHashMap<String, FormProblem>()
        if (slots.isEmpty()) e["slots"] = FormProblem(Code.SLOTS_MIN)
        if (slots.size > CourseLimits.SLOTS) e["slots"] = FormProblem(Code.SLOTS_MAX, CourseLimits.SLOTS)
        val ok = ArrayList<Int>()
        slots.forEachIndexed { i, s ->
            when {
                !TIME.matches(s.start) || !TIME.matches(s.end) -> e["slot.$i"] = FormProblem(Code.SLOT_TIMES)
                minutes(s.end) <= minutes(s.start) -> e["slot.$i"] = FormProblem(Code.SLOT_ORDER)
                else -> ok += i
            }
        }
        for (i in ok) {
            for (j in ok) {
                if (j <= i || slots[i].day != slots[j].day) continue
                val a = slots[i]
                val b = slots[j]
                if (minutes(a.start) < minutes(b.end) && minutes(b.start) < minutes(a.end)) e.putIfAbsent("slot.$j", FormProblem(Code.SLOT_OVERLAP))
            }
        }
        return e
    }

    // ---- checks ----

    private val WHOLE = Regex("""^\d{1,7}$""")

    private fun whole(raw: String, min: Int, max: Int): Int? {
        val s = raw.trim()
        if (!WHOLE.matches(s)) return null
        val n = s.toInt()
        return if (n in min..max) n else null
    }

    private fun required() = FormProblem(Code.REQUIRED)
    private fun max(n: Int) = FormProblem(Code.MAX_LENGTH, n)
    private fun p(code: FormProblem.Code, n: Int = 0, m: Int = 0) = FormProblem(code, n, m)

    /** Everything the API would refuse that can be seen in the form. Empty = nothing wrong. */
    public fun validate(f: CourseForm): Map<String, FormProblem> {
        val e = LinkedHashMap<String, FormProblem>()

        // Bilgiler
        if (f.type == null) e["type"] = p(Code.TYPE_REQUIRED)
        if (f.lessonFormat == null) e["lessonFormat"] = p(Code.FORMAT_REQUIRED)
        val name = f.name.trim()
        if (name.isEmpty()) e["name"] = required() else if (name.length > CourseLimits.NAME) e["name"] = max(CourseLimits.NAME)
        if (f.description.length > CourseLimits.DESCRIPTION) e["description"] = max(CourseLimits.DESCRIPTION)

        if (f.type != null) {
            if (f.branch.isEmpty()) {
                e["branch"] = p(Code.BRANCH_REQUIRED)
            } else if (f.branch == CourseForm.OTHER_BRANCH) {
                val n = f.customBranchName.trim()
                if (n.isEmpty()) e["customBranchName"] = required() else if (n.length > CourseLimits.CUSTOM_BRANCH) e["customBranchName"] = max(CourseLimits.CUSTOM_BRANCH)
            }
        }
        if (f.subBranchIds.size > CourseLimits.SUB_BRANCHES) e["subBranchIds"] = p(Code.SUB_BRANCHES_MAX, CourseLimits.SUB_BRANCHES)

        if (f.locationMode == null) {
            e["locationMode"] = p(Code.PLACE_REQUIRED)
        } else if (f.locationMode == LocationMode.VENUE && f.locationId.isEmpty()) {
            e["location"] = p(Code.VENUE_REQUIRED)
        }

        if (f.usesGrades) {
            if (!f.allGradeLevels) {
                val lo = f.gradeMin
                val hi = f.gradeMax
                if (lo == null || hi == null) e["grades"] = p(Code.GRADES_REQUIRED) else if (lo > hi) e["grades"] = p(Code.GRADE_ORDER)
            }
        } else if (f.type != null) {
            val lo = whole(f.ageMin, 0, 120)
            val hiRaw = f.ageMax.trim()
            val hi = if (hiRaw.isEmpty()) null else whole(hiRaw, 0, 120)
            when {
                lo == null -> e["age"] = p(Code.AGE_MIN_REQUIRED)
                hiRaw.isNotEmpty() && hi == null -> e["age"] = p(Code.WHOLE_NUMBER, 0, 120)
                hi != null && lo > hi -> e["age"] = p(Code.AGE_RANGE)
            }
        }

        val approach = f.disabilityApproach
        if (approach == null) {
            e["disabilityApproach"] = p(Code.APPROACH_REQUIRED)
        } else if (approach != CourseDisabilityApproach.STANDARD) {
            if (f.disabilityTypes.isEmpty()) {
                e["disabilityTypes"] = p(Code.DISABILITY_TYPES_REQUIRED)
            } else if (DisabilityType.OTHER in f.disabilityTypes && f.disabilityOtherText.isBlank()) {
                e["disabilityOtherText"] = p(Code.DISABILITY_OTHER_REQUIRED)
            }
        }
        if (f.disabilityOtherText.length > CourseLimits.DISABILITY_OTHER) e["disabilityOtherText"] = max(CourseLimits.DISABILITY_OTHER)
        if (f.adaptationsText.length > CourseLimits.ADAPTATIONS) e["adaptationsText"] = max(CourseLimits.ADAPTATIONS)
        if (f.healthWarnings.length > CourseLimits.HEALTH_WARNINGS) e["healthWarnings"] = max(CourseLimits.HEALTH_WARNINGS)
        if (f.instructorCount.isNotBlank() && whole(f.instructorCount, 1, CourseLimits.INSTRUCTOR_COUNT) == null) {
            e["instructorCount"] = p(Code.WHOLE_NUMBER, 1, CourseLimits.INSTRUCTOR_COUNT)
        }
        if (f.instructorNames.length > CourseLimits.INSTRUCTOR_NAMES) e["instructorNames"] = max(CourseLimits.INSTRUCTOR_NAMES)

        // Program ve ücret
        val period = f.periodType
        if (period == null) {
            e["periodType"] = p(Code.PERIOD_REQUIRED)
        } else if (period != PeriodType.ALL_YEAR) {
            if (f.startDate.isEmpty() || f.endDate.isEmpty()) e["dates"] = p(Code.DATES_REQUIRED) else if (f.endDate < f.startDate) e["dates"] = p(Code.DATE_ORDER)
        }
        e.putAll(validateSlots(f.slots))
        if (f.capacity.isNotBlank() && whole(f.capacity, 1, CourseLimits.CAPACITY) == null) e["capacity"] = p(Code.WHOLE_NUMBER, 1, CourseLimits.CAPACITY)

        if (f.free == null) e["free"] = p(Code.FREE_REQUIRED)
        if (f.free == false) {
            amountProblem(f.priceAmount)?.let { e["price"] = p(it) }
            if (f.billingPeriod == null) e["billingPeriod"] = p(Code.BILLING_REQUIRED)
        }
        if (f.priceNotes.length > CourseLimits.PRICE_NOTES) e["priceNotes"] = max(CourseLimits.PRICE_NOTES)

        if (f.free == false && f.discountChoice != DiscountChoice.NONE) {
            val v = parseDecimal2(f.discountValue)
            val price = parseDecimal2(f.priceAmount)
            val problem = when {
                f.discountValue.isBlank() -> if (f.discountChoice == DiscountChoice.PERCENT) Code.PERCENT_RANGE else Code.AMOUNT_REQUIRED
                amountProblem(f.discountValue) == Code.AMOUNT_DECIMALS -> Code.AMOUNT_DECIMALS
                f.discountChoice == DiscountChoice.PERCENT -> if (v == null || v < 100 || v > 9900) Code.PERCENT_RANGE else null
                else -> amountProblem(f.discountValue) ?: if (v != null && price != null && v >= price) Code.AMOUNT_BELOW_PRICE else null
            }
            if (problem != null) e["discountValue"] = p(problem)
        }

        when (f.equipmentNeeded) {
            null -> e["equipment"] = p(Code.EQUIPMENT_REQUIRED)
            true -> when {
                !f.equipmentProvided && !f.equipmentBuy && !f.equipmentRent -> e["equipment"] = p(Code.EQUIPMENT_METHOD)
                (f.equipmentBuy || f.equipmentRent) && f.equipmentDescription.isBlank() -> e["equipmentDescription"] = required()
            }
            false -> Unit
        }
        if (f.equipmentDescription.length > CourseLimits.EQUIPMENT_DESCRIPTION) e["equipmentDescription"] = max(CourseLimits.EQUIPMENT_DESCRIPTION)
        if (f.equipmentCostNote.length > CourseLimits.EQUIPMENT_COST_NOTE) e["equipmentCostNote"] = max(CourseLimits.EQUIPMENT_COST_NOTE)
        else if (f.equipmentNeeded == true && f.equipmentCostNote.isNotBlank()) costProblem(f.equipmentCostNote)?.let { e["equipmentCostNote"] = p(it) }

        when (f.hasOtherFees) {
            null -> e["otherFees"] = p(Code.FEES_REQUIRED)
            true -> {
                val names = f.otherFees.map { it.trim() }.filter { it.isNotEmpty() }
                when {
                    names.isEmpty() -> e["otherFees"] = p(Code.FEES_NAMES)
                    names.size > CourseLimits.OTHER_FEES -> e["otherFees"] = p(Code.FEES_MAX, CourseLimits.OTHER_FEES)
                    names.any { it.length > CourseLimits.OTHER_FEE_NAME } -> e["otherFees"] = max(CourseLimits.OTHER_FEE_NAME)
                }
            }
            false -> Unit
        }
        return e
    }

    // ---- fields and tabs ----

    private val SCHEDULE_FIELDS = setOf(
        "periodType", "dates", "slots", "capacity", "free", "price", "billingPeriod", "priceNotes", "discountValue", "discount",
        "equipment", "equipmentDescription", "equipmentCostNote", "otherFees",
    )

    public fun tabOf(field: String): CourseFormTab =
        if (field.startsWith("slot.") || field in SCHEDULE_FIELDS) CourseFormTab.SCHEDULE else CourseFormTab.INFO

    /** The tab of the first wrong field, Bilgiler first; null when nothing is wrong. */
    public fun firstTabWithErrors(errors: Map<String, FormProblem>): CourseFormTab? {
        if (errors.isEmpty()) return null
        return if (errors.keys.any { tabOf(it) == CourseFormTab.INFO }) CourseFormTab.INFO else CourseFormTab.SCHEDULE
    }

    /** The API error codes that belong to one field (doc 16). Other codes go to the top of the page. */
    private val CODE_FIELDS = mapOf(
        "INVALID_BRANCH" to "branch", "UNKNOWN_BRANCH" to "branch", "TYPE_BRANCH_MISMATCH" to "branch",
        "SUB_BRANCH_MISMATCH" to "subBranchIds",
        "LOCATION_REQUIRED" to "location", "UNKNOWN_LOCATION" to "location", "LOCATION_MODE_MISMATCH" to "location",
        "LOCATION_MODE_NOT_ALLOWED" to "locationMode",
        "TRYOUT_SPORTS_ONLY" to "tryoutRequired", "GENDER_SPORTS_ONLY" to "gender", "PARA_SPORTS_ONLY" to "para",
        "HEALTH_REPORT_SPORTS_ONLY" to "healthReportRequired",
        "GRADES_EDUCATION_ONLY" to "grades", "GRADES_REQUIRED" to "grades", "GRADES_INCONSISTENT" to "grades", "INVALID_GRADE_RANGE" to "grades",
        "AGE_REQUIRED" to "age", "AGE_NOT_FOR_EDUCATION" to "age", "INVALID_AGE_RANGE" to "age",
        "DISABILITY_TYPES_REQUIRED" to "disabilityTypes", "DISABILITY_OTHER_TEXT_REQUIRED" to "disabilityOtherText",
        "DISABILITY_INFO_INCONSISTENT" to "disabilityTypes",
        "PERIOD_DATES_REQUIRED" to "dates", "PERIOD_DATES_NOT_ALLOWED" to "dates", "INVALID_DATE_RANGE" to "dates",
        "INVALID_SCHEDULE" to "slots", "SCHEDULE_OVERLAP" to "slots",
        "PRICE_REQUIRED" to "price", "PRICE_INCONSISTENT" to "price", "UNSUPPORTED_CURRENCY" to "price",
        "BILLING_PERIOD_REQUIRED" to "billingPeriod",
        "EQUIPMENT_INCONSISTENT" to "equipment", "EQUIPMENT_METHOD_REQUIRED" to "equipment", "EQUIPMENT_DESCRIPTION_REQUIRED" to "equipmentDescription",
        "OTHER_FEES_REQUIRED" to "otherFees", "OTHER_FEES_INCONSISTENT" to "otherFees",
        "INVALID_DISCOUNT" to "discountValue", "DISCOUNT_INCONSISTENT" to "discountValue", "DISCOUNT_ON_FREE_COURSE" to "discountValue",
    )

    public fun fieldForCode(code: String?): String? = code?.let { CODE_FIELDS[it] }

    // ---- state <-> API ----

    private fun num(v: Int?) = v?.toString().orEmpty()

    /** "1900.5" to "1900,5" (the web shows a comma). */
    private fun money(v: Double?): String {
        if (v == null) return ""
        val s = if (v == Math.floor(v)) v.toLong().toString() else v.toBigDecimal().stripTrailingZeros().toPlainString()
        return s.replace('.', ',')
    }

    public fun fromCourse(c: ProviderCourse): CourseForm = CourseForm(
        version = c.version,
        type = c.type.takeIf { it != CourseType.UNKNOWN },
        lessonFormat = c.lessonFormat.takeIf { it != LessonFormat.UNKNOWN },
        name = c.name,
        description = c.description.orEmpty(),
        branch = c.branch?.id?.toString() ?: if (!c.customBranchName.isNullOrEmpty()) CourseForm.OTHER_BRANCH else "",
        customBranchName = c.customBranchName.orEmpty(),
        subBranchIds = c.subBranches.mapNotNull { it.id },
        para = c.para,
        locationMode = c.locationMode.takeIf { it != LocationMode.UNKNOWN },
        locationId = c.locationId.orEmpty(),
        gender = c.gender.takeIf { it != CourseGender.UNKNOWN } ?: CourseGender.ALL,
        ageMin = num(c.ageMin),
        ageMax = num(c.ageMax),
        allGradeLevels = c.allGradeLevels,
        gradeMin = c.gradeMin,
        gradeMax = c.gradeMax,
        level = c.level?.takeIf { it != CourseLevel.UNKNOWN },
        tryoutRequired = c.tryoutRequired,
        freeTrial = c.freeTrial,
        healthReportRequired = c.healthReportRequired,
        disabilityApproach = c.disabilityApproach.takeIf { it != CourseDisabilityApproach.UNKNOWN },
        disabilityTypes = c.disabilityTypes.filter { it != DisabilityType.UNKNOWN },
        disabilityOtherText = c.disabilityOtherText.orEmpty(),
        adaptationsText = c.adaptationsText.orEmpty(),
        companionAllowed = c.companionAllowed == true,
        healthWarnings = c.healthWarnings.orEmpty(),
        instructorCount = num(c.instructorCount),
        instructorNames = c.instructorNames.orEmpty(),
        periodType = c.periodType.takeIf { it != PeriodType.UNKNOWN },
        startDate = c.startDate?.toString().orEmpty(),
        endDate = c.endDate?.toString().orEmpty(),
        slots = c.scheduleSlots.map { SlotForm(it.dayOfWeek, shortTime(it.startTime), shortTime(it.endTime)) }.ifEmpty { listOf(SlotForm()) },
        capacity = num(c.capacity),
        free = c.free,
        priceAmount = money(c.priceAmount),
        billingPeriod = c.billingPeriod?.takeIf { it != BillingPeriod.UNKNOWN },
        priceNotes = c.priceNotes.orEmpty(),
        discountChoice = when (c.discountType) {
            DiscountType.PERCENT -> DiscountChoice.PERCENT
            DiscountType.AMOUNT -> DiscountChoice.AMOUNT
            else -> DiscountChoice.NONE
        },
        discountValue = money(c.discountValue),
        discountEndsAt = c.discountEndsAt?.toString().orEmpty(),
        equipmentNeeded = c.equipmentNeeded,
        equipmentProvided = c.equipmentProvided,
        equipmentBuy = c.equipmentBuy,
        equipmentRent = c.equipmentRent,
        equipmentDescription = c.equipmentDescription.orEmpty(),
        equipmentCostNote = c.equipmentCostNote.orEmpty(),
        hasOtherFees = c.hasOtherFees,
        otherFees = c.otherFees,
    )

    private fun orNull(v: String): String? = v.trim().ifEmpty { null }
    private fun intOrNull(v: String): Int? = v.trim().ifEmpty { null }?.toIntOrNull()

    /** The request body; only what the rules allow for the type is sent. Call it only after [validate] found nothing. */
    public fun toRequest(f: CourseForm): CourseRequest {
        val sports = f.sports
        val grades = f.usesGrades
        val other = f.branch == CourseForm.OTHER_BRANCH
        val priced = f.free == false
        val discounted = priced && f.discountChoice != DiscountChoice.NONE
        val needsEquipment = f.equipmentNeeded == true
        val types = if (f.disabilityApproach != CourseDisabilityApproach.STANDARD) f.disabilityTypes else emptyList()
        val priceH = if (priced) parseDecimal2(f.priceAmount) else null
        val valueH = if (discounted) parseDecimal2(f.discountValue) else null
        val allYear = f.periodType == PeriodType.ALL_YEAR
        return CourseRequest(
            type = requireNotNull(f.type).name,
            lessonFormat = requireNotNull(f.lessonFormat).name,
            name = f.name.trim(),
            description = orNull(f.description),
            branchId = if (other) null else f.branch.toIntOrNull(),
            customBranchName = if (other) f.customBranchName.trim() else null,
            subBranchIds = if (other) emptyList() else f.subBranchIds,
            para = sports && f.para,
            locationMode = requireNotNull(f.locationMode).name,
            locationId = if (f.locationMode == LocationMode.VENUE) f.locationId else null,
            gender = if (sports) f.gender.name else CourseGender.ALL.name,
            ageMin = if (grades) null else intOrNull(f.ageMin),
            ageMax = if (grades) null else intOrNull(f.ageMax),
            gradeMin = if (grades && !f.allGradeLevels) f.gradeMin else null,
            gradeMax = if (grades && !f.allGradeLevels) f.gradeMax else null,
            allGradeLevels = grades && f.allGradeLevels,
            level = f.level?.name,
            tryoutRequired = sports && f.tryoutRequired,
            freeTrial = f.freeTrial,
            disabilityApproach = requireNotNull(f.disabilityApproach).name,
            disabilityTypes = types.map { it.name },
            disabilityOtherText = if (DisabilityType.OTHER in types) f.disabilityOtherText.trim() else null,
            adaptationsText = orNull(f.adaptationsText),
            companionAllowed = f.companionAllowed,
            healthWarnings = orNull(f.healthWarnings),
            healthReportRequired = sports && f.healthReportRequired,
            periodType = requireNotNull(f.periodType).name,
            startDate = if (allYear) null else orNull(f.startDate),
            endDate = if (allYear) null else orNull(f.endDate),
            scheduleSlots = f.slots.map { ScheduleSlot(it.day, it.start, it.end) },
            free = !priced,
            priceAmount = priceH?.let { it / 100.0 },
            billingPeriod = if (priced) f.billingPeriod?.name else null,
            priceNotes = orNull(f.priceNotes),
            discountType = if (discounted) f.discountChoice.name else null,
            discountValue = valueH?.let { it / 100.0 },
            discountEndsAt = if (discounted) orNull(f.discountEndsAt) else null,
            equipmentNeeded = needsEquipment,
            equipmentProvided = needsEquipment && f.equipmentProvided,
            equipmentBuy = needsEquipment && f.equipmentBuy,
            equipmentRent = needsEquipment && f.equipmentRent,
            equipmentDescription = if (needsEquipment && (f.equipmentBuy || f.equipmentRent)) orNull(f.equipmentDescription) else null,
            equipmentCostNote = if (needsEquipment) orNull(f.equipmentCostNote) else null,
            hasOtherFees = f.hasOtherFees == true,
            otherFees = if (f.hasOtherFees == true) f.otherFees.map { it.trim() }.filter { it.isNotEmpty() } else emptyList(),
            capacity = intOrNull(f.capacity),
            instructorCount = intOrNull(f.instructorCount),
            instructorNames = orNull(f.instructorNames),
            version = f.version,
        )
    }
}
