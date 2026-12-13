package com.kursbul.app.feature.search

import androidx.annotation.StringRes
import com.kursbul.app.R
import com.kursbul.core.model.AccessibilityFeature
import com.kursbul.core.model.CourseDisabilityApproach
import com.kursbul.core.model.CourseGender
import com.kursbul.core.model.CourseLevel
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.DisabilityType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.model.LocationMode
import com.kursbul.core.model.PeriodType
import com.kursbul.core.model.ProviderDisabilityApproach
import com.kursbul.core.model.ProviderType

/** The words of the API enums, as string resources (the web `courses.*` and `provider.*` texts). Null: an unknown value, show nothing. */
object EnumTexts {
    @StringRes
    fun type(value: CourseType): Int? = when (value) {
        CourseType.SPORTS -> R.string.type_sports
        CourseType.ART -> R.string.type_art
        CourseType.MUSIC -> R.string.type_music
        CourseType.CRAFTS_HOBBIES -> R.string.type_crafts
        CourseType.EDUCATION -> R.string.type_education
        CourseType.UNKNOWN -> null
    }

    @StringRes
    fun format(value: LessonFormat): Int? = when (value) {
        LessonFormat.GROUP -> R.string.format_group
        LessonFormat.ONE_TO_ONE -> R.string.format_one_to_one
        LessonFormat.UNKNOWN -> null
    }

    @StringRes
    fun gender(value: CourseGender): Int? = when (value) {
        CourseGender.ALL -> R.string.gender_all
        CourseGender.MALE -> R.string.gender_male
        CourseGender.FEMALE -> R.string.gender_female
        CourseGender.UNKNOWN -> null
    }

    @StringRes
    fun level(value: CourseLevel): Int? = when (value) {
        CourseLevel.BEGINNER -> R.string.level_beginner
        CourseLevel.INTERMEDIATE -> R.string.level_intermediate
        CourseLevel.ADVANCED -> R.string.level_advanced
        CourseLevel.UNKNOWN -> null
    }

    @StringRes
    fun period(value: PeriodType): Int? = when (value) {
        PeriodType.ALL_YEAR -> R.string.period_all_year
        PeriodType.SEASONAL -> R.string.period_seasonal
        PeriodType.FIXED_DURATION -> R.string.period_fixed
        PeriodType.UNKNOWN -> null
    }

    /** A venue course has no extra word (its place is the district). */
    @StringRes
    fun placeMode(value: LocationMode): Int? = when (value) {
        LocationMode.ONLINE -> R.string.place_online
        LocationMode.TO_BE_AGREED -> R.string.place_to_be_agreed
        LocationMode.CLIENT_HOME -> R.string.place_client_home
        LocationMode.OUTDOORS -> R.string.place_outdoors
        LocationMode.VENUE, LocationMode.UNKNOWN -> null
    }

    @StringRes
    fun providerType(value: ProviderType): Int? = when (value) {
        ProviderType.CLUB -> R.string.provider_type_club
        ProviderType.SCHOOL -> R.string.provider_type_school
        ProviderType.MUNICIPALITY -> R.string.provider_type_municipality
        ProviderType.INDIVIDUAL -> R.string.provider_type_individual
        ProviderType.UNKNOWN -> null
    }

    @StringRes
    fun disability(value: DisabilityType): Int? = when (value) {
        DisabilityType.PHYSICAL -> R.string.disability_physical
        DisabilityType.VISUAL -> R.string.disability_visual
        DisabilityType.HEARING -> R.string.disability_hearing
        DisabilityType.INTELLECTUAL -> R.string.disability_intellectual
        DisabilityType.AUTISM_SPECTRUM -> R.string.disability_autism
        DisabilityType.OTHER -> R.string.disability_other
        DisabilityType.UNKNOWN -> null
    }

    /** The course page says nothing for STANDARD (not adapted). */
    @StringRes
    fun courseApproach(value: CourseDisabilityApproach): Int? = when (value) {
        CourseDisabilityApproach.INCLUSIVE -> R.string.approach_inclusive
        CourseDisabilityApproach.DISABILITY_SPECIFIC -> R.string.approach_disability_specific
        CourseDisabilityApproach.STANDARD, CourseDisabilityApproach.UNKNOWN -> null
    }

    @StringRes
    fun providerApproach(value: ProviderDisabilityApproach): Int? = when (value) {
        ProviderDisabilityApproach.INCLUSIVE -> R.string.approach_inclusive
        ProviderDisabilityApproach.DISABILITY_SPECIFIC -> R.string.approach_disability_specific
        ProviderDisabilityApproach.BOTH -> R.string.approach_both
        ProviderDisabilityApproach.UNKNOWN -> null
    }

    @StringRes
    fun feature(value: AccessibilityFeature): Int? = when (value) {
        AccessibilityFeature.STEP_FREE_ACCESS -> R.string.feature_step_free
        AccessibilityFeature.LIFT_OR_SINGLE_FLOOR -> R.string.feature_lift
        AccessibilityFeature.ACCESSIBLE_TOILET -> R.string.feature_toilet
        AccessibilityFeature.ACCESSIBLE_CHANGING_ROOM -> R.string.feature_changing_room
        AccessibilityFeature.ACCESSIBLE_PARKING -> R.string.feature_parking
        AccessibilityFeature.UNKNOWN -> null
    }
}
