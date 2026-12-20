package com.kursbul.app.testing

import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.CourseProviderRef
import com.kursbul.core.model.Page
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.model.PublicCourseDetails
import com.kursbul.core.model.PublicProvider
import com.kursbul.core.search.SearchFilters

/** Made-up course card (no real kurum or person). */
fun card(id: String, name: String = "Kurs $id") = CourseCard(id = id, name = name, provider = CourseProviderRef("p-1", "Örnek Kulüp"))

/** A scriptable [PublicCatalog]: [onSearch] answers every search call; [searches] records what was asked. */
class FakeCatalog : PublicCatalog {
    val searches = mutableListOf<Pair<String?, Int>>()
    val filtersSeen = mutableListOf<SearchFilters>()
    var onSearch: suspend (String?, Int) -> Page<CourseCard> = { _, _ -> Page() }
    var onCourse: suspend (String) -> PublicCourse = { PublicCourse(card(it), PublicCourseDetails()) }
    var onProvider: suspend (String) -> PublicProvider = { PublicProvider(id = it, name = "Kulüp") }

    override suspend fun search(filters: SearchFilters, page: Int, size: Int): Page<CourseCard> {
        searches += filters.q to page
        filtersSeen += filters
        return onSearch(filters.q, page)
    }

    override suspend fun course(courseId: String): PublicCourse = onCourse(courseId)

    override suspend fun provider(providerId: String): PublicProvider = onProvider(providerId)
}

/** A page of [count] cards numbered from [from], on page [page] of [totalPages]. */
fun cardsPage(page: Int, totalPages: Int, from: Int, count: Int, total: Long = totalPages * 2L) =
    Page(items = (from until from + count).map { card("c$it") }, page = page, size = count, totalElements = total, totalPages = totalPages)
