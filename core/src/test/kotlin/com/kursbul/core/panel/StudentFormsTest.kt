package com.kursbul.core.panel

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudentFormsTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val adult = StudentForms.Form(firstName = "Ayşe", lastName = "Kaya", day = 1, month = 2, year = 1990)

    @Test fun anAdultWithNoGuardianIsFine() = assertTrue(StudentForms.validate(adult, today).isEmpty())

    @Test fun aMinorNeedsAGuardianAndAContact() {
        val e = StudentForms.validate(adult.copy(year = 2015), today)
        assertTrue("guardianFirstName" in e && "guardianLastName" in e)
        assertEquals(StudentProblem.GUARDIAN_CONTACT, e["guardianPhone"]?.student)
    }

    @Test fun aMinorCannotHaveTheirOwnContact() {
        val f = adult.copy(year = 2015, guardianFirstName = "Ali", guardianLastName = "Kaya", guardianPhone = "05551112233", studentEmail = "a@b.co")
        assertEquals(StudentProblem.ADULT_ONLY, StudentForms.validate(f, today)["studentEmail"]?.student)
    }

    @Test fun birthDateRules() {
        assertEquals(StudentProblem.BIRTH_REQUIRED, StudentForms.validate(adult.copy(day = null, month = null, year = null), today)["birthDate"]?.student)
        assertEquals(StudentProblem.BIRTH_INVALID, StudentForms.validate(adult.copy(day = 31, month = 2), today)["birthDate"]?.student)
        assertEquals(StudentProblem.BIRTH_INVALID, StudentForms.validate(adult.copy(year = 2027), today)["birthDate"]?.student)
    }

    @Test fun theUpdateSendsClearedFieldsAsNulls() {
        val r = StudentForms.updateRequest(adult.copy(version = 3, note = "  "))
        assertEquals(JsonNull, r["note"])
        assertEquals("3", r["version"]?.jsonPrimitive?.content)
        assertEquals("1990-02-01", r["birthDate"]?.jsonPrimitive?.content)
    }

    @Test fun coursesGoOnlyWhenChosen() {
        assertNull(StudentForms.createRequest(adult, emptyList())["courses"])
        assertTrue(StudentForms.createRequest(adult, listOf(CourseChoice("c1", "Voleybol")))["courses"] != null)
    }

    @Test fun startDates() {
        assertTrue(StudentForms.startDateOk("", today))
        assertTrue(StudentForms.startDateOk("2027-06-01", today))
        assertFalse(StudentForms.startDateOk("2028-06-01", today))
        assertFalse(StudentForms.startDateOk("1999-12-31", today))
    }
}
