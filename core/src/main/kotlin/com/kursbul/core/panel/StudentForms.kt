package com.kursbul.core.panel

import com.kursbul.core.api.StudentDetail
import com.kursbul.core.validation.ValidationError
import com.kursbul.core.validation.checkEmail
import com.kursbul.core.validation.checkName
import com.kursbul.core.validation.normalizeName
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.Period

/** What is wrong with one field of the student form (web `validateStudent`). */
public enum class StudentProblem { BIRTH_REQUIRED, BIRTH_INVALID, GUARDIAN_CONTACT, ADULT_ONLY, TOO_LONG, GRADE_RANGE, START_DATE }

/** A field's problem: a shared name/e-mail rule or one of the student rules; [max] goes with TOO_LONG. */
public data class StudentFieldProblem(val validation: ValidationError? = null, val student: StudentProblem? = null, val max: Int = 0)

/** A course chosen while adding a student; an empty [startDate] means today. */
public data class CourseChoice(val courseId: String, val name: String, val startDate: String = "", val keepDiscount: Boolean = false)

/** The add / edit form of a kurum's student (web `panel/studentForm.ts`). */
public object StudentForms {
    public const val NOTE_MAX: Int = 1000
    public const val PHONE_MAX: Int = 30
    public const val COURSES_MAX: Int = 20

    public data class Form(
        val firstName: String = "",
        val lastName: String = "",
        val day: Int? = null,
        val month: Int? = null,
        val year: Int? = null,
        val gender: String = "",
        val schoolGrade: Int? = null,
        val guardianFirstName: String = "",
        val guardianLastName: String = "",
        val guardianPhone: String = "",
        val guardianEmail: String = "",
        val guardianRelationship: String = "",
        val studentPhone: String = "",
        val studentEmail: String = "",
        val note: String = "",
        val version: Int = 0,
    ) {
        /** "yyyy-MM-dd" when all three parts are picked and make a real day, else "". */
        val birthDate: String
            get() {
                val d = day ?: return ""
                val m = month ?: return ""
                val y = year ?: return ""
                return runCatching { LocalDate.of(y, m, d).toString() }.getOrDefault("")
            }
    }

    public fun fromStudent(s: StudentDetail): Form {
        val b = runCatching { LocalDate.parse(s.birthDate) }.getOrNull()
        return Form(
            firstName = s.firstName, lastName = s.lastName, day = b?.dayOfMonth, month = b?.monthValue, year = b?.year,
            gender = s.gender.orEmpty(), schoolGrade = s.schoolGrade,
            guardianFirstName = s.guardianFirstName.orEmpty(), guardianLastName = s.guardianLastName.orEmpty(),
            guardianPhone = s.guardianPhone.orEmpty(), guardianEmail = s.guardianEmail.orEmpty(),
            guardianRelationship = s.guardianRelationship.orEmpty(),
            studentPhone = s.studentPhone.orEmpty(), studentEmail = s.studentEmail.orEmpty(), note = s.note.orEmpty(), version = s.version,
        )
    }

    /** Whole years on [today]; null for no date, a date that is not a real day, or one in the future. */
    public fun age(f: Form, today: LocalDate): Int? {
        val b = runCatching { LocalDate.parse(f.birthDate) }.getOrNull() ?: return null
        if (b.isAfter(today)) return null
        return Period.between(b, today).years
    }

    public fun isMinor(f: Form, today: LocalDate): Boolean = age(f, today)?.let { it < 18 } == true

    /** Empty means the form can be sent. Keys are the field names of the request. */
    public fun validate(f: Form, today: LocalDate): Map<String, StudentFieldProblem> {
        val e = LinkedHashMap<String, StudentFieldProblem>()
        checkName(f.firstName)?.let { e["firstName"] = StudentFieldProblem(it) }
        checkName(f.lastName)?.let { e["lastName"] = StudentFieldProblem(it) }
        val age = age(f, today)
        when {
            f.day == null && f.month == null && f.year == null -> e["birthDate"] = StudentFieldProblem(student = StudentProblem.BIRTH_REQUIRED)
            age == null || (f.year ?: 0) < 1900 -> e["birthDate"] = StudentFieldProblem(student = StudentProblem.BIRTH_INVALID)
        }
        val minor = age != null && age < 18
        if (f.guardianFirstName.isNotBlank() || minor) checkName(f.guardianFirstName)?.let { e["guardianFirstName"] = StudentFieldProblem(it) }
        if (f.guardianLastName.isNotBlank() || minor) checkName(f.guardianLastName)?.let { e["guardianLastName"] = StudentFieldProblem(it) }
        if (minor && f.guardianPhone.isBlank() && f.guardianEmail.isBlank()) e["guardianPhone"] = StudentFieldProblem(student = StudentProblem.GUARDIAN_CONTACT)
        if (f.guardianPhone.length > PHONE_MAX) e["guardianPhone"] = StudentFieldProblem(student = StudentProblem.TOO_LONG, max = PHONE_MAX)
        if (f.studentPhone.length > PHONE_MAX) e["studentPhone"] = StudentFieldProblem(student = StudentProblem.TOO_LONG, max = PHONE_MAX)
        if (f.guardianEmail.isNotBlank()) checkEmail(f.guardianEmail.trim())?.let { e["guardianEmail"] = StudentFieldProblem(it) }
        if (f.studentEmail.isNotBlank()) checkEmail(f.studentEmail.trim())?.let { e["studentEmail"] = StudentFieldProblem(it) }
        if (minor && f.studentPhone.isNotBlank()) e["studentPhone"] = StudentFieldProblem(student = StudentProblem.ADULT_ONLY)
        if (minor && f.studentEmail.isNotBlank()) e["studentEmail"] = StudentFieldProblem(student = StudentProblem.ADULT_ONLY)
        f.schoolGrade?.let { if (it !in 1..13) e["schoolGrade"] = StudentFieldProblem(student = StudentProblem.GRADE_RANGE) }
        if (f.note.length > NOTE_MAX) e["note"] = StudentFieldProblem(student = StudentProblem.TOO_LONG, max = NOTE_MAX)
        return e
    }

    /** A start date is fine when empty, or a real day from 2000 on and at most 366 days ahead (API INVALID_START_DATE). */
    public fun startDateOk(value: String, today: LocalDate): Boolean {
        if (value.isEmpty()) return true
        val d = runCatching { LocalDate.parse(value) }.getOrNull() ?: return false
        return d.year >= 2000 && !d.isAfter(today.plusDays(366))
    }

    private fun orNull(v: String) = v.trim().takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull

    private fun fields(f: Form): MutableMap<String, kotlinx.serialization.json.JsonElement> = linkedMapOf(
        "firstName" to JsonPrimitive(normalizeName(f.firstName)),
        "lastName" to JsonPrimitive(normalizeName(f.lastName)),
        "birthDate" to JsonPrimitive(f.birthDate),
        "gender" to (f.gender.takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull),
        "schoolGrade" to (f.schoolGrade?.let { JsonPrimitive(it) } ?: JsonNull),
        "guardianFirstName" to orNull(normalizeName(f.guardianFirstName)),
        "guardianLastName" to orNull(normalizeName(f.guardianLastName)),
        "guardianPhone" to orNull(f.guardianPhone),
        "guardianEmail" to orNull(f.guardianEmail),
        "guardianRelationship" to (f.guardianRelationship.takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull),
        "studentPhone" to orNull(f.studentPhone),
        "studentEmail" to orNull(f.studentEmail),
        "note" to orNull(f.note),
    )

    /** The create request; `courses` only when some are chosen (the API saves all or nothing). */
    public fun createRequest(f: Form, courses: List<CourseChoice>): JsonObject {
        val m = fields(f)
        if (courses.isNotEmpty()) {
            m["courses"] = JsonArray(courses.map { c ->
                JsonObject(buildMap {
                    put("courseId", JsonPrimitive(c.courseId))
                    if (c.startDate.isNotEmpty()) put("startDate", JsonPrimitive(c.startDate))
                    if (c.keepDiscount) put("keepDiscountedPrice", JsonPrimitive(true))
                })
            })
        }
        return JsonObject(m)
    }

    /** The update request: the whole form, cleared fields as nulls, with the version (409 STALE_VERSION). */
    public fun updateRequest(f: Form): JsonObject = JsonObject(fields(f) + ("version" to JsonPrimitive(f.version)))

    /** The form field an API error code belongs to; null when it belongs to no single field ("courses" for course codes). */
    public fun fieldForCode(code: String, f: Form): String? = when (code) {
        "INVALID_BIRTH_DATE" -> "birthDate"
        "GUARDIAN_REQUIRED" -> when {
            f.guardianFirstName.isBlank() -> "guardianFirstName"
            f.guardianLastName.isBlank() -> "guardianLastName"
            else -> "guardianPhone"
        }
        "STUDENT_CONTACT_ADULT_ONLY" -> if (f.studentPhone.isNotBlank()) "studentPhone" else "studentEmail"
        "INVALID_PHONE" -> if (f.studentPhone.isNotBlank() && f.guardianPhone.isBlank()) "studentPhone" else "guardianPhone"
        "GRADE_REQUIRED", "GRADE_OUT_OF_RANGE" -> "schoolGrade"
        "GENDER_REQUIRED", "GENDER_MISMATCH" -> "gender"
        "AGE_OUT_OF_RANGE", "COURSE_FULL", "COURSE_ARCHIVED", "NO_ACTIVE_DISCOUNT", "INVALID_START_DATE", "DUPLICATE_COURSE", "TOO_MANY_COURSES" -> "courses"
        else -> null
    }

    /** Only a student the kurum added by hand can be deleted. */
    public fun canDelete(source: String): Boolean = source == "MANUAL"

    /** An enrolment an application opened ends through the application, not here. */
    public fun canEndHere(open: Boolean, applicationId: String?): Boolean = open && applicationId == null
}
