package com.kursbul.app.feature.search

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.CourseType
import java.util.Locale

/** The text pieces of a course card, built from string resources in the current language. */
@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** "ders", "ay", "dönem", "yıl", "tek sefer" for [PriceFormat]. */
@Composable
fun priceUnits(): PriceUnits = PriceUnits(
    session = stringResource(R.string.price_unit_session),
    month = stringResource(R.string.price_unit_month),
    term = stringResource(R.string.price_unit_term),
    year = stringResource(R.string.price_unit_year),
    oneTime = stringResource(R.string.price_one_time),
)

/** The branch name in the current language, or the one the kurum typed. */
fun branchText(card: CourseCard, locale: Locale): String {
    val branch = card.branch
    if (branch != null) {
        val name = if (locale.language == "en") branch.nameEn ?: branch.nameTr else branch.nameTr ?: branch.nameEn
        if (!name.isNullOrBlank()) return name
    }
    return card.customBranchName.orEmpty()
}

/** "8–12 yaş" for most courses, the grades for Eğitim; empty when the course gives neither. */
fun agesText(card: CourseCard, resources: Resources): String =
    if (card.type == CourseType.EDUCATION) gradesText(card, resources) else ageRangeText(card.ageMin, card.ageMax, resources)

fun ageRangeText(min: Int?, max: Int?, resources: Resources): String = when {
    min != null && max != null -> if (min == max) resources.getString(R.string.age_single, min) else resources.getString(R.string.age_range, min, max)
    min != null -> resources.getString(R.string.age_from, min)
    max != null -> resources.getString(R.string.age_to, max)
    else -> ""
}

private fun gradesText(card: CourseCard, resources: Resources): String = gradesText(card.allGradeLevels, card.gradeMin, card.gradeMax, resources)

/** "3.–5. sınıf", "Tüm sınıflar"; empty when none is given (also for the kurum panel course page). */
fun gradesText(allGradeLevels: Boolean, min: Int?, max: Int?, resources: Resources): String {
    if (allGradeLevels) return resources.getString(R.string.grade_all)
    fun grade(n: Int) = if (n == UNIVERSITY_GRADE) resources.getString(R.string.grade_university) else resources.getString(R.string.grade_number, n)
    return when {
        min != null && max != null -> if (min == max) grade(min) else resources.getString(R.string.grade_range, grade(min), grade(max))
        min != null -> resources.getString(R.string.grade_from, grade(min))
        max != null -> resources.getString(R.string.grade_to, grade(max))
        else -> ""
    }
}

private const val UNIVERSITY_GRADE = 13

/** "Çevrimiçi", "Açık havada"... and the district: the where-line of a row. */
fun placeText(card: CourseCard, resources: Resources): String {
    val mode = EnumTexts.placeMode(card.locationMode)?.let { resources.getString(it) }.orEmpty()
    val area = card.districtName ?: if (mode.isEmpty()) card.cityName else null
    return listOfNotNull(mode.ifEmpty { null }, area?.ifEmpty { null }).joinToString(", ")
}

/** "Salı, Perşembe 17:30–19:00 · +1 gün daha". */
fun scheduleLine(card: CourseCard, resources: Resources): String {
    val summary = CourseText.scheduleSummary(
        card.schedule,
        resources.getStringArray(R.array.days_long).toList(),
        resources.getStringArray(R.array.days_short).toList(),
    )
    val more = if (summary.more > 0) listOf(resources.getQuantityString(R.plurals.schedule_more, summary.more, summary.more)) else emptyList()
    return (summary.groups + more).joinToString(" · ")
}

/** "8–12 yaş, Grup". */
fun peopleLine(card: CourseCard, resources: Resources): String {
    val format = EnumTexts.format(card.lessonFormat)?.let { resources.getString(it) }.orEmpty()
    return listOf(agesText(card, resources), format).filter { it.isNotEmpty() }.joinToString(", ")
}
