package com.kursbul.core.api

import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.CourseClusterResult
import com.kursbul.core.model.CourseMapResult
import com.kursbul.core.model.Page
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.model.PublicProvider
import com.kursbul.core.search.MapBounds
import com.kursbul.core.search.SearchFilters
import com.kursbul.core.search.clusterQuery
import com.kursbul.core.search.mapQuery

/** What the search screens need from the API. A fake replaces it in tests. */
public interface PublicCatalog {
    /** `GET /courses/search` with the [filters] (the text is `filters.q`); [page] counts from 0, [size] is 1 to 50. */
    public suspend fun search(filters: SearchFilters, page: Int, size: Int = SearchApi.PAGE_SIZE): Page<CourseCard>

    /** The text-only search of the first step: `q` = [text] (null = no text filter). */
    public suspend fun searchCourses(text: String?, page: Int, size: Int = SearchApi.PAGE_SIZE): Page<CourseCard> =
        search(SearchFilters(q = text), page, size)

    /** `GET /courses/{courseId}/public` (404 `COURSE_NOT_FOUND` when it is not public). */
    public suspend fun course(courseId: String): PublicCourse

    /** `GET /providers/{providerId}/public` (404 `PROVIDER_NOT_FOUND`). */
    public suspend fun provider(providerId: String): PublicProvider

    /** `GET /courses/map`: the pins inside [bounds] (at most 1.5 x 2.0 degrees) with the same filters as the list. */
    public suspend fun map(filters: SearchFilters, bounds: MapBounds): CourseMapResult

    /** `GET /courses/map/clusters`: count bubbles for [bounds] (null = everywhere) at map [zoom]. */
    public suspend fun clusters(filters: SearchFilters, bounds: MapBounds?, zoom: Int): CourseClusterResult
}

/**
 * The public read calls of API doc 18. They work without a token (nobody has to be signed in), so no bearer token is sent.
 * `sort` is only sent when the person chose one and the API accepts it (`RELEVANCE` needs a text, `DISTANCE` a place: see
 * [SearchFilters.normalized]); the default (nearest with a point, else newest) is right otherwise.
 */
public class SearchApi(private val api: ApiClient) : PublicCatalog {
    override suspend fun search(filters: SearchFilters, page: Int, size: Int): Page<CourseCard> =
        api.get(listOf("courses", "search"), filters.toQuery(page, size), authenticated = false)

    override suspend fun course(courseId: String): PublicCourse =
        api.get(listOf("courses", courseId, "public"), authenticated = false)

    override suspend fun provider(providerId: String): PublicProvider =
        api.get(listOf("providers", providerId, "public"), authenticated = false)

    override suspend fun map(filters: SearchFilters, bounds: MapBounds): CourseMapResult =
        api.get(listOf("courses", "map"), mapQuery(filters, bounds), authenticated = false)

    override suspend fun clusters(filters: SearchFilters, bounds: MapBounds?, zoom: Int): CourseClusterResult =
        api.get(listOf("courses", "map", "clusters"), clusterQuery(filters, bounds, zoom), authenticated = false)

    public companion object {
        /** Lines per page of every paged list: 10, as the web on a phone (web pageSize.ts LIST_SIZE_PHONE, owner 2026-12-18). The API allows 1 to 50. */
        public const val PAGE_SIZE: Int = 10

        /** The API refuses a text over 100 characters. */
        public const val MAX_QUERY_LENGTH: Int = SearchFilters.MAX_QUERY_LENGTH
    }
}
