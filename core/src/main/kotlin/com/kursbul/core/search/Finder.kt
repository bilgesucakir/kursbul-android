package com.kursbul.core.search

import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import java.util.Locale

/** The five steps of "Kurs bulmama yardım et" (the web `finder.ts`). Every answer is optional ("Fark etmez"). */
public enum class FinderStep { WHO, AGE, INTEREST, PLACE, FORMAT }

public enum class FinderWho { SELF, CHILD }

/** A city with an optional district. (The web also offers the device position; the phone does not ask for the location permission here.) */
public data class FinderPlace(val cityId: Int, val districtId: Int? = null)

/** A position, two decimals (about 1 km): a shared address must not carry an exact one. */
public data class FinderPoint(val lat: Double, val lng: Double)

public data class FinderAnswers(
    val who: FinderWho? = null,
    val age: Int? = null,
    val type: CourseType? = null,
    val branchId: Int? = null,
    val place: FinderPlace? = null,
    /** The device position (rounded to about 1 km) instead of a city; one place at a time. */
    val point: FinderPoint? = null,
    val format: LessonFormat? = null,
)

/** What can be left out to widen the search, narrowest answer first. */
public enum class Widen { BRANCH, FORMAT, PLACE, AGE }

public object Finder {
    /** How many matches the dialog lists; "Tüm sonuçları gör" has the rest. */
    public const val RESULTS: Int = 5

    /** The ages offered as taps for a child (the API takes 0 to 120). */
    public val CHILD_AGES: List<Int> = (3..17).toList()
    public const val ADULT_MIN_AGE: Int = 18
    public const val ADULT_MAX_AGE: Int = 99

    /** A word in lower case inside a sentence, with Turkish rules for Turkish (İ → i, I → ı): "Spor" → "spor", "İş" → "iş". */
    public fun lowerFor(text: String, locale: Locale): String = text.lowercase(locale)

    /** Is this a usable age for this person? A child is 3 to 17, an adult 18 to 99; a skipped "who" allows both. */
    public fun validAge(value: Int, who: FinderWho?): Boolean = when (who) {
        FinderWho.CHILD -> value in CHILD_AGES.first()..CHILD_AGES.last()
        null -> value in CHILD_AGES.first()..ADULT_MAX_AGE
        FinderWho.SELF -> value in ADULT_MIN_AGE..ADULT_MAX_AGE
    }

    /** Reads the age box: whole numbers only; anything else is no answer. */
    public fun parseAgeInput(text: String, who: FinderWho?): Int? {
        val v = text.trim()
        if (!Regex("^\\d{1,3}$").matches(v)) return null
        val n = v.toInt()
        return if (validAge(n, who)) n else null
    }

    public fun nextStep(step: FinderStep): FinderStep? = FinderStep.entries.getOrNull(step.ordinal + 1)

    public fun previousStep(step: FinderStep): FinderStep? = FinderStep.entries.getOrNull(step.ordinal - 1)

    /** "2 / 5": the 1-based position of a step. */
    public fun stepNumber(step: FinderStep): Int = step.ordinal + 1

    /** Picking another kind of person drops an age that no longer fits. */
    public fun withWho(a: FinderAnswers, who: FinderWho?): FinderAnswers {
        val next = a.copy(who = who)
        return if (next.age != null && !validAge(next.age, next.who)) next.copy(age = null) else next
    }

    /** Another course type makes the branch of the old one meaningless. */
    public fun withType(a: FinderAnswers, type: CourseType?): FinderAnswers = a.copy(type = type, branchId = null)

    /** The search filters of the answers. A district needs its city (the filters drop one without). */
    public fun buildFilters(a: FinderAnswers): SearchFilters = SearchFilters(
        age = a.age,
        types = a.type?.let { setOf(it) } ?: emptySet(),
        branchIds = if (a.type != null && a.branchId != null) setOf(a.branchId) else emptySet(),
        cityId = a.place?.cityId,
        districtId = a.place?.districtId,
        lat = a.point?.lat,
        lng = a.point?.lng,
        lessonFormat = a.format?.let { setOf(it) } ?: emptySet(),
    ).normalized()

    public fun widenOptions(a: FinderAnswers): List<Widen> = buildList {
        if (a.branchId != null) add(Widen.BRANCH)
        if (a.format != null) add(Widen.FORMAT)
        if (a.place != null || a.point != null) add(Widen.PLACE)
        if (a.age != null) add(Widen.AGE)
    }

    public fun widen(a: FinderAnswers, what: Widen): FinderAnswers = when (what) {
        Widen.BRANCH -> a.copy(branchId = null)
        Widen.FORMAT -> a.copy(format = null)
        Widen.PLACE -> a.copy(place = null, point = null)
        Widen.AGE -> a.copy(age = null)
    }

    /** Has the person answered anything at all? (Everything skipped: the results are simply the newest courses.) */
    public fun hasAnswers(a: FinderAnswers): Boolean = a.age != null || a.type != null || a.place != null || a.point != null || a.format != null
}
