package com.kursbul.core.applications

import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.GuardianBlock
import com.kursbul.core.model.JoinConsents
import com.kursbul.core.model.JoinLookup
import com.kursbul.core.model.JoinRequest
import com.kursbul.core.model.JoinStudent
import com.kursbul.core.model.LegalVersions
import com.kursbul.core.validation.normalizeName
import java.time.LocalDate

/**
 * "Davet kodu ile katıl" (doc 31, web joinForm.ts): the code as the API reads it, the form checks (the application form's, without health and
 * notes, and the gender only when the course asks), and the request. Nothing here is stored: a child's data stays in the open form.
 */
public object Join {
    private val CODE = Regex("^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{8}$")

    /** Spaces and dashes out, upper case. */
    public fun normalizeCode(input: String): String = input.replace(Regex("[\\s-]"), "").uppercase()

    /** 8 characters of the code alphabet (no 0, O, 1, I, L); anything else is not worth a lookup (each one counts against a limit). */
    public fun looksLikeCode(input: String): Boolean = CODE.matches(normalizeCode(input))

    /** The lookup as the rules the application form checks with. */
    public fun rules(c: JoinLookup): CourseRules = CourseRules(
        id = c.courseId,
        type = c.courseType,
        ageMin = c.ageMin,
        ageMax = c.ageMax,
        gradeMin = c.gradeMin,
        gradeMax = c.gradeMax,
        allGradeLevels = c.allGradeLevels,
        gender = c.gender,
        healthWarnings = null,
        healthReportRequired = false,
        tryoutRequired = false,
    )

    private val FIELDS = setOf(
        ApplyField.FIRST_NAME, ApplyField.LAST_NAME, ApplyField.BIRTH_DATE, ApplyField.GENDER, ApplyField.GRADE,
        ApplyField.GUARDIAN_FIRST_NAME, ApplyField.GUARDIAN_LAST_NAME, ApplyField.GUARDIAN_PHONE, ApplyField.GUARDIAN_RELATIONSHIP,
        ApplyField.PRIVACY_CONSENT, ApplyField.GUARDIAN_CONSENT,
    )

    /** The application checks cut to the join's fields; the gender only when the course asks for it. */
    public fun validate(form: ApplyForm, c: JoinLookup, today: LocalDate): ApplyErrors =
        Apply.validate(form.copy(relationship = ApplicationRelationship.CHILD), rules(c), today)
            .filterKeys { it in FIELDS && (it != ApplyField.GENDER || c.genderRequired) }

    public fun buildRequest(code: String, form: ApplyForm, c: JoinLookup, versions: LegalVersions, today: LocalDate): JoinRequest {
        val student = JoinStudent(
            firstName = normalizeName(form.firstName),
            lastName = normalizeName(form.lastName),
            birthDate = form.birthDate,
            gender = form.gender.takeIf { c.genderRequired },
            grade = form.grade.takeIf { c.gradeRequired },
        )
        val minor = Apply.isUnder18(form.birthDate, today)
        val relationship = form.guardianRelationship
        return if (minor && relationship != null) {
            JoinRequest(
                code = code,
                student = student,
                guardian = GuardianBlock(normalizeName(form.guardianFirstName), normalizeName(form.guardianLastName), form.guardianPhone.trim(), relationship),
                consents = JoinConsents(versions.privacy.version, versions.guardian?.version, form.guardianConsent),
            )
        } else {
            JoinRequest(code = code, student = student, consents = JoinConsents(versions.privacy.version))
        }
    }
}
