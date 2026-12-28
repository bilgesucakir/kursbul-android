package com.kursbul.core.search

import com.kursbul.core.model.CourseType
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** The orders of Kurslarım and Başvurularım (iOS docs/filter-names.md); the API sends both newest first. */
public enum class OwnSort { NEWEST, OLDEST, NAME_ASC, NAME_DESC }

/** What the tools of Kurslarım and Başvurularım look at in a row. */
public data class OwnRow(val type: CourseType?, val course: String, val provider: String, val student: String)

/**
 * Search, filters and order of Kurslarım and Başvurularım. The API has none for these two lists and an account has few rows, so the pages
 * read every row and do it themselves (the same rules as iOS OwnListRules).
 */
public data class OwnQuery(
    val text: String = "",
    val type: CourseType? = null,
    val student: String? = null,
    val provider: String? = null,
    val sort: OwnSort = OwnSort.NEWEST,
) {
    /** How many filters are chosen; the search and the order are not filters. */
    val active: Int get() = listOfNotNull(type, student, provider).size
    val narrowed: Boolean get() = active > 0 || text.isNotBlank()

    /** Without the search and the filters; the order stays. */
    public fun cleared(): OwnQuery = OwnQuery(sort = sort)

    public fun <T> apply(items: List<T>, row: (T) -> OwnRow): List<T> {
        val words = fold(text).split(' ').filter { it.isNotEmpty() }
        val found = items.filter { item ->
            val r = row(item)
            val line = fold("${r.course} ${r.provider} ${r.student}")
            words.all { it in line } && (type == null || r.type == type) && (student == null || r.student == student) && (provider == null || r.provider == provider)
        }
        val byName = Comparator<T> { a, b -> collator().compare(row(a).course, row(b).course) }
        return when (sort) {
            OwnSort.NEWEST -> found
            OwnSort.OLDEST -> found.reversed()
            OwnSort.NAME_ASC -> found.sortedWith(byName)
            OwnSort.NAME_DESC -> found.sortedWith(byName.reversed())
        }
    }
}

/** What the filters offer: only what is in the list, and a filter only when there are two or more to choose from. */
public data class OwnChoices(val types: List<CourseType>, val students: List<String>, val providers: List<String>) {
    /** How many filters there are. */
    val filters: Int get() = listOf(types, students, providers).count { it.isNotEmpty() }

    public companion object {
        public fun of(rows: List<OwnRow>): OwnChoices {
            val types = CourseType.entries.filter { t -> t != CourseType.UNKNOWN && rows.any { it.type == t } }
            return OwnChoices(choice(types), choice(names(rows) { it.student }), choice(names(rows) { it.provider }))
        }

        private fun names(rows: List<OwnRow>, of: (OwnRow) -> String): List<String> = rows.map(of).filter { it.isNotBlank() }.distinct().sortedWith(collator())

        private fun <T> choice(all: List<T>): List<T> = if (all.size > 1) all else emptyList()
    }
}

private val TR: Locale = Locale.forLanguageTag("tr-TR")
private val MARKS = Regex("\\p{Mn}+")

private fun collator(): Collator = Collator.getInstance(TR)

/** "yuzme" finds "Yüzme" and "isik" finds "Işık". */
private fun fold(text: String): String = Normalizer.normalize(text.lowercase(TR), Normalizer.Form.NFD).replace(MARKS, "").replace('ı', 'i')
