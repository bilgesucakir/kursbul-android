package com.kursbul.app.testing

import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.CourseClusterResult
import com.kursbul.core.model.CourseMapResult
import com.kursbul.core.model.CourseProviderRef
import com.kursbul.core.model.Page
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.model.PublicCourseDetails
import com.kursbul.core.model.PublicProvider
import com.kursbul.core.search.MapBounds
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

    /** What the map asked: the box (or null) and the zoom of a clusters call; the box of a pins call. */
    val mapCalls = mutableListOf<MapBounds>()
    val clusterCalls = mutableListOf<Pair<MapBounds?, Int>>()
    val mapFiltersSeen = mutableListOf<SearchFilters>()
    var onMap: suspend (MapBounds) -> CourseMapResult = { CourseMapResult() }
    var onClusters: suspend (MapBounds?, Int) -> CourseClusterResult = { _, _ -> CourseClusterResult() }

    override suspend fun map(filters: SearchFilters, bounds: MapBounds): CourseMapResult {
        mapFiltersSeen += filters
        mapCalls += bounds
        return onMap(bounds)
    }

    override suspend fun clusters(filters: SearchFilters, bounds: MapBounds?, zoom: Int): CourseClusterResult {
        mapFiltersSeen += filters
        clusterCalls += bounds to zoom
        return onClusters(bounds, zoom)
    }

    override suspend fun course(courseId: String): PublicCourse = onCourse(courseId)

    override suspend fun provider(providerId: String): PublicProvider = onProvider(providerId)
}

/** A page of [count] cards numbered from [from], on page [page] of [totalPages]. */
fun cardsPage(page: Int, totalPages: Int, from: Int, count: Int, total: Long = totalPages * 2L) =
    Page(items = (from until from + count).map { card("c$it") }, page = page, size = count, totalElements = total, totalPages = totalPages)
