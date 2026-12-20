package com.kursbul.app.feature.applications

import com.kursbul.app.R
import com.kursbul.app.feature.search.LoadState
import com.kursbul.app.testing.FakeApplications
import com.kursbul.app.testing.FakeCatalog
import com.kursbul.app.testing.FakeUserActions
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.account
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.card
import com.kursbul.app.testing.legalVersions
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.applications.ApplyField
import com.kursbul.core.applications.ApplyProblem
import com.kursbul.core.applications.ApplyStep
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.model.PublicCourseDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class ApplyViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 20)
    private val catalog = FakeCatalog()
    private val applications = FakeApplications()
    private val actions = FakeUserActions()
    private var versions: suspend () -> LegalVersions = { legalVersions }
    private val me = account().copy(birthDate = LocalDate.of(1990, 5, 17))

    private fun open(accepting: Boolean = true, type: CourseType = CourseType.MUSIC) {
        catalog.onCourse = { PublicCourse(card(it).copy(type = type, acceptingApplications = accepting), PublicCourseDetails()) }
    }

    private fun vm(): ApplyViewModel =
        ApplyViewModel("c1", me, catalog, applications, { versions() }, actions, today = { today })

    /** Fills the person step for "Kendim" and walks to the last step. */
    private fun ApplyViewModel.walkToTheLastStep() {
        setRelationship(ApplicationRelationship.SELF)
        next()
        setGender(ApplicantGender.FEMALE)
        next()
        while (!state.value.isLast) next()
    }

    @Test
    fun opensWithTheCourseAndSendsTheApplyStartBeaconOnce() {
        open()
        val vm = vm()
        assertTrue(vm.state.value.course is LoadState.Ready)
        assertEquals(listOf("c1"), actions.applyStarts)
        assertFalse(vm.state.value.closed)
        assertEquals(ApplyStep.WHO, vm.state.value.step)
    }

    @Test
    fun aCourseThatDoesNotTakeApplicationsIsClosedAndSendsNoBeacon() {
        open(accepting = false)
        val vm = vm()
        assertTrue(vm.state.value.closed)
        assertTrue(actions.applyStarts.isEmpty())
    }

    @Test
    fun anUnknownCourseIsNotFound() {
        catalog.onCourse = { throw apiError(404, "COURSE_NOT_FOUND") }
        assertEquals(LoadState.NotFound, vm().state.value.course)
    }

    @Test
    fun theCurrentLegalVersionsAreReadWhenTheFormOpens() {
        open()
        val vm = vm()
        assertEquals(VersionsLoad.Ready(legalVersions), vm.state.value.versions)
    }

    @Test
    fun kendimFillsFromTheAccountAndLocksTheFields() {
        open()
        val vm = vm()
        vm.setRelationship(ApplicationRelationship.SELF)
        val s = vm.state.value
        assertTrue(s.locked)
        assertEquals("Test", s.form.firstName)
        assertEquals("1990-05-17", s.form.birthDate)
        assertEquals(17, s.day)
        assertEquals(5, s.month)
        assertEquals(1990, s.year)
    }

    @Test
    fun leavingKendimClearsTheApplicantSoTheAccountsDataIsNotKept() {
        open()
        val vm = vm()
        vm.setRelationship(ApplicationRelationship.SELF)
        vm.setRelationship(ApplicationRelationship.CHILD)
        val s = vm.state.value
        assertEquals("", s.form.firstName)
        assertEquals("", s.form.birthDate)
        assertNull(s.day)
        assertFalse(s.locked)
    }

    @Test
    fun devamChecksOnlyTheStepOnScreenAndStaysWhenAFieldIsWrong() {
        open()
        val vm = vm()
        vm.setRelationship(ApplicationRelationship.CHILD)
        vm.next()
        assertEquals(ApplyStep.PERSON, vm.state.value.step)
        vm.next()
        val s = vm.state.value
        assertEquals(ApplyStep.PERSON, s.step)
        assertTrue(s.attempted)
        assertEquals(ApplyProblem.NAME_REQUIRED, s.errors[ApplyField.FIRST_NAME])
        assertEquals(ApplyProblem.BIRTH_DATE_REQUIRED, s.errors[ApplyField.BIRTH_DATE])
        assertEquals(ApplyProblem.GENDER_REQUIRED, s.errors[ApplyField.GENDER])
    }

    @Test
    fun theErrorsOfAStepGoWhenTheFieldIsFixed() {
        open()
        val vm = vm()
        vm.setRelationship(ApplicationRelationship.CHILD)
        vm.next()
        vm.next()
        vm.setFirstName("Deneme")
        assertNull(vm.state.value.errors[ApplyField.FIRST_NAME])
        assertNotNull(vm.state.value.errors[ApplyField.LAST_NAME])
    }

    @Test
    fun anApplicantUnder18AddsTheGuardianStep() {
        open()
        val vm = vm()
        vm.setRelationship(ApplicationRelationship.CHILD)
        vm.setBirthDate(1, 1, 2018)
        assertTrue(ApplyStep.GUARDIAN in vm.state.value.steps)
        assertTrue(vm.state.value.minor)
        vm.setBirthDate(1, 1, 1990)
        assertFalse(ApplyStep.GUARDIAN in vm.state.value.steps)
    }

    @Test
    fun backGoesOneStepBackAndClearsTheMessages() {
        open()
        val vm = vm()
        vm.setRelationship(ApplicationRelationship.CHILD)
        vm.next()
        vm.next()
        assertTrue(vm.state.value.attempted)
        vm.back()
        assertEquals(ApplyStep.WHO, vm.state.value.step)
        assertFalse(vm.state.value.attempted)
        vm.back()
        assertEquals(ApplyStep.WHO, vm.state.value.step)
    }

    @Test
    fun theLastStepNeedsThePrivacyConsentAndSendsNothingWithout() {
        open()
        val vm = vm()
        vm.walkToTheLastStep()
        assertEquals(ApplyStep.CONSENT, vm.state.value.step)
        vm.next()
        assertTrue(applications.submitted.isEmpty())
        assertEquals(ApplyProblem.PRIVACY_CONSENT, vm.state.value.errors[ApplyField.PRIVACY_CONSENT])
    }

    @Test
    fun aCompleteFormSendsOnceAndGivesTheNewApplicationsId() {
        open()
        val vm = vm()
        vm.walkToTheLastStep()
        vm.setPrivacyConsent(true)
        vm.next()
        assertEquals(1, applications.submitted.size)
        assertEquals("c1", applications.submitted.single().courseId)
        assertEquals(ApplicationRelationship.SELF, applications.submitted.single().relationship)
        assertEquals("new-1", vm.state.value.sentId)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun versionsThatCouldNotBeReadStopTheSendWithAMessage() {
        open()
        versions = { throw apiError(500, "SERVER_ERROR") }
        val vm = vm()
        assertEquals(VersionsLoad.Failed, vm.state.value.versions)
        vm.walkToTheLastStep()
        vm.setPrivacyConsent(true)
        vm.next()
        assertTrue(applications.submitted.isEmpty())
        assertEquals(ErrorText.Plain(R.string.apply_versions_failed), vm.state.value.banner)
        assertNull(vm.state.value.sentId)
    }

    @Test
    fun aDuplicateApplicationSaysSoWithoutLosingTheForm() {
        open()
        applications.onSubmit = { throw apiError(409, "DUPLICATE_APPLICATION") }
        val vm = vm()
        vm.walkToTheLastStep()
        vm.setPrivacyConsent(true)
        vm.next()
        assertTrue(vm.state.value.duplicate)
        assertEquals("Test", vm.state.value.form.firstName)
        assertNull(vm.state.value.sentId)
    }

    @Test
    fun aChangedLegalTextClearsTheConsentsAndReadsTheVersionsAgain() {
        open()
        applications.onSubmit = { throw apiError(409, "LEGAL_VERSION_OUTDATED") }
        var reads = 0
        versions = {
            reads++
            legalVersions
        }
        val vm = vm()
        vm.walkToTheLastStep()
        vm.setPrivacyConsent(true)
        vm.next()
        assertFalse(vm.state.value.form.privacyConsent)
        assertEquals(ErrorText.Plain(R.string.apply_outdated), vm.state.value.banner)
        assertEquals(2, reads)
    }

    @Test
    fun aCourseThatClosedMeanwhileShowsTheClosedPage() {
        open()
        applications.onSubmit = { throw apiError(409, "COURSE_NOT_ACCEPTING_APPLICATIONS") }
        val vm = vm()
        vm.walkToTheLastStep()
        vm.setPrivacyConsent(true)
        vm.next()
        assertTrue(vm.state.value.closed)
    }

    @Test
    fun anApiFieldErrorMovesTheFormToTheStepThatHoldsTheField() {
        open()
        applications.onSubmit = { throw apiError(400, "INVALID_PHONE") }
        val vm = vm()
        vm.walkToTheLastStep()
        vm.setPrivacyConsent(true)
        vm.next()
        val s = vm.state.value
        assertEquals(ApplyStep.PERSON, s.step)
        assertEquals(ApplyField.PHONE, s.apiField?.field)
        assertEquals(ErrorText.Plain(R.string.error_app_invalid_phone), s.apiField?.text)
    }

    @Test
    fun anotherErrorIsShownAtTheTopOfTheStep() {
        open()
        applications.onSubmit = { throw apiError(500, "SERVER_ERROR") }
        val vm = vm()
        vm.walkToTheLastStep()
        vm.setPrivacyConsent(true)
        vm.next()
        assertEquals(ApplyStep.CONSENT, vm.state.value.step)
        assertNotNull(vm.state.value.banner)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun stepsAreNamedForEveryStep() {
        assertEquals(ApplyStep.entries.size, ApplyStep.entries.map { it.nameRes() }.toSet().size)
    }
}
