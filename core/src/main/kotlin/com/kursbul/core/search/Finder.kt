package com.kursbul.core.search

import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import java.util.Locale

/** The seven steps of "Kurs bulmama yardım et" (the web `finder.ts`). Every answer is optional ("Fark etmez"). */
public enum class FinderStep { WHO, AGE, INTEREST, PLACE, DAYS, FORMAT, BUDGET }

public enum class FinderWho { SELF, CHILD }

/** A city with an optional district. */
public data class FinderPlace(val cityId: Int, val districtId: Int? = null)

/** A position, two decimals (about 1 km): a shared address must not carry an exact one. */
public data class FinderPoint(val lat: Double, val lng: Double)

public data class FinderAnswers(
    val who: FinderWho? = null,
    val age: Int? = null,
    val type: CourseType? = null,
    /** More than one branch of the type can be chosen. */
    val branchIds: Set<Int> = emptySet(),
    val place: FinderPlace? = null,
    /** The device position (rounded to about 1 km) instead of a city; one place at a time. */
    val point: FinderPoint? = null,
    /** 1 = Monday ... 7 = Sunday. */
    val days: Set<Int> = emptySet(),
    val format: LessonFormat? = null,
    /** The most to pay a month, one of [Finder.BUDGETS], or [Finder.FREE]. */
    val budget: Int? = null,
    val freeTrial: Boolean = false,
)

/** What can be left out to widen the search, narrowest answer first. */
public enum class Widen { BRANCH, DAYS, BUDGET, TRIAL, FORMAT, PLACE, AGE }

public object Finder {
    /** How many matches the dialog lists; "Tüm sonuçları gör" has the rest. */
    public const val RESULTS: Int = 5

    /** The budget of a free course. */
    public const val FREE: Int = 0

    /** The monthly amounts offered as taps, in lira. */
    public val BUDGETS: List<Int> = listOf(500, 1000, 2000)
    public val WEEKDAYS: Set<Int> = (1..5).toSet()
    public val WEEKEND: Set<Int> = setOf(6, 7)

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

    /** "2 / 7": the 1-based position of a step. */
    public fun stepNumber(step: FinderStep): Int = step.ordinal + 1

    /** Picking another kind of person drops an age that no longer fits. */
    public fun withWho(a: FinderAnswers, who: FinderWho?): FinderAnswers {
        val next = a.copy(who = who)
        return if (next.age != null && !validAge(next.age, next.who)) next.copy(age = null) else next
    }

    /** One branch on or off. */
    public fun withBranch(a: FinderAnswers, id: Int): FinderAnswers =
        a.copy(branchIds = if (id in a.branchIds) a.branchIds - id else a.branchIds + id)

    /** One day, or a shortcut's days, on; when all of them are on already, off. */
    public fun withDays(a: FinderAnswers, days: Set<Int>): FinderAnswers =
        a.copy(days = if (a.days.containsAll(days)) a.days - days else a.days + days)

    /** Another course type makes the branches of the old one meaningless. */
    public fun withType(a: FinderAnswers, type: CourseType?): FinderAnswers = a.copy(type = type, branchIds = if (type == a.type) a.branchIds else emptySet())

    /** The search filters of the answers. A district needs its city (the filters drop one without). */
    public fun buildFilters(a: FinderAnswers): SearchFilters = SearchFilters(
        age = a.age,
        types = a.type?.let { setOf(it) } ?: emptySet(),
        branchIds = if (a.type != null) a.branchIds else emptySet(),
        cityId = a.place?.cityId,
        districtId = a.place?.districtId,
        lat = a.point?.lat,
        lng = a.point?.lng,
        days = a.days,
        lessonFormat = a.format?.let { setOf(it) } ?: emptySet(),
        free = if (a.budget == FREE) true else null,
        maxPrice = a.budget?.takeIf { it != FREE },
        freeTrial = a.freeTrial,
    ).normalized()

    public fun widenOptions(a: FinderAnswers): List<Widen> = buildList {
        if (a.branchIds.isNotEmpty()) add(Widen.BRANCH)
        if (a.days.isNotEmpty()) add(Widen.DAYS)
        if (a.budget != null) add(Widen.BUDGET)
        if (a.freeTrial) add(Widen.TRIAL)
        if (a.format != null) add(Widen.FORMAT)
        if (a.place != null || a.point != null) add(Widen.PLACE)
        if (a.age != null) add(Widen.AGE)
    }

    public fun widen(a: FinderAnswers, what: Widen): FinderAnswers = when (what) {
        Widen.BRANCH -> a.copy(branchIds = emptySet())
        Widen.DAYS -> a.copy(days = emptySet())
        Widen.BUDGET -> a.copy(budget = null)
        Widen.TRIAL -> a.copy(freeTrial = false)
        Widen.FORMAT -> a.copy(format = null)
        Widen.PLACE -> a.copy(place = null, point = null)
        Widen.AGE -> a.copy(age = null)
    }

    /** Has the person answered anything at all? (Everything skipped: the results are simply the newest courses.) */
    public fun hasAnswers(a: FinderAnswers): Boolean =
        a.age != null || a.type != null || a.place != null || a.point != null || a.days.isNotEmpty() || a.format != null || a.budget != null || a.freeTrial
}
