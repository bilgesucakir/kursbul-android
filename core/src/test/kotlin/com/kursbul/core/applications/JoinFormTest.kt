package com.kursbul.core.applications

import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.GuardianRelationship
import com.kursbul.core.model.JoinLookup
import com.kursbul.core.model.LegalText
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test
import java.time.LocalDate

class JoinFormTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val versions = LegalVersions(terms = LegalText("t1"), privacy = LegalText("p1"), guardian = LegalText("g1"))
    private val music = JoinLookup(courseId = "c1", courseType = CourseType.MUSIC, ageMin = 6, ageMax = 12)

    @Test
    fun codeIsNormalisedAndChecked() {
        assertEquals("AB3D7KPQ", Join.normalizeCode(" ab3d-7kpq "))
        assertTrue(Join.looksLikeCode("ab3d-7kpq"))
        assertFalse(Join.looksLikeCode("AB3D7KP"), "7 characters")
        assertFalse(Join.looksLikeCode("AB3D7KP0"), "0 is not in the alphabet")
        assertFalse(Join.looksLikeCode("AB3D7KPI"), "I is not in the alphabet")
    }

    @Test
    fun genderIsOnlyAskedWhenTheCourseDoes() {
        val form = ApplyForm(firstName = "Ada", lastName = "Yıldız", birthDate = "2018-05-01", privacyConsent = true,
            guardianFirstName = "Ayşe", guardianLastName = "Yıldız", guardianPhone = "05001112233",
            guardianRelationship = GuardianRelationship.MOTHER, guardianConsent = true)
        assertTrue(Join.validate(form, music, today).isEmpty())
        assertEquals(setOf(ApplyField.GENDER), Join.validate(form, music.copy(genderRequired = true), today).keys)
    }

    @Test
    fun minorSendsTheGuardianAndAdultDoesNot() {
        val child = ApplyForm(firstName = "Ada", lastName = "Yıldız", birthDate = "2018-05-01", gender = ApplicantGender.FEMALE, privacyConsent = true,
            guardianFirstName = "Ayşe", guardianLastName = "Yıldız", guardianPhone = "05001112233",
            guardianRelationship = GuardianRelationship.MOTHER, guardianConsent = true)
        val r = Join.buildRequest("AB3D7KPQ", child, music, versions, today)
        assertEquals("Ayşe", r.guardian?.firstName)
        assertEquals("g1", r.consents.guardianVersion)
        assertNull(r.student.gender, "gender only when the course asks")
        val adult = Join.buildRequest("AB3D7KPQ", child.copy(birthDate = "1990-01-01"), music, versions, today)
        assertNull(adult.guardian)
        assertNull(adult.consents.guardianVersion)
        assertEquals("p1", adult.consents.privacyNoticeVersion)
    }
}
