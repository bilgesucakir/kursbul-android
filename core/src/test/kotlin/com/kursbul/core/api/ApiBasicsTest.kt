package com.kursbul.core.api

import okhttp3.HttpUrl.Companion.toHttpUrl
import java.time.Instant
import org.junit.Test
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFailsWith
import com.kursbul.core.testing.assertNull

class ApiBasicsTest {
    private val base = "https://api.example.test".toHttpUrl()

    @Test
    fun pathSegmentsAreEncodedOneByOne() {
        val url = PathSegments.build(base, listOf("api", "v1"), listOf("accounts", "a/b c?x#y", "ş"), emptyList())
        assertEquals("/api/v1/accounts/a%2Fb%20c%3Fx%23y/%C5%9F", url.encodedPath)
    }

    @Test
    fun anIdCannotClimbOutOfThePath() {
        assertFailsWith<IllegalArgumentException> { PathSegments.encode("..") }
        assertFailsWith<IllegalArgumentException> { PathSegments.encode(".") }
        assertFailsWith<IllegalArgumentException> { PathSegments.encode("") }
        // an encoded dot sequence is just text, its percent sign is encoded again
        assertEquals("%252e%252e", PathSegments.encode("%2e%2e"))
    }

    @Test
    fun queryValuesAreEncoded() {
        val url = PathSegments.build(base, listOf("api", "v1"), listOf("courses"), listOf("q" to "yüzme & dans"))
        assertEquals("yüzme & dans", url.queryParameter("q"))
        assertEquals("q=y%C3%BCzme%20%26%20dans", url.encodedQuery)
    }

    @Test
    fun errorCodeIsReadFromTheBodyAndNothingElse() {
        assertEquals("INVALID_CREDENTIALS", ApiClient.errorCode(KursbulJson, """{"code":"INVALID_CREDENTIALS","message":"Hello"}"""))
        assertEquals(ApiError.UNKNOWN_CODE, ApiClient.errorCode(KursbulJson, "Too many requests"))
        assertEquals(ApiError.UNKNOWN_CODE, ApiClient.errorCode(KursbulJson, ""))
        assertEquals(ApiError.UNKNOWN_CODE, ApiClient.errorCode(KursbulJson, """{"message":"no code"}"""))
        assertEquals(ApiError.UNKNOWN_CODE, ApiClient.errorCode(KursbulJson, """{"code":"<script>alert(1)</script>"}"""))
        assertEquals(ApiError.UNKNOWN_CODE, ApiClient.errorCode(KursbulJson, """{"code":["x"]}"""))
        assertEquals(ApiError.UNKNOWN_CODE, ApiClient.errorCode(KursbulJson, """{"code":"lower_case"}"""))
    }

    @Test
    fun retryAfterAcceptsSecondsOrAnHttpDate() {
        val now = Instant.parse("2026-12-12T10:00:00Z")
        assertEquals(42, ApiClient.parseRetryAfter("42", now))
        assertEquals(0, ApiClient.parseRetryAfter("-5", now))
        assertEquals(90, ApiClient.parseRetryAfter("Sat, 12 Dec 2026 10:01:30 GMT", now))
        assertEquals(0, ApiClient.parseRetryAfter("Sat, 12 Dec 2026 09:00:00 GMT", now))
        assertNull(ApiClient.parseRetryAfter("soon", now))
        assertNull(ApiClient.parseRetryAfter(null, now))
        assertNull(ApiClient.parseRetryAfter("  ", now))
    }

    @Test
    fun releaseAcceptsOnlyHttps() {
        assertEquals("api.kursbul.app", BaseUrl.require("https://api.kursbul.app", allowCleartext = false).host)
        assertFailsWith<IllegalStateException> { BaseUrl.require("http://api.kursbul.app", allowCleartext = false) }
        assertFailsWith<IllegalStateException> { BaseUrl.require("http://10.0.2.2:8080", allowCleartext = false) }
        assertFailsWith<IllegalStateException> { BaseUrl.require("not a url", allowCleartext = true) }
        assertFailsWith<IllegalStateException> { BaseUrl.require("https://api.kursbul.app?x=1", allowCleartext = false) }
    }

    @Test
    fun debugAcceptsTheEmulatorAddress() {
        assertEquals(8080, BaseUrl.require("http://10.0.2.2:8080", allowCleartext = true).port)
    }
}
