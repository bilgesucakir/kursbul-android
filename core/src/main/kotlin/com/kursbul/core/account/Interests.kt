package com.kursbul.core.account

import java.text.Collator
import java.util.Locale

/** The most branches one account can follow (the API refuses more with 400 `VALIDATION_FAILED`). */
public const val MAX_INTERESTS: Int = 20

/** Something with a Turkish and an English name (a branch, a followed branch). */
public interface Named {
    public val nameTr: String
    public val nameEn: String
}

/** The name in the language of [locale] (English for `en`, Turkish otherwise). */
public fun Named.nameIn(locale: Locale): String = if (locale.language == "en") nameEn else nameTr

/** The answer of [toggleInterest]: the new ids, and whether a tick was refused because the limit is reached. */
public data class Toggle(val ids: List<Int>, val blocked: Boolean)

/**
 * Ticks or unticks one branch (the web `toggleInterest`). Unticking always works; ticking past [max] changes nothing and says so.
 * Never changes the list it is given.
 */
public fun toggleInterest(selected: List<Int>, id: Int, on: Boolean, max: Int = MAX_INTERESTS): Toggle {
    val has = id in selected
    if (!on) return Toggle(if (has) selected - id else selected.toList(), blocked = false)
    if (has) return Toggle(selected.toList(), blocked = false)
    if (selected.size >= max) return Toggle(selected.toList(), blocked = true)
    return Toggle(selected + id, blocked = false)
}

/** True when both hold the same ids, whatever the order (the API keeps a set). */
public fun sameSelection(a: Collection<Int>, b: Collection<Int>): Boolean = a.toSet() == b.toSet()

/** Sorted by name in the alphabet of [locale] (Turkish letters in their own places). Does not change the list given. */
public fun <T : Named> sortByName(list: List<T>, locale: Locale): List<T> {
    val collator = Collator.getInstance(locale)
    return list.sortedWith { p, q -> collator.compare(p.nameIn(locale), q.nameIn(locale)) }
}

/**
 * The items whose name contains [query]. Lower-casing follows [locale], so in Turkish "I" finds "ı" and "İ" finds "i".
 * An empty query keeps everything.
 */
public fun <T : Named> filterByName(list: List<T>, query: String, locale: Locale): List<T> {
    val q = query.trim().lowercase(locale)
    if (q.isEmpty()) return list.toList()
    return list.filter { it.nameIn(locale).lowercase(locale).contains(q) }
}

/** How many branches a group shows before "+ Daha fazla" (the web `FIRST_SHOWN`). */
public const val FIRST_SHOWN: Int = 10

/**
 * The branches a group shows (the web `shown`): all of them while searching, after "+ Daha fazla" ([opened]) or when there are few;
 * otherwise the first [first] plus any chosen one further down, so a choice is never hidden.
 */
public fun <T> shownBranches(items: List<T>, selected: Collection<Int>, query: String, opened: Boolean, id: (T) -> Int, first: Int = FIRST_SHOWN): List<T> {
    if (query.isNotBlank() || opened || items.size <= first) return items
    return items.filterIndexed { i, b -> i < first || id(b) in selected }
}
