package com.kursbul.app.feature.panel.students

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.kursbul.app.R
import com.kursbul.app.feature.applications.gradeText
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.panel.courses.LabeledSwitch
import com.kursbul.app.ui.components.BirthDateFields
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.textRes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.ApiError
import com.kursbul.core.panel.StudentFieldProblem
import com.kursbul.core.panel.StudentForms
import com.kursbul.core.panel.StudentProblem
import java.time.LocalDate
import java.time.ZoneId

internal val TR_ZONE: ZoneId = ZoneId.of("Europe/Istanbul")
internal fun today(): LocalDate = LocalDate.now(TR_ZONE)

/** The student pages' API error texts (web `errors` for docs 30 and 31); anything else is the general one. */
@StringRes
internal fun studentErrorRes(e: Throwable): Int = when ((e as? ApiError)?.code) {
    "PLAN_FEATURE_NOT_INCLUDED" -> R.string.pstu_err_plan
    "STUDENT_NOT_FOUND" -> R.string.pstu_err_not_found
    "ENROLMENT_NOT_FOUND" -> R.string.pstu_err_enrolment_not_found
    "INVALID_BIRTH_DATE" -> R.string.pstu_err_birth
    "GUARDIAN_REQUIRED" -> R.string.pstu_err_guardian
    "STUDENT_CONTACT_ADULT_ONLY" -> R.string.pstu_v_adult_only
    "AGE_OUT_OF_RANGE" -> R.string.pstu_err_age
    "GENDER_REQUIRED" -> R.string.pstu_err_gender_required
    "GENDER_MISMATCH" -> R.string.pstu_err_gender_mismatch
    "GRADE_REQUIRED" -> R.string.pstu_err_grade_required
    "GRADE_OUT_OF_RANGE" -> R.string.pstu_err_grade_range
    "INVALID_START_DATE" -> R.string.pstu_err_start
    "INVALID_END_DATE" -> R.string.pstu_err_end
    "INVALID_FIRST_DUES_PERIOD" -> R.string.pstu_err_first_dues
    "PERSONAL_AMOUNT_ON_FREE_COURSE" -> R.string.pstu_err_amount_free
    "COURSE_FULL" -> R.string.pstu_err_full
    "DUPLICATE_COURSE" -> R.string.pstu_err_duplicate
    "TOO_MANY_COURSES" -> R.string.pstu_err_too_many
    "ALREADY_ENROLLED" -> R.string.pstu_err_already
    "STUDENT_PASSIVE" -> R.string.pstu_err_passive
    "ENROLMENT_ALREADY_ENDED" -> R.string.pstu_err_already_ended
    "ENROLMENT_FROM_APPLICATION" -> R.string.pstu_from_application
    "STUDENT_HAS_APPLICATION_ENROLMENTS" -> R.string.pstu_err_has_application
    "STUDENT_FROM_APPLICATION" -> R.string.pstu_err_from_application
    "STUDENT_NOT_MANUAL" -> R.string.pstu_err_not_manual
    "STUDENT_HAS_EQUIPMENT_OUT" -> R.string.pstu_err_equipment
    "COURSE_ARCHIVED" -> R.string.pstu_err_archived
    "INVALID_PHONE" -> R.string.pstu_err_phone
    "STALE_VERSION" -> R.string.pstu_stale
    "TOO_MANY_REQUESTS" -> R.string.error_rate_limit
    else -> R.string.pset_error
}

@StringRes
internal fun sourceRes(source: String): Int = when (source) {
    "APPLICATION" -> R.string.pstu_source_application
    "JOIN_CODE" -> R.string.pstu_source_join
    else -> R.string.pstu_source_manual
}

@Composable
internal fun StudentFieldProblem.text(): String = when {
    validation != null -> stringResource(validation!!.textRes())
    else -> when (student) {
        StudentProblem.BIRTH_REQUIRED -> stringResource(R.string.pstu_v_birth_required)
        StudentProblem.BIRTH_INVALID -> stringResource(R.string.pstu_v_birth_invalid)
        StudentProblem.GUARDIAN_CONTACT -> stringResource(R.string.pstu_v_guardian_contact)
        StudentProblem.ADULT_ONLY -> stringResource(R.string.pstu_v_adult_only)
        StudentProblem.TOO_LONG -> stringResource(R.string.pstu_v_too_long, max)
        StudentProblem.GRADE_RANGE -> stringResource(R.string.pstu_v_grade)
        StudentProblem.START_DATE, null -> stringResource(R.string.pstu_err_start)
    }
}

/**
 * The student's form (web StudentFormFields): personal details, the guardian (required under 18), the student's own contact (18 and
 * over only) and a note. [errors] are the checks of the form; [apiField] / [apiText] put an API answer under its field.
 */
@Composable
internal fun StudentFormFields(
    form: StudentForms.Form,
    errors: Map<String, StudentFieldProblem>,
    apiField: String?,
    @StringRes apiText: Int?,
    enabled: Boolean,
    onChange: (StudentForms.Form) -> Unit,
) {
    val colors = KursbulTheme.colors
    val resources = LocalResources.current
    val now = today()
    val age = StudentForms.age(form, now)
    val minor = age != null && age < 18
    val apiMsg = apiText?.let { stringResource(it) }

    @Composable
    fun err(field: String): String? = errors[field]?.text() ?: apiMsg.takeIf { apiField == field }

    PanelGroupCard(title = stringResource(R.string.pstu_personal), tone = PanelTone.SPORTS) {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
            KursbulTextField(stringResource(R.string.field_first_name), form.firstName, { onChange(form.copy(firstName = it.take(100))) }, error = err("firstName"), enabled = enabled)
            KursbulTextField(stringResource(R.string.field_last_name), form.lastName, { onChange(form.copy(lastName = it.take(100))) }, error = err("lastName"), enabled = enabled)
            BirthDateFields(
                day = form.day,
                month = form.month,
                year = form.year,
                onDay = { onChange(form.copy(day = it)) },
                onMonth = { onChange(form.copy(month = it)) },
                onYear = { onChange(form.copy(year = it)) },
                error = err("birthDate"),
                note = age?.let { stringResource(R.string.pstu_age, it) } ?: stringResource(R.string.pstu_birth_hint),
                minAge = 0,
                maxAge = 100,
            )
            LabeledSwitch(
                label = stringResource(R.string.apply_gender),
                options = listOf("" to stringResource(R.string.pstu_none), "FEMALE" to stringResource(R.string.apply_gender_female), "MALE" to stringResource(R.string.apply_gender_male)),
                selected = form.gender,
                onSelect = { onChange(form.copy(gender = it)) },
            )
            err("gender")?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error) }
            LabeledDropdown(
                label = stringResource(R.string.apply_grade),
                options = listOf<Pair<Int?, String>>(null to stringResource(R.string.pstu_none)) + (1..13).map { it to gradeText(it, resources) },
                selected = form.schoolGrade,
                onSelect = { onChange(form.copy(schoolGrade = it)) },
            )
            err("schoolGrade")?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error) }
        }
    }
    PanelGroupCard(title = stringResource(R.string.pstu_guardian), tone = PanelTone.ART) {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
            Text(stringResource(if (minor) R.string.pstu_guardian_minor else R.string.pstu_guardian_adult), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            KursbulTextField(stringResource(R.string.apply_guardian_first_name), form.guardianFirstName, { onChange(form.copy(guardianFirstName = it.take(100))) }, error = err("guardianFirstName"), enabled = enabled)
            KursbulTextField(stringResource(R.string.apply_guardian_last_name), form.guardianLastName, { onChange(form.copy(guardianLastName = it.take(100))) }, error = err("guardianLastName"), enabled = enabled)
            KursbulTextField(
                stringResource(R.string.apply_guardian_phone), form.guardianPhone, { onChange(form.copy(guardianPhone = it.take(StudentForms.PHONE_MAX))) },
                error = err("guardianPhone"), keyboardType = KeyboardType.Phone, enabled = enabled,
            )
            KursbulTextField(
                stringResource(R.string.pstu_guardian_email), form.guardianEmail, { onChange(form.copy(guardianEmail = it.take(254))) },
                error = err("guardianEmail"), keyboardType = KeyboardType.Email, enabled = enabled,
            )
            LabeledDropdown(
                label = stringResource(R.string.apply_guardian_relationship),
                options = listOf(
                    "" to stringResource(R.string.pstu_none),
                    "MOTHER" to stringResource(R.string.apply_relationship_mother),
                    "FATHER" to stringResource(R.string.apply_relationship_father),
                    "LEGAL_GUARDIAN" to stringResource(R.string.apply_relationship_legal_guardian),
                ),
                selected = form.guardianRelationship,
                onSelect = { onChange(form.copy(guardianRelationship = it)) },
            )
        }
    }
    PanelGroupCard(title = stringResource(R.string.pstu_contact), tone = PanelTone.MUSIC) {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
            if (minor) Text(stringResource(R.string.pstu_v_adult_only), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            KursbulTextField(
                stringResource(R.string.pstu_student_phone), form.studentPhone, { onChange(form.copy(studentPhone = it.take(StudentForms.PHONE_MAX))) },
                error = err("studentPhone"), keyboardType = KeyboardType.Phone, enabled = enabled && (!minor || form.studentPhone.isNotEmpty()),
            )
            KursbulTextField(
                stringResource(R.string.pstu_student_email), form.studentEmail, { onChange(form.copy(studentEmail = it.take(254))) },
                error = err("studentEmail"), keyboardType = KeyboardType.Email, enabled = enabled && (!minor || form.studentEmail.isNotEmpty()),
            )
            KursbulTextField(
                stringResource(R.string.pstu_note), form.note, { onChange(form.copy(note = it.take(StudentForms.NOTE_MAX))) },
                error = err("note"), singleLine = false, enabled = enabled,
            )
        }
    }
}

/** "İndirimli fiyat bu öğrenciye kalsın", only for a course with a running discount (web StudentEnrolments, StudentCoursePicker). */
@Composable
internal fun KeepDiscountRow(c: com.kursbul.core.model.PanelCourse, checked: Boolean, onChange: (Boolean) -> Unit) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    com.kursbul.app.feature.panel.courses.CheckRow(
        text = stringResource(R.string.pstu_keep_discount),
        checked = checked,
        onChange = onChange,
        hint = c.discountedPriceAmount?.let { stringResource(R.string.pstu_keep_discount_hint, com.kursbul.app.feature.search.PriceFormat.money(it, "TRY", locale)) },
    )
}
