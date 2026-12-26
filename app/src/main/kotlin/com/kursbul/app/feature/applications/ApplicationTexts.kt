package com.kursbul.app.feature.applications

import android.content.res.Resources
import androidx.annotation.StringRes
import com.kursbul.app.R
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.textRes
import com.kursbul.core.applications.ApplicationStatuses
import com.kursbul.core.applications.ApplyField
import com.kursbul.core.applications.ApplyLimits
import com.kursbul.core.applications.ApplyProblem
import com.kursbul.core.applications.ApplyStep
import com.kursbul.core.applications.CourseRules
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.GuardianRelationship
import com.kursbul.core.model.RejectionReason
import com.kursbul.core.validation.ValidationError

/** The word of a status (web `t.status`): always a word in the pill, the colour only helps. */
@StringRes
fun ApplicationStatus.textRes(): Int = when (this) {
    ApplicationStatus.SUBMITTED -> R.string.status_submitted
    ApplicationStatus.IN_REVIEW -> R.string.status_in_review
    ApplicationStatus.TRYOUT_PENDING -> R.string.status_tryout_pending
    ApplicationStatus.ACCEPTED -> R.string.status_accepted
    ApplicationStatus.REJECTED -> R.string.status_rejected
    ApplicationStatus.WITHDRAWN -> R.string.status_withdrawn
    ApplicationStatus.LEFT -> R.string.status_left
    ApplicationStatus.REMOVED -> R.string.status_removed
    ApplicationStatus.COURSE_DELETED -> R.string.status_course_deleted
    ApplicationStatus.UNKNOWN -> R.string.status_unknown
}

/** The pill colour of a status, one per status as on the web (`.d3-theme .pill`). */
fun ApplicationStatus.pillKind(): PillKind = when (this) {
    ApplicationStatus.SUBMITTED -> PillKind.SENT
    ApplicationStatus.IN_REVIEW -> PillKind.INFO
    ApplicationStatus.TRYOUT_PENDING -> PillKind.WARNING
    ApplicationStatus.ACCEPTED -> PillKind.SUCCESS
    ApplicationStatus.REJECTED, ApplicationStatus.REMOVED, ApplicationStatus.COURSE_DELETED -> PillKind.DANGER
    ApplicationStatus.LEFT -> PillKind.LEFT
    ApplicationStatus.WITHDRAWN, ApplicationStatus.UNKNOWN -> PillKind.NEUTRAL
}

@StringRes
fun ApplyStep.nameRes(): Int = when (this) {
    ApplyStep.WHO -> R.string.apply_step_who
    ApplyStep.PERSON -> R.string.apply_step_person
    ApplyStep.GUARDIAN -> R.string.apply_step_guardian
    ApplyStep.HEALTH -> R.string.apply_step_health
    ApplyStep.CONSENT -> R.string.apply_step_consent
}

@StringRes
fun ApplicationRelationship.whoRes(): Int = when (this) {
    ApplicationRelationship.SELF -> R.string.apply_who_self
    ApplicationRelationship.CHILD -> R.string.apply_who_child
    ApplicationRelationship.OTHER, ApplicationRelationship.UNKNOWN -> R.string.apply_who_other
}

@StringRes
fun ApplicationRelationship.whoDescRes(): Int = when (this) {
    ApplicationRelationship.SELF -> R.string.apply_who_self_desc
    ApplicationRelationship.CHILD -> R.string.apply_who_child_desc
    ApplicationRelationship.OTHER, ApplicationRelationship.UNKNOWN -> R.string.apply_who_other_desc
}

@StringRes
fun GuardianRelationship.textRes(): Int = when (this) {
    GuardianRelationship.MOTHER -> R.string.apply_relationship_mother
    GuardianRelationship.FATHER -> R.string.apply_relationship_father
    GuardianRelationship.LEGAL_GUARDIAN, GuardianRelationship.UNKNOWN -> R.string.apply_relationship_legal_guardian
}

@StringRes
fun ApplicantGender.textRes(): Int = when (this) {
    ApplicantGender.FEMALE -> R.string.apply_gender_female
    ApplicantGender.MALE, ApplicantGender.UNKNOWN -> R.string.apply_gender_male
}

@StringRes
fun RejectionReason.textRes(): Int = when (this) {
    RejectionReason.DID_NOT_ATTEND_TRYOUT -> R.string.appdetail_reason_did_not_attend
    RejectionReason.AGE_NOT_SUITABLE -> R.string.appdetail_reason_age
    RejectionReason.TRYOUT_RESULT -> R.string.appdetail_reason_tryout
    RejectionReason.COURSE_FULL -> R.string.appdetail_reason_full
    RejectionReason.OTHER, RejectionReason.UNKNOWN -> R.string.appdetail_reason_other
}

/** "7. sınıf", "Üniversite" for 13. */
fun gradeText(grade: Int, resources: Resources): String =
    if (grade == ApplyLimits.GRADE_MAX) resources.getString(R.string.apply_grade_university) else resources.getString(R.string.apply_grade_option, grade)

/** The age range of the course in words, said at the birth date field; empty when the course has no age rule or asks the grade instead. */
fun ageRuleText(rules: CourseRules, resources: Resources): String = when {
    rules.asksGrade -> ""
    rules.ageMin != null && rules.ageMax != null -> resources.getString(R.string.apply_age_rule_between, rules.ageMin, rules.ageMax)
    rules.ageMin != null -> resources.getString(R.string.apply_age_rule_from, rules.ageMin)
    rules.ageMax != null -> resources.getString(R.string.apply_age_rule_up_to, rules.ageMax)
    else -> ""
}

/** The grade range of the course in words, said at the grade field. */
fun gradeRuleText(rules: CourseRules, resources: Resources): String {
    val min = rules.gradeMin?.let { gradeText(it, resources) }
    val max = rules.gradeMax?.let { gradeText(it, resources) }
    return when {
        rules.allGradeLevels -> resources.getString(R.string.apply_grade_rule_all)
        min != null && max != null -> resources.getString(R.string.apply_grade_rule_between, min, max)
        min != null -> resources.getString(R.string.apply_grade_rule_from, min)
        max != null -> resources.getString(R.string.apply_grade_rule_up_to, max)
        else -> resources.getString(R.string.apply_grade_rule_all)
    }
}

/** The problems whose sentence is the same whatever the course says; the others ([problemText]) need the course or a number. */
@StringRes
fun ApplyProblem.fixedRes(): Int? = when (this) {
    ApplyProblem.NAME_REQUIRED -> ValidationError.NAME_REQUIRED.textRes()
    ApplyProblem.NAME_TOO_LONG -> ValidationError.NAME_TOO_LONG.textRes()
    ApplyProblem.NAME_INVALID -> ValidationError.NAME_INVALID.textRes()
    ApplyProblem.BIRTH_DATE_REQUIRED -> R.string.apply_err_birth_date_required
    ApplyProblem.BIRTH_DATE_INVALID -> R.string.validation_birth_date_invalid
    ApplyProblem.AGE_OUT_OF_RANGE -> R.string.apply_err_age_out_of_range
    ApplyProblem.GRADE_REQUIRED -> R.string.apply_err_grade_required
    ApplyProblem.GENDER_REQUIRED -> R.string.apply_err_gender_required
    ApplyProblem.GUARDIAN_PHONE_REQUIRED -> R.string.apply_err_guardian_phone_required
    ApplyProblem.GUARDIAN_RELATIONSHIP_REQUIRED -> R.string.apply_err_guardian_relationship_required
    ApplyProblem.BODY_BOTH -> R.string.apply_err_body_both
    ApplyProblem.PRIVACY_CONSENT -> R.string.apply_err_privacy_consent
    ApplyProblem.GUARDIAN_CONSENT -> R.string.apply_err_guardian_consent
    ApplyProblem.HEALTH_CONSENT -> R.string.apply_err_health_consent
    ApplyProblem.WARNINGS_ACK -> R.string.apply_err_warnings_ack
    ApplyProblem.GRADE_OUTSIDE, ApplyProblem.GENDER_MISMATCH, ApplyProblem.HEIGHT_RANGE, ApplyProblem.WEIGHT_RANGE, ApplyProblem.TOO_LONG -> null
}

/** The sentence under a field for [problem]. */
fun problemText(problem: ApplyProblem, field: ApplyField, rules: CourseRules, resources: Resources): String {
    problem.fixedRes()?.let { return resources.getString(it) }
    return when (problem) {
        ApplyProblem.GRADE_OUTSIDE -> resources.getString(R.string.apply_err_grade_outside, gradeRuleText(rules, resources))
        ApplyProblem.GENDER_MISMATCH ->
            resources.getString(if (rules.genderRule == ApplicantGender.FEMALE) R.string.apply_gender_rule_female else R.string.apply_gender_rule_male)
        ApplyProblem.HEIGHT_RANGE -> resources.getString(R.string.apply_err_height_range, ApplyLimits.HEIGHT_MIN, ApplyLimits.HEIGHT_MAX)
        ApplyProblem.WEIGHT_RANGE -> resources.getString(R.string.apply_err_weight_range, ApplyLimits.WEIGHT_MIN, ApplyLimits.WEIGHT_MAX)
        else -> resources.getString(R.string.apply_err_too_long, limitOf(field))
    }
}

/** The longest text a field takes. */
fun limitOf(field: ApplyField): Int = when (field) {
    ApplyField.NOTES -> ApplyLimits.NOTES
    ApplyField.SUPPORT_NEEDS_TEXT -> ApplyLimits.SUPPORT_TEXT
    else -> ApplyLimits.PHONE
}
