package com.kursbul.core.applications

import com.kursbul.core.model.Account
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.CourseGender
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.GuardianRelationship
import com.kursbul.core.model.LegalText
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test
import java.time.LocalDate

class ApplyFormTest {
    private val today = LocalDate.of(2026, 12, 20)

    private val versions = LegalVersions(
        terms = LegalText("t1"),
        privacy = LegalText("p1"),
        healthConsent = LegalText("h1"),
        guardian = LegalText("g1"),
    )

    private fun course(
        type: CourseType = CourseType.MUSIC,
        ageMin: Int? = 7,
        ageMax: Int? = 14,
        gender: CourseGender? = CourseGender.ALL,
        warnings: String? = null,
        gradeMin: Int? = null,
        gradeMax: Int? = null,
        all: Boolean = false,
    ) = CourseRules("c1", type, ageMin, ageMax, gradeMin, gradeMax, all, gender, warnings, false, false)

    /** A child of 10 for a music course, everything filled and ticked. */
    private fun child() = ApplyForm(
        relationship = ApplicationRelationship.CHILD,
        firstName = "Ali",
        lastName = "Yılmaz",
        birthDate = "2016-05-01",
        gender = ApplicantGender.MALE,
        guardianFirstName = "Ayşe",
        guardianLastName = "Yılmaz",
        guardianPhone = "0532 123 45 67",
        guardianRelationship = GuardianRelationship.MOTHER,
        privacyConsent = true,
        guardianConsent = true,
    )

    // ---- age ----

    @Test
    fun ageIsCountedOnTheGivenDayAndAnImpossibleOrFutureDayHasNoAge() {
        assertEquals(10, Apply.ageOn("2016-05-01", today))
        assertEquals(9, Apply.ageOn("2016-12-21", today))
        assertEquals(10, Apply.ageOn("2016-12-20", today))
        assertNull(Apply.ageOn("2027-01-01", today))
        assertNull(Apply.ageOn("2016-02-31", today))
        assertNull(Apply.ageOn("", today))
        assertNull(Apply.ageOn("1.1.2016", today))
        assertTrue(Apply.isUnder18("2008-12-21", today))
        assertFalse(Apply.isUnder18("2008-12-20", today))
    }

    // ---- who applies ----

    @Test
    fun guardianStepIsThereForAMinorAndBeforeADateIsKnownForSomeoneElse() {
        assertTrue(ApplyStep.GUARDIAN in Apply.steps(child(), today))
        assertTrue(ApplyStep.GUARDIAN in Apply.steps(ApplyForm(relationship = ApplicationRelationship.OTHER), today))
        assertFalse(ApplyStep.GUARDIAN in Apply.steps(ApplyForm(relationship = ApplicationRelationship.SELF), today))
        assertFalse(ApplyStep.GUARDIAN in Apply.steps(child().copy(birthDate = "1990-01-01"), today))
        assertEquals(
            listOf(ApplyStep.WHO, ApplyStep.PERSON, ApplyStep.HEALTH, ApplyStep.CONSENT),
            Apply.steps(child().copy(birthDate = "1990-01-01"), today),
        )
    }

    @Test
    fun selfTakesTheAccountAndOthersStartEmpty() {
        val account = Account(
            id = "a1", email = "x@example.com", firstName = "Ayşe", lastName = "Demir", phone = "05321234567", birthDate = LocalDate.of(1990, 3, 4),
        )
        val self = Apply.fillSelf(ApplyForm(relationship = ApplicationRelationship.SELF), account)
        assertEquals("Ayşe", self.firstName)
        assertEquals("1990-03-04", self.birthDate)
        assertEquals("05321234567", self.phone)
        val cleared = Apply.clearApplicant(self.copy(gender = ApplicantGender.FEMALE, grade = 5))
        assertEquals("", cleared.firstName)
        assertEquals("", cleared.birthDate)
        assertNull(cleared.gender)
        assertNull(cleared.grade)
        val withGuardian = Apply.fillGuardian(ApplyForm(), account)
        assertEquals("Demir", withGuardian.guardianLastName)
        assertEquals("05321234567", withGuardian.guardianPhone)
    }

    // ---- the checks ----

    @Test
    fun aCompleteChildApplicationHasNoProblem() {
        assertTrue(Apply.validate(child(), course(), today).isEmpty())
    }

    @Test
    fun namesBirthDateAndGenderAreRequired() {
        val e = Apply.validate(ApplyForm(privacyConsent = true), course(), today)
        assertEquals(ApplyProblem.NAME_REQUIRED, e[ApplyField.FIRST_NAME])
        assertEquals(ApplyProblem.NAME_REQUIRED, e[ApplyField.LAST_NAME])
        assertEquals(ApplyProblem.BIRTH_DATE_REQUIRED, e[ApplyField.BIRTH_DATE])
        assertEquals(ApplyProblem.GENDER_REQUIRED, e[ApplyField.GENDER])
    }

    @Test
    fun aNameWithDigitsIsInvalid() {
        assertEquals(ApplyProblem.NAME_INVALID, Apply.validate(child().copy(firstName = "Ali1"), course(), today)[ApplyField.FIRST_NAME])
    }

    @Test
    fun birthDateBefore1900OrAfterTodayIsInvalid() {
        assertEquals(ApplyProblem.BIRTH_DATE_INVALID, Apply.validate(child().copy(birthDate = "1899-12-31"), course(), today)[ApplyField.BIRTH_DATE])
        assertEquals(ApplyProblem.BIRTH_DATE_INVALID, Apply.validate(child().copy(birthDate = "2027-01-01"), course(), today)[ApplyField.BIRTH_DATE])
    }

    @Test
    fun theAgeMustFitTheCourseExceptInEgitimWhichAsksTheGrade() {
        val tooYoung = child().copy(birthDate = "2023-01-01")
        assertEquals(ApplyProblem.AGE_OUT_OF_RANGE, Apply.validate(tooYoung, course(), today)[ApplyField.BIRTH_DATE])
        assertEquals(ApplyProblem.AGE_OUT_OF_RANGE, Apply.validate(child().copy(birthDate = "2000-01-01"), course(), today)[ApplyField.BIRTH_DATE])
        // an open end is open
        assertNull(Apply.validate(child().copy(birthDate = "2000-01-01"), course(ageMax = null), today)[ApplyField.BIRTH_DATE])
        // Eğitim never looks at the age
        val education = course(type = CourseType.EDUCATION, all = true)
        assertNull(Apply.validate(tooYoung.copy(grade = 3), education, today)[ApplyField.BIRTH_DATE])
    }

    @Test
    fun educationAsksTheGradeAndChecksItAgainstTheRange() {
        val education = course(type = CourseType.EDUCATION, gradeMin = 5, gradeMax = 8)
        assertEquals(ApplyProblem.GRADE_REQUIRED, Apply.validate(child(), education, today)[ApplyField.GRADE])
        assertEquals(ApplyProblem.GRADE_REQUIRED, Apply.validate(child().copy(grade = 14), education, today)[ApplyField.GRADE])
        assertEquals(ApplyProblem.GRADE_OUTSIDE, Apply.validate(child().copy(grade = 4), education, today)[ApplyField.GRADE])
        assertEquals(ApplyProblem.GRADE_OUTSIDE, Apply.validate(child().copy(grade = 9), education, today)[ApplyField.GRADE])
        assertNull(Apply.validate(child().copy(grade = 6), education, today)[ApplyField.GRADE])
        assertNull(Apply.validate(child().copy(grade = 13), course(type = CourseType.EDUCATION, all = true), today)[ApplyField.GRADE])
        // other types never ask
        assertNull(Apply.validate(child(), course(), today)[ApplyField.GRADE])
    }

    @Test
    fun aGenderRuleBindsOnlySportsCourses() {
        val girlsOnly = course(type = CourseType.SPORTS, gender = CourseGender.FEMALE)
        assertEquals(ApplyProblem.GENDER_MISMATCH, Apply.validate(child(), girlsOnly, today)[ApplyField.GENDER])
        assertNull(Apply.validate(child().copy(gender = ApplicantGender.FEMALE), girlsOnly, today)[ApplyField.GENDER])
        assertNull(Apply.validate(child(), course(type = CourseType.MUSIC, gender = CourseGender.FEMALE), today)[ApplyField.GENDER])
    }

    @Test
    fun aMinorNeedsTheGuardianBlockAndItsConsent() {
        val e = Apply.validate(
            child().copy(guardianFirstName = "", guardianPhone = " ", guardianRelationship = null, guardianConsent = false),
            course(),
            today,
        )
        assertEquals(ApplyProblem.NAME_REQUIRED, e[ApplyField.GUARDIAN_FIRST_NAME])
        assertEquals(ApplyProblem.GUARDIAN_PHONE_REQUIRED, e[ApplyField.GUARDIAN_PHONE])
        assertEquals(ApplyProblem.GUARDIAN_RELATIONSHIP_REQUIRED, e[ApplyField.GUARDIAN_RELATIONSHIP])
        assertEquals(ApplyProblem.GUARDIAN_CONSENT, e[ApplyField.GUARDIAN_CONSENT])
    }

    @Test
    fun anAdultIsNotAskedForAGuardian() {
        val adult = ApplyForm(
            relationship = ApplicationRelationship.SELF, firstName = "Ayşe", lastName = "Demir", birthDate = "1990-03-04",
            gender = ApplicantGender.FEMALE, privacyConsent = true,
        )
        assertTrue(Apply.validate(adult, course(ageMin = null, ageMax = null), today).isEmpty())
    }

    @Test
    fun sportsBodyMeasuresAreOptionalRangedAndBothOrNone() {
        val sports = course(type = CourseType.SPORTS, gender = CourseGender.ALL)
        assertTrue(Apply.validate(child(), sports, today).isEmpty())
        assertEquals(ApplyProblem.HEIGHT_RANGE, Apply.validate(child().copy(height = "30", weight = "30"), sports, today)[ApplyField.HEIGHT])
        assertEquals(ApplyProblem.HEIGHT_RANGE, Apply.validate(child().copy(height = "abc", weight = "30"), sports, today)[ApplyField.HEIGHT])
        assertEquals(ApplyProblem.WEIGHT_RANGE, Apply.validate(child().copy(height = "140", weight = "5"), sports, today)[ApplyField.WEIGHT])
        assertEquals(ApplyProblem.WEIGHT_RANGE, Apply.validate(child().copy(height = "140", weight = "35,55"), sports, today)[ApplyField.WEIGHT])
        assertEquals(ApplyProblem.BODY_BOTH, Apply.validate(child().copy(height = "140"), sports, today)[ApplyField.WEIGHT])
        assertEquals(ApplyProblem.BODY_BOTH, Apply.validate(child().copy(weight = "35"), sports, today)[ApplyField.HEIGHT])
        // a comma and one decimal are fine
        val e = Apply.validate(child().copy(height = "140", weight = "35,5", healthConsent = true), sports, today)
        assertTrue(e.isEmpty())
        // other types never look at height and weight
        assertNull(Apply.validate(child().copy(height = "1"), course(), today)[ApplyField.HEIGHT])
    }

    @Test
    fun healthAnswersNeedTheirOwnConsentAndWarningsMustBeRead() {
        val sports = course(type = CourseType.SPORTS, gender = CourseGender.ALL, warnings = "Astım hastalarına uygun değildir.")
        val e = Apply.validate(child().copy(hasSupportNeeds = true), sports, today)
        assertEquals(ApplyProblem.HEALTH_CONSENT, e[ApplyField.HEALTH_CONSENT])
        assertEquals(ApplyProblem.WARNINGS_ACK, e[ApplyField.WARNINGS_ACK])
        val ok = Apply.validate(child().copy(hasSupportNeeds = true, healthConsent = true, warningsAck = true), sports, today)
        assertTrue(ok.isEmpty())
        // no health answer, no consent needed
        assertNull(Apply.validate(child().copy(warningsAck = true), sports, today)[ApplyField.HEALTH_CONSENT])
    }

    @Test
    fun theLongTextsHaveLimitsAndThePrivacyNoticeIsAlwaysRequired() {
        val long = "x".repeat(ApplyLimits.NOTES + 1)
        assertEquals(ApplyProblem.TOO_LONG, Apply.validate(child().copy(notes = long), course(), today)[ApplyField.NOTES])
        assertEquals(ApplyProblem.TOO_LONG, Apply.validate(child().copy(phone = "1".repeat(31)), course(), today)[ApplyField.PHONE])
        assertEquals(
            ApplyProblem.TOO_LONG,
            Apply.validate(child().copy(hasSupportNeeds = true, supportNeedsText = "x".repeat(1001), healthConsent = true), course(), today)[ApplyField.SUPPORT_NEEDS_TEXT],
        )
        assertEquals(ApplyProblem.PRIVACY_CONSENT, Apply.validate(child().copy(privacyConsent = false), course(), today)[ApplyField.PRIVACY_CONSENT])
    }

    @Test
    fun aStepOnlyShowsItsOwnFields() {
        val form = ApplyForm()
        val person = Apply.validateStep(form, course(), today, ApplyStep.PERSON)
        assertTrue(person.keys.all { it in Apply.fieldsOf(ApplyStep.PERSON) })
        assertTrue(ApplyField.PRIVACY_CONSENT !in person)
        assertTrue(Apply.validateStep(form, course(), today, ApplyStep.WHO).isEmpty())
        assertEquals(ApplyStep.CONSENT, Apply.stepOf(ApplyField.GUARDIAN_CONSENT))
        assertEquals(ApplyStep.GUARDIAN, Apply.stepOf(ApplyField.GUARDIAN_PHONE))
    }

    @Test
    fun everyFieldBelongsToExactlyOneStep() {
        for (field in ApplyField.entries) {
            assertEquals(1, ApplyStep.entries.count { field in Apply.fieldsOf(it) }, field.name)
        }
    }

    @Test
    fun aConsentGoesBackToEmptyWhenItsBlockIsGone() {
        val sports = CourseType.SPORTS
        val withHealth = child().copy(hasSupportNeeds = true, healthConsent = true)
        assertTrue(Apply.settle(withHealth, sports, today).healthConsent)
        assertFalse(Apply.settle(withHealth.copy(hasSupportNeeds = false), sports, today).healthConsent)
        assertFalse(Apply.settle(child().copy(birthDate = "1990-01-01"), sports, today).guardianConsent)
        assertTrue(Apply.settle(child(), sports, today).guardianConsent)
    }

    // ---- the request ----

    @Test
    fun theRequestOfAChildHoldsTheGuardianAndItsConsentVersion() {
        val r = Apply.buildRequest(child().copy(phone = "  ", notes = " merhaba "), course(), versions, today)
        assertEquals("c1", r.courseId)
        assertEquals(LocalDate.of(2016, 5, 1), r.applicant.birthDate)
        assertNull(r.applicant.phone)
        assertNull(r.applicant.grade)
        assertEquals("merhaba", r.notes)
        assertEquals("Ayşe", r.guardian?.firstName)
        assertEquals(GuardianRelationship.MOTHER, r.guardian?.relationship)
        assertEquals("p1", r.consents.privacyNoticeVersion)
        assertEquals(true, r.consents.guardianConsent)
        assertEquals("g1", r.consents.guardianVersion)
        assertNull(r.health)
        assertNull(r.consents.healthDataConsent)
        assertNull(r.healthWarningsAcknowledged)
    }

    @Test
    fun theRequestOfAnAdultHasNoGuardianAndNoHealthBlock() {
        val adult = child().copy(relationship = ApplicationRelationship.SELF, birthDate = "1990-03-04", guardianConsent = false)
        val r = Apply.buildRequest(adult, course(ageMin = null, ageMax = null), versions, today)
        assertNull(r.guardian)
        assertNull(r.consents.guardianConsent)
        assertNull(r.consents.guardianVersion)
        assertNull(r.health)
    }

    @Test
    fun theHealthBlockIsSentOnlyWithAnswersAndMeasuresOnlyInSports() {
        val sports = course(type = CourseType.SPORTS, gender = CourseGender.ALL, warnings = "Dikkat")
        val r = Apply.buildRequest(child().copy(height = "140", weight = "35,5", hasSupportNeeds = true, supportNeedsText = " işitme cihazı ", healthConsent = true, warningsAck = true), sports, versions, today)
        assertEquals(140, r.health?.heightCm)
        assertEquals(35.5, r.health?.weightKg)
        assertEquals(true, r.health?.hasSupportNeeds)
        assertEquals("işitme cihazı", r.health?.supportNeedsText)
        assertEquals(true, r.consents.healthDataConsent)
        assertEquals("h1", r.consents.healthConsentVersion)
        assertEquals(true, r.healthWarningsAcknowledged)

        // in another type the typed measures are never sent
        val music = Apply.buildRequest(child().copy(height = "140", weight = "35", hasSupportNeeds = true, healthConsent = true), course(), versions, today)
        assertNull(music.health?.heightCm)
        assertNull(music.health?.weightKg)
        // no support text without the box
        val off = Apply.buildRequest(child().copy(supportNeedsText = "kalmış"), course(), versions, today)
        assertNull(off.health)
    }

    @Test
    fun theGradeIsSentOnlyInEgitim() {
        val r = Apply.buildRequest(child().copy(grade = 6), course(type = CourseType.EDUCATION, all = true), versions, today)
        assertEquals(6, r.applicant.grade)
        assertNull(Apply.buildRequest(child().copy(grade = 6), course(), versions, today).applicant.grade)
    }

    @Test
    fun namesAreSentTrimmedAndWithSingleSpaces() {
        val r = Apply.buildRequest(child().copy(firstName = "  Ali   Can ", lastName = "Yılmaz "), course(), versions, today)
        assertEquals("Ali Can", r.applicant.firstName)
        assertEquals("Yılmaz", r.applicant.lastName)
    }

    // ---- API errors at the right field ----

    @Test
    fun anApiCodeFindsItsField() {
        val f = child()
        assertEquals(ApplyField.RELATIONSHIP, Apply.fieldForErrorCode("SELF_APPLICANT_MISMATCH", f, true))
        assertEquals(ApplyField.BIRTH_DATE, Apply.fieldForErrorCode("AGE_OUT_OF_RANGE", f, true))
        assertEquals(ApplyField.GRADE, Apply.fieldForErrorCode("GRADE_OUT_OF_RANGE", f, true))
        assertEquals(ApplyField.GUARDIAN_CONSENT, Apply.fieldForErrorCode("GUARDIAN_CONSENT_REQUIRED", f, true))
        assertEquals(ApplyField.HEALTH_CONSENT, Apply.fieldForErrorCode("HEALTH_CONSENT_REQUIRED", f, true))
        assertEquals(ApplyField.WARNINGS_ACK, Apply.fieldForErrorCode("HEALTH_WARNINGS_NOT_ACKNOWLEDGED", f, true))
        assertEquals(ApplyField.GUARDIAN_FIRST_NAME, Apply.fieldForErrorCode("GUARDIAN_REQUIRED", f.copy(guardianFirstName = ""), true))
        assertEquals(ApplyField.GUARDIAN_RELATIONSHIP, Apply.fieldForErrorCode("GUARDIAN_REQUIRED", f, true))
        assertEquals(ApplyField.HEIGHT, Apply.fieldForErrorCode("BODY_MEASURES_BOTH_OR_NONE", f, true))
        assertEquals(ApplyField.WEIGHT, Apply.fieldForErrorCode("BODY_MEASURES_BOTH_OR_NONE", f.copy(height = "140"), true))
        assertNull(Apply.fieldForErrorCode("DUPLICATE_APPLICATION", f, true))
        assertNull(Apply.fieldForErrorCode("SOMETHING_ELSE", f, true))
    }

    @Test
    fun anInvalidPhonePointsAtTheNumberThatLooksWrong() {
        val f = child().copy(phone = "12345", guardianPhone = "0532 123 45 67")
        assertEquals(ApplyField.PHONE, Apply.fieldForErrorCode("INVALID_PHONE", f, true))
        val g = child().copy(phone = "0532 123 45 67", guardianPhone = "abc")
        assertEquals(ApplyField.GUARDIAN_PHONE, Apply.fieldForErrorCode("INVALID_PHONE", g, true))
        assertEquals(ApplyField.PHONE, Apply.fieldForErrorCode("INVALID_PHONE", g, false))
    }

    @Test
    fun weightAndHeightParsing() {
        assertEquals(35.5, Apply.parseWeight("35,5"))
        assertEquals(35.5, Apply.parseWeight("35.5"))
        assertEquals(35.0, Apply.parseWeight(" 35 "))
        assertNull(Apply.parseWeight("35.55"))
        assertNull(Apply.parseWeight("abc"))
        assertEquals(140, Apply.parseHeight("140"))
        assertNull(Apply.parseHeight("1400"))
        assertNull(Apply.parseHeight("14.5"))
    }
}
