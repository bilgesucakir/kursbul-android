package com.kursbul.core.applications

import com.kursbul.core.model.Account
import com.kursbul.core.model.ApplicantBlock
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.ApplicationConsents
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.ApplicationRequest
import com.kursbul.core.model.CourseGender
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.GuardianBlock
import com.kursbul.core.model.GuardianRelationship
import com.kursbul.core.model.HealthBlock
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.validation.ValidationError
import com.kursbul.core.validation.checkName
import com.kursbul.core.validation.normalizeName
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

/**
 * The pure logic of the application form, the same rules as the web `src/applications/applyForm.ts` (API doc 19 "Submitting"): the day of
 * applying in Turkish time, the age on it, which blocks apply to which course, the checks said at the field before sending, the request
 * (blocks that do not apply are never sent) and which field an API error code belongs to. Nothing here stores or logs an answer.
 */
public object ApplyLimits {
    public const val NOTES: Int = 2000
    public const val SUPPORT_TEXT: Int = 1000
    public const val PHONE: Int = 30
    public const val HEIGHT_MIN: Int = 50
    public const val HEIGHT_MAX: Int = 250
    public const val WEIGHT_MIN: Int = 10
    public const val WEIGHT_MAX: Int = 300
    public const val GRADE_MAX: Int = 13
}

/** The steps of the form, in order. [GUARDIAN] is there only when the applicant is under 18. */
public enum class ApplyStep { WHO, PERSON, GUARDIAN, HEALTH, CONSENT }

public enum class ApplyField {
    RELATIONSHIP,
    FIRST_NAME,
    LAST_NAME,
    BIRTH_DATE,
    GENDER,
    GRADE,
    PHONE,
    GUARDIAN_FIRST_NAME,
    GUARDIAN_LAST_NAME,
    GUARDIAN_PHONE,
    GUARDIAN_RELATIONSHIP,
    NOTES,
    HEIGHT,
    WEIGHT,
    SUPPORT_NEEDS_TEXT,
    WARNINGS_ACK,
    PRIVACY_CONSENT,
    GUARDIAN_CONSENT,
    HEALTH_CONSENT,
}

/** What is wrong with a field. The app turns each into its own sentence (some depend on the course: its age range, grade range or gender). */
public enum class ApplyProblem {
    NAME_REQUIRED,
    NAME_TOO_LONG,
    NAME_INVALID,
    BIRTH_DATE_REQUIRED,
    BIRTH_DATE_INVALID,
    AGE_OUT_OF_RANGE,
    GRADE_REQUIRED,
    GRADE_OUTSIDE,
    GENDER_REQUIRED,
    GENDER_MISMATCH,

    /** A text over its limit: [ApplyLimits] says which. */
    TOO_LONG,
    GUARDIAN_PHONE_REQUIRED,
    GUARDIAN_RELATIONSHIP_REQUIRED,
    HEIGHT_RANGE,
    WEIGHT_RANGE,
    BODY_BOTH,
    PRIVACY_CONSENT,
    GUARDIAN_CONSENT,
    HEALTH_CONSENT,
    WARNINGS_ACK,
}

public typealias ApplyErrors = Map<ApplyField, ApplyProblem>

/** The fields of a public course that decide what the form asks. */
public data class CourseRules(
    val id: String,
    val type: CourseType,
    val ageMin: Int?,
    val ageMax: Int?,
    val gradeMin: Int?,
    val gradeMax: Int?,
    val allGradeLevels: Boolean,
    val gender: CourseGender?,
    val healthWarnings: String?,
    val healthReportRequired: Boolean,
    val tryoutRequired: Boolean,
) {
    /** Eğitim asks the grade (required) and never looks at the age; every other type checks the age. */
    val asksGrade: Boolean get() = type == CourseType.EDUCATION

    /** Height and weight are Spor only. */
    val asksBody: Boolean get() = type == CourseType.SPORTS

    /** Only a Spor course can be for one gender; null means anyone. */
    val genderRule: ApplicantGender?
        get() = when {
            type != CourseType.SPORTS -> null
            gender == CourseGender.MALE -> ApplicantGender.MALE
            gender == CourseGender.FEMALE -> ApplicantGender.FEMALE
            else -> null
        }

    val hasWarnings: Boolean get() = !healthWarnings.isNullOrBlank()
}

public fun PublicCourse.rules(): CourseRules = CourseRules(
    id = card.id,
    type = card.type,
    ageMin = card.ageMin,
    ageMax = card.ageMax,
    gradeMin = card.gradeMin,
    gradeMax = card.gradeMax,
    allGradeLevels = card.allGradeLevels,
    gender = card.gender,
    healthWarnings = details.healthWarnings,
    healthReportRequired = details.healthReportRequired,
    tryoutRequired = card.badges.tryoutRequired,
)

/** What the person typed. Nothing of it is saved anywhere: it lives in the screen's memory until the application is sent. */
public data class ApplyForm(
    val relationship: ApplicationRelationship = ApplicationRelationship.CHILD,
    val firstName: String = "",
    val lastName: String = "",
    /** `yyyy-MM-dd`, or "" while the three pickers are not all set. */
    val birthDate: String = "",
    val gender: ApplicantGender? = null,
    val phone: String = "",
    val grade: Int? = null,
    val guardianFirstName: String = "",
    val guardianLastName: String = "",
    val guardianPhone: String = "",
    val guardianRelationship: GuardianRelationship? = null,
    val notes: String = "",
    val height: String = "",
    val weight: String = "",
    val hasSupportNeeds: Boolean = false,
    val supportNeedsText: String = "",
    val privacyConsent: Boolean = false,
    val guardianConsent: Boolean = false,
    val healthConsent: Boolean = false,
    val warningsAck: Boolean = false,
) {
    override fun toString(): String = "ApplyForm()"
}

public object Apply {
    /** Applying is counted on the Turkish clock (Europe/Istanbul), which is the day the API counts the age on. */
    public val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

    public fun today(): LocalDate = LocalDate.now(ISTANBUL)

    private val DAY = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /** Whole years on [today]. Null when [birthDate] is not a real day or lies after [today]. */
    public fun ageOn(birthDate: String, today: LocalDate): Int? {
        if (!DAY.matches(birthDate)) return null
        val birth = try {
            LocalDate.parse(birthDate)
        } catch (e: DateTimeException) {
            return null
        }
        if (birth.isAfter(today)) return null
        return java.time.Period.between(birth, today).years
    }

    public fun isUnder18(birthDate: String, today: LocalDate): Boolean = ageOn(birthDate, today)?.let { it < 18 } == true

    /** "35", "35,5" and "35.5" (one decimal) as a number; null when it is not such a number. */
    public fun parseWeight(value: String): Double? {
        val v = value.trim().replace(',', '.')
        return if (Regex("^\\d{1,3}(\\.\\d)?$").matches(v)) v.toDouble() else null
    }

    public fun parseHeight(value: String): Int? {
        val v = value.trim()
        return if (Regex("^\\d{1,3}$").matches(v)) v.toInt() else null
    }

    /** Any health answer at all: a measurement (Spor) or support needs. Only then the health block and its consent exist. */
    public fun hasHealthData(form: ApplyForm, type: CourseType): Boolean {
        val body = type == CourseType.SPORTS && (form.height.isNotBlank() || form.weight.isNotBlank())
        return body || form.hasSupportNeeds
    }

    /** Whether the grade fits the course; true for "all grade levels" and for a course without a range. */
    public fun gradeFits(grade: Int, rules: CourseRules): Boolean {
        if (rules.allGradeLevels) return true
        if (rules.gradeMin != null && grade < rules.gradeMin) return false
        if (rules.gradeMax != null && grade > rules.gradeMax) return false
        return true
    }

    public fun ageFits(age: Int, min: Int?, max: Int?): Boolean = (min == null || age >= min) && (max == null || age <= max)

    /** The guardian step is there when the applicant is under 18; before a birth date is known, when someone else applies. */
    public fun needsGuardian(form: ApplyForm, today: LocalDate): Boolean =
        if (form.birthDate.isNotEmpty()) isUnder18(form.birthDate, today) else form.relationship != ApplicationRelationship.SELF

    public fun steps(form: ApplyForm, today: LocalDate): List<ApplyStep> =
        ApplyStep.entries.filter { it != ApplyStep.GUARDIAN || needsGuardian(form, today) }

    /** The fields each step owns: Devam checks these and nothing else. The guardian's consent sits on the last step with the other consents. */
    public fun fieldsOf(step: ApplyStep): List<ApplyField> = when (step) {
        ApplyStep.WHO -> listOf(ApplyField.RELATIONSHIP)
        ApplyStep.PERSON -> listOf(ApplyField.FIRST_NAME, ApplyField.LAST_NAME, ApplyField.BIRTH_DATE, ApplyField.GENDER, ApplyField.GRADE, ApplyField.PHONE)
        ApplyStep.GUARDIAN -> listOf(ApplyField.GUARDIAN_FIRST_NAME, ApplyField.GUARDIAN_LAST_NAME, ApplyField.GUARDIAN_PHONE, ApplyField.GUARDIAN_RELATIONSHIP)
        ApplyStep.HEALTH -> listOf(ApplyField.WARNINGS_ACK, ApplyField.HEIGHT, ApplyField.WEIGHT, ApplyField.SUPPORT_NEEDS_TEXT, ApplyField.HEALTH_CONSENT)
        ApplyStep.CONSENT -> listOf(ApplyField.NOTES, ApplyField.PRIVACY_CONSENT, ApplyField.GUARDIAN_CONSENT)
    }

    public fun stepOf(field: ApplyField): ApplyStep = ApplyStep.entries.first { field in fieldsOf(it) }

    /** "Kendim": the applicant is the account holder. Names and birth date come from the account (the API checks they match). */
    public fun fillSelf(form: ApplyForm, account: Account): ApplyForm = form.copy(
        firstName = account.firstName,
        lastName = account.lastName,
        birthDate = account.birthDate?.toString().orEmpty(),
        phone = account.phone.orEmpty(),
    )

    /** "Çocuğum" or "Başka biri": the applicant's own fields start empty (no saved applicant profiles exist, API doc 03). */
    public fun clearApplicant(form: ApplyForm): ApplyForm =
        form.copy(firstName = "", lastName = "", birthDate = "", phone = "", gender = null, grade = null)

    /** The guardian block starts with the account holder (names and phone); the relationship is the person's choice. */
    public fun fillGuardian(form: ApplyForm, account: Account): ApplyForm = form.copy(
        guardianFirstName = account.firstName,
        guardianLastName = account.lastName,
        guardianPhone = account.phone.orEmpty(),
    )

    /** A consent belongs to a block that is open: when the block goes away its box goes back to empty, never kept ticked. */
    public fun settle(form: ApplyForm, type: CourseType, today: LocalDate): ApplyForm {
        var f = form
        if (f.healthConsent && !hasHealthData(f, type)) f = f.copy(healthConsent = false)
        if (f.guardianConsent && !isUnder18(f.birthDate, today)) f = f.copy(guardianConsent = false)
        return f
    }

    private fun nameProblem(value: String): ApplyProblem? = when (checkName(value)) {
        null -> null
        ValidationError.NAME_REQUIRED -> ApplyProblem.NAME_REQUIRED
        ValidationError.NAME_TOO_LONG -> ApplyProblem.NAME_TOO_LONG
        else -> ApplyProblem.NAME_INVALID
    }

    /** Checks the form against the course on [today] (Turkish day). An empty result means it can be sent. */
    public fun validate(form: ApplyForm, course: CourseRules, today: LocalDate): ApplyErrors {
        val e = linkedMapOf<ApplyField, ApplyProblem>()
        nameProblem(form.firstName)?.let { e[ApplyField.FIRST_NAME] = it }
        nameProblem(form.lastName)?.let { e[ApplyField.LAST_NAME] = it }

        val age = ageOn(form.birthDate, today)
        if (form.birthDate.isEmpty()) {
            e[ApplyField.BIRTH_DATE] = ApplyProblem.BIRTH_DATE_REQUIRED
        } else if (age == null || form.birthDate.take(4).toIntOrNull()?.let { it < 1900 } != false) {
            e[ApplyField.BIRTH_DATE] = ApplyProblem.BIRTH_DATE_INVALID
        } else if (!course.asksGrade && !ageFits(age, course.ageMin, course.ageMax)) {
            e[ApplyField.BIRTH_DATE] = ApplyProblem.AGE_OUT_OF_RANGE
        }

        if (course.asksGrade) {
            val g = form.grade
            if (g == null || g < 1 || g > ApplyLimits.GRADE_MAX) e[ApplyField.GRADE] = ApplyProblem.GRADE_REQUIRED
            else if (!gradeFits(g, course)) e[ApplyField.GRADE] = ApplyProblem.GRADE_OUTSIDE
        }

        // Gender is required for every course type; only a Spor course with a rule looks at it.
        val rule = course.genderRule
        if (form.gender == null) e[ApplyField.GENDER] = ApplyProblem.GENDER_REQUIRED
        else if (rule != null && form.gender != rule) e[ApplyField.GENDER] = ApplyProblem.GENDER_MISMATCH

        if (form.phone.length > ApplyLimits.PHONE) e[ApplyField.PHONE] = ApplyProblem.TOO_LONG

        if (age != null && age < 18) {
            nameProblem(form.guardianFirstName)?.let { e[ApplyField.GUARDIAN_FIRST_NAME] = it }
            nameProblem(form.guardianLastName)?.let { e[ApplyField.GUARDIAN_LAST_NAME] = it }
            if (form.guardianPhone.isBlank()) e[ApplyField.GUARDIAN_PHONE] = ApplyProblem.GUARDIAN_PHONE_REQUIRED
            else if (form.guardianPhone.length > ApplyLimits.PHONE) e[ApplyField.GUARDIAN_PHONE] = ApplyProblem.TOO_LONG
            if (form.guardianRelationship == null) e[ApplyField.GUARDIAN_RELATIONSHIP] = ApplyProblem.GUARDIAN_RELATIONSHIP_REQUIRED
            if (!form.guardianConsent) e[ApplyField.GUARDIAN_CONSENT] = ApplyProblem.GUARDIAN_CONSENT
        }

        if (form.notes.length > ApplyLimits.NOTES) e[ApplyField.NOTES] = ApplyProblem.TOO_LONG

        if (course.asksBody) {
            val hasH = form.height.isNotBlank()
            val hasW = form.weight.isNotBlank()
            if (hasH) {
                val h = parseHeight(form.height)
                if (h == null || h < ApplyLimits.HEIGHT_MIN || h > ApplyLimits.HEIGHT_MAX) e[ApplyField.HEIGHT] = ApplyProblem.HEIGHT_RANGE
            }
            if (hasW) {
                val w = parseWeight(form.weight)
                if (w == null || w < ApplyLimits.WEIGHT_MIN || w > ApplyLimits.WEIGHT_MAX) e[ApplyField.WEIGHT] = ApplyProblem.WEIGHT_RANGE
            }
            if (hasH != hasW) {
                if (hasH && ApplyField.WEIGHT !in e) e[ApplyField.WEIGHT] = ApplyProblem.BODY_BOTH
                if (hasW && ApplyField.HEIGHT !in e) e[ApplyField.HEIGHT] = ApplyProblem.BODY_BOTH
            }
        }
        if (form.hasSupportNeeds && form.supportNeedsText.length > ApplyLimits.SUPPORT_TEXT) e[ApplyField.SUPPORT_NEEDS_TEXT] = ApplyProblem.TOO_LONG

        if (!form.privacyConsent) e[ApplyField.PRIVACY_CONSENT] = ApplyProblem.PRIVACY_CONSENT
        if (hasHealthData(form, course.type) && !form.healthConsent) e[ApplyField.HEALTH_CONSENT] = ApplyProblem.HEALTH_CONSENT
        if (course.hasWarnings && !form.warningsAck) e[ApplyField.WARNINGS_ACK] = ApplyProblem.WARNINGS_ACK
        return e
    }

    /** The checks of the whole form, cut down to the fields of one step. */
    public fun validateStep(form: ApplyForm, course: CourseRules, today: LocalDate, step: ApplyStep): ApplyErrors {
        val all = validate(form, course, today)
        return all.filterKeys { it in fieldsOf(step) }
    }

    /**
     * The body of the application. It only holds what applies: no guardian block for an adult, no health block without health answers,
     * no height and weight outside Spor, no grade outside Eğitim, and a consent (with its version) only for a block that is sent.
     * The form must have passed [validate].
     */
    public fun buildRequest(form: ApplyForm, course: CourseRules, versions: LegalVersions, today: LocalDate): ApplicationRequest {
        val minor = isUnder18(form.birthDate, today)
        val health = hasHealthData(form, course.type)
        var consents = ApplicationConsents(privacyNoticeVersion = versions.privacy.version)
        var guardian: GuardianBlock? = null
        if (minor && form.guardianRelationship != null) {
            guardian = GuardianBlock(
                firstName = normalizeName(form.guardianFirstName),
                lastName = normalizeName(form.guardianLastName),
                phone = form.guardianPhone.trim(),
                relationship = form.guardianRelationship,
            )
            consents = consents.copy(guardianConsent = form.guardianConsent, guardianVersion = versions.guardian?.version)
        }
        var healthBlock: HealthBlock? = null
        if (health) {
            val measured = course.asksBody && form.height.isNotBlank() && form.weight.isNotBlank()
            healthBlock = HealthBlock(
                heightCm = if (measured) parseHeight(form.height) else null,
                weightKg = if (measured) parseWeight(form.weight) else null,
                hasSupportNeeds = form.hasSupportNeeds,
                supportNeedsText = if (form.hasSupportNeeds) form.supportNeedsText.trim().ifEmpty { null } else null,
            )
            consents = consents.copy(healthDataConsent = form.healthConsent, healthConsentVersion = versions.healthConsent?.version)
        }
        return ApplicationRequest(
            courseId = course.id,
            applicant = ApplicantBlock(
                firstName = normalizeName(form.firstName),
                lastName = normalizeName(form.lastName),
                birthDate = LocalDate.parse(form.birthDate),
                gender = form.gender,
                phone = form.phone.trim().ifEmpty { null },
                grade = if (course.asksGrade) form.grade else null,
            ),
            relationship = form.relationship,
            guardian = guardian,
            notes = form.notes.trim().ifEmpty { null },
            health = healthBlock,
            healthWarningsAcknowledged = if (course.hasWarnings) form.warningsAck else null,
            consents = consents,
        )
    }

    private val PHONE_SHAPE = Regex("^(\\+?90|0)?\\d{10}$")
    private val PHONE_SEPARATORS = Regex("[\\s().-]")

    private fun looksBad(phone: String): Boolean = phone.isNotBlank() && !PHONE_SHAPE.matches(phone.replace(PHONE_SEPARATORS, ""))

    /** The field an API error code belongs to, so the words sit under it; null when it belongs to no single field (shown at the top). */
    public fun fieldForErrorCode(code: String, form: ApplyForm, minor: Boolean): ApplyField? = when (code) {
        "SELF_APPLICANT_MISMATCH" -> ApplyField.RELATIONSHIP
        "INVALID_BIRTH_DATE", "AGE_OUT_OF_RANGE" -> ApplyField.BIRTH_DATE
        "GENDER_MISMATCH", "GENDER_REQUIRED" -> ApplyField.GENDER
        "GRADE_REQUIRED", "GRADE_OUT_OF_RANGE", "GRADE_EDUCATION_ONLY" -> ApplyField.GRADE
        "GUARDIAN_REQUIRED" -> when {
            form.guardianFirstName.isBlank() -> ApplyField.GUARDIAN_FIRST_NAME
            form.guardianLastName.isBlank() -> ApplyField.GUARDIAN_LAST_NAME
            form.guardianPhone.isBlank() -> ApplyField.GUARDIAN_PHONE
            else -> ApplyField.GUARDIAN_RELATIONSHIP
        }
        "GUARDIAN_CONSENT_REQUIRED" -> ApplyField.GUARDIAN_CONSENT
        "HEALTH_CONSENT_REQUIRED" -> ApplyField.HEALTH_CONSENT
        "BODY_MEASURES_SPORTS_ONLY", "BODY_MEASURES_BOTH_OR_NONE" -> if (form.height.isBlank()) ApplyField.HEIGHT else ApplyField.WEIGHT
        "SUPPORT_NEEDS_TEXT_WITHOUT_NEEDS" -> ApplyField.SUPPORT_NEEDS_TEXT
        "HEALTH_WARNINGS_NOT_ACKNOWLEDGED" -> ApplyField.WARNINGS_ACK
        // Two phone fields: point at the one that does not look like a Turkish number; if both look fine, at the guardian's when it is open.
        "INVALID_PHONE" -> when {
            looksBad(form.phone) -> ApplyField.PHONE
            minor && looksBad(form.guardianPhone) -> ApplyField.GUARDIAN_PHONE
            minor && form.guardianPhone.isNotBlank() -> ApplyField.GUARDIAN_PHONE
            else -> ApplyField.PHONE
        }
        else -> null
    }
}
