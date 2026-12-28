package com.kursbul.core.api

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ExcelApiTest {
    private val server = MockWebServer()
    private lateinit var excel: ExcelApi

    @Before
    fun setUp() {
        server.start()
        excel = ExcelApi(ApiClient(server.url("/")))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun theFileComesBackByteForByte() = runBlocking<Unit> {
        val bytes = byteArrayOf(0x50, 0x4B, 3, 4, -1, -128, 0)
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(bytes)).build())
        assertArrayEquals(bytes, excel.dues("p1", "c1", "2026-01-01", null))
        val r = server.takeRequest()
        assertEquals("/api/v1/providers/p1/courses/c1/dues/export", r.url.encodedPath)
        assertEquals("from=2026-01-01&acknowledgeKvkk=true", r.url.encodedQuery)
        assertEquals("*/*", r.headers["Accept"])
    }

    @Test
    fun applicationsAndStatisticsHaveTheirOwnAddresses() = runBlocking<Unit> {
        repeat(3) { server.enqueue(MockResponse.Builder().code(200).body("x").build()) }
        excel.applicants("p1", "c1")
        excel.stats("p1", "2026-11-27", "2026-12-26")
        excel.summary("p1", "2026-11-27", "2026-12-26")
        val applicants = server.takeRequest().url
        assertEquals("/api/v1/providers/p1/courses/c1/exports/applicants.xlsx", applicants.encodedPath)
        assertEquals("acknowledgeKvkk=true", applicants.encodedQuery)
        val stats = server.takeRequest().url
        assertEquals("/api/v1/providers/p1/exports/stats.xlsx", stats.encodedPath)
        assertEquals("from=2026-11-27&to=2026-12-26", stats.encodedQuery)
        val summary = server.takeRequest().url
        assertEquals("/api/v1/providers/p1/exports/summary.pdf", summary.encodedPath)
        assertEquals("from=2026-11-27&to=2026-12-26", summary.encodedQuery)
    }

    @Test
    fun aRefusedDownloadKeepsItsCode() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(400).body("""{"code":"EXPORT_TOO_LARGE"}""").build())
        val e = runCatching { excel.equipment("p1") }.exceptionOrNull() as ApiError
        assertEquals("EXPORT_TOO_LARGE", e.code)
    }
}
