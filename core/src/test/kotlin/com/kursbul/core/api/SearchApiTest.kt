package com.kursbul.core.api

import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFailsWith
import com.kursbul.core.testing.assertNull
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

class SearchApiTest {
    private lateinit var server: MockWebServer
    private lateinit var search: SearchApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        search = SearchApi(ApiClient(server.url("/")))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).addHeader("Content-Type", "application/json").build()

    @Test
    fun searchSendsTextPageAndSizeAndNoSortAndNoToken() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[],"page":1,"size":20,"totalElements":0,"totalPages":0}"""))
        search.searchCourses("  yüzme kursu ", page = 1)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/v1/courses/search", request.url.encodedPath)
        assertEquals("yüzme kursu", request.url.queryParameter("q"))
        assertEquals("1", request.url.queryParameter("page"))
        assertEquals("20", request.url.queryParameter("size"))
        assertNull(request.url.queryParameter("sort"))
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun aBlankTextLeavesQOut() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}"""))
        search.searchCourses("   ", page = 0)
        assertNull(server.takeRequest().url.queryParameter("q"))
    }

    @Test
    fun aLongTextIsCutAtTheApiLimit() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}"""))
        search.searchCourses("a".repeat(150), page = 0)
        assertEquals(100, server.takeRequest().url.queryParameter("q")?.length)
    }

    @Test
    fun courseAndProviderUseThePublicPaths() = runBlocking<Unit> {
        server.enqueue(ok("""{"id":"c1","name":"X","provider":{"id":"p1","name":"Y"}}"""))
        assertEquals("X", search.course("c1").card.name)
        assertEquals("/api/v1/courses/c1/public", server.takeRequest().url.encodedPath)

        server.enqueue(ok("""{"id":"p1","name":"Y"}"""))
        assertEquals("Y", search.provider("p1").name)
        assertEquals("/api/v1/providers/p1/public", server.takeRequest().url.encodedPath)
    }

    @Test
    fun aMissingCourseIsAnApiError404() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(404).body("""{"code":"COURSE_NOT_FOUND","message":"x"}""").build())
        val e = assertFailsWith<ApiError> { search.course("nope") }
        assertEquals(404, e.status)
        assertEquals("COURSE_NOT_FOUND", e.code)
    }
}
