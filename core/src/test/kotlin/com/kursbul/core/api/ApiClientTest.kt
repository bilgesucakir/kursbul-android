package com.kursbul.core.api

import com.kursbul.core.model.Account
import com.kursbul.core.model.AccountType
import com.kursbul.core.model.LoginRequest
import com.kursbul.core.model.SignInResponse
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFailsWith
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue

class ApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var api: ApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = ApiClient(server.url("/"))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun json(code: Int, body: String, vararg headers: Pair<String, String>): MockResponse {
        val b = MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json")
        for ((k, v) in headers) b.addHeader(k, v)
        return b.build()
    }

    @Test
    fun getDecodesTheAnswerAndSendsNoTokenWithoutASession() = runBlocking<Unit> {
        server.enqueue(json(200, """{"id":"a1","accountType":"USER","email":"x@example.com","firstName":"A","lastName":"B","extra":1}"""))
        val account: Account = api.get(listOf("accounts", "a1"))
        assertEquals("a1", account.id)
        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("/api/v1/accounts/a1", recorded.url.encodedPath)
        assertNull(recorded.headers["Authorization"])
        assertEquals("application/json", recorded.headers["Accept"])
    }

    @Test
    fun postSendsJsonAndLeavesNullFieldsOut() = runBlocking<Unit> {
        server.enqueue(json(200, """{"result":"SESSION","accessToken":"a","refreshToken":"r","accessTokenExpiresIn":900,"accountId":"1","emailVerified":true}"""))
        val answer: SignInResponse = api.post(listOf("auth", "login"), LoginRequest("a@example.com", "secret-pass-1"))
        assertEquals("SESSION", answer.result.name)
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("""{"email":"a@example.com","password":"secret-pass-1"}""", recorded.body?.utf8())
        assertTrue(recorded.headers["Content-Type"]!!.startsWith("application/json"))
    }

    @Test
    fun anErrorKeepsStatusAndCodeButNeverTheServerMessage() = runBlocking<Unit> {
        server.enqueue(json(401, """{"code":"INVALID_CREDENTIALS","message":"The text the server wrote"}"""))
        val e = assertFailsWith<ApiError> { api.get<Account>(listOf("accounts", "a1")) }
        assertEquals(401, e.status)
        assertEquals("INVALID_CREDENTIALS", e.code)
        assertNull(e.retryAfterSeconds)
        assertFalse(e.toString().contains("server wrote"))
        assertFalse((e.message ?: "").contains("server wrote"))
    }

    @Test
    fun tooManyRequestsKeepsRetryAfter() = runBlocking<Unit> {
        server.enqueue(json(429, """{"code":"TOO_MANY_REQUESTS","message":"x"}""", "Retry-After" to "37"))
        val e = assertFailsWith<ApiError> { api.get<Account>(listOf("accounts", "a1")) }
        assertEquals(429, e.status)
        assertTrue(e.isRateLimited)
        assertEquals("TOO_MANY_REQUESTS", e.code)
        assertEquals(37L, e.retryAfterSeconds)
    }

    @Test
    fun aPlainTextTooManyRequestsAnswerStillMapsTo429() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(429).body("Too many requests").addHeader("Retry-After", "120").build())
        val e = assertFailsWith<ApiError> { api.get<Account>(listOf("accounts", "a1")) }
        assertEquals(429, e.status)
        assertEquals(ApiError.UNKNOWN_CODE, e.code)
        assertEquals(120L, e.retryAfterSeconds)
    }

    @Test
    fun serverErrorWithAnHtmlBodyIsAnApiErrorWithUnknownCode() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(502).body("<html>Bad gateway</html>").build())
        val e = assertFailsWith<ApiError> { api.get<Account>(listOf("accounts", "a1")) }
        assertEquals(502, e.status)
        assertEquals(ApiError.UNKNOWN_CODE, e.code)
    }

    @Test
    fun noContentAnswersAreFine() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(204).build())
        api.postNoContent(listOf("auth", "register"), LoginRequest("a@example.com", "x"), authenticated = false)
        assertEquals("/api/v1/auth/register", server.takeRequest().url.encodedPath)
    }

    @Test
    fun anIdWithASlashStaysOneSegment() = runBlocking<Unit> {
        server.enqueue(json(404, """{"code":"NOT_FOUND","message":"x"}"""))
        assertFailsWith<ApiError> { api.get<Account>(listOf("accounts", "1/../../admin")) }
        assertEquals("/api/v1/accounts/1%2F..%2F..%2Fadmin", server.takeRequest().url.encodedPath)
    }

    @Test
    fun anAnswerOfTheWrongShapeIsADecodeError() = runBlocking<Unit> {
        server.enqueue(json(200, """{"unexpected":true}"""))
        assertFailsWith<ApiDecodeException> { api.get<Account>(listOf("accounts", "a1")) }
        server.enqueue(json(200, "not json"))
        assertFailsWith<ApiDecodeException> { api.get<Account>(listOf("accounts", "a1")) }
    }

    @Test
    fun noAnswerIsANetworkException() = runBlocking<Unit> {
        val dead = ApiClient(server.url("/"))
        server.close()
        assertFailsWith<ApiNetworkException> { dead.get<Account>(listOf("accounts", "a1")) }
    }

    @Test
    fun accountTypeAnswerIsDecodedFromTheWire() = runBlocking<Unit> {
        server.enqueue(json(200, """{"id":"a1","accountType":"PROVIDER_MANAGER","email":"x@example.com","firstName":"A","lastName":"B"}"""))
        assertEquals(AccountType.PROVIDER_MANAGER, api.get<Account>(listOf("accounts", "a1")).accountType)
    }
}
