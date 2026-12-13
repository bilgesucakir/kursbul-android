package com.kursbul.core.api

import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.Page
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.model.PublicProvider

/** What the search screens need from the API. A fake replaces it in tests. */
public interface PublicCatalog {
    /** `GET /courses/search`: [text] is the `q` (null = no text filter), [page] counts from 0, [size] is 1 to 50. */
    public suspend fun searchCourses(text: String?, page: Int, size: Int = SearchApi.PAGE_SIZE): Page<CourseCard>

    /** `GET /courses/{courseId}/public` (404 `COURSE_NOT_FOUND` when it is not public). */
    public suspend fun course(courseId: String): PublicCourse

    /** `GET /providers/{providerId}/public` (404 `PROVIDER_NOT_FOUND`). */
    public suspend fun provider(providerId: String): PublicProvider
}

/**
 * The public read calls of API doc 18. They work without a token (nobody has to be signed in), so no bearer token is sent.
 * `sort` is left out on purpose: `RELEVANCE` without a text and `DISTANCE` without a place are 400s, and the default
 * (nearest with a point, else newest) is right.
 */
public class SearchApi(private val api: ApiClient) : PublicCatalog {
    override suspend fun searchCourses(text: String?, page: Int, size: Int): Page<CourseCard> {
        val query = buildList {
            val q = text?.trim().orEmpty().take(MAX_QUERY_LENGTH)
            if (q.isNotEmpty()) add("q" to q)
            add("page" to page.coerceAtLeast(0).toString())
            add("size" to size.coerceIn(1, MAX_PAGE_SIZE).toString())
        }
        return api.get(listOf("courses", "search"), query, authenticated = false)
    }

    override suspend fun course(courseId: String): PublicCourse =
        api.get(listOf("courses", courseId, "public"), authenticated = false)

    override suspend fun provider(providerId: String): PublicProvider =
        api.get(listOf("providers", providerId, "public"), authenticated = false)

    public companion object {
        /** The page size of the list (the API allows 1 to 50, default 20). */
        public const val PAGE_SIZE: Int = 20
        internal const val MAX_PAGE_SIZE: Int = 50

        /** The API refuses a text over 100 characters. */
        public const val MAX_QUERY_LENGTH: Int = 100
    }
}
