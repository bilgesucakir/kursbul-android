package com.kursbul.core.auth

import com.kursbul.core.api.ApiClient
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.api.get
import com.kursbul.core.model.Account
import com.kursbul.core.model.SessionTokens
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFailsWith
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class AuthSessionTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private class MutableClock(var now: Instant = Instant.parse("2026-12-12T10:00:00Z")) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private fun tokens(access: String, refresh: String, expiresIn: Long = 900) =
        SessionTokens(access, refresh, expiresIn, "00000000-0000-0000-0000-000000000001", true)

    private class FakeEndpoint(var onRefresh: suspend (String) -> SessionTokens) : SessionEndpoint {
        val refreshCalls = AtomicInteger()
        val refreshTokensSeen = mutableListOf<String>()
        val labelsSeen = mutableListOf<String>()
        var logoutCalls = 0
        var logoutFails = false
        var logoutAccessToken: String? = null

        override suspend fun refresh(refreshToken: String, deviceLabel: String): SessionTokens {
            refreshCalls.incrementAndGet()
            synchronized(refreshTokensSeen) { refreshTokensSeen += refreshToken; labelsSeen += deviceLabel }
            return onRefresh(refreshToken)
        }

        override suspend fun logout(refreshToken: String, accessToken: String?) {
            logoutCalls++
            logoutAccessToken = accessToken
            if (logoutFails) throw ApiNetworkException(IOException("down"))
        }
    }

    private fun apiError(status: Int, code: String) = ApiError(status, code)

    // ---- through real HTTP -------------------------------------------------------------------------------------

    @Test
    fun manyConcurrentUnauthorizedCallsCauseExactlyOneRefresh() = runBlocking<Unit> {
        val refreshCount = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                return when {
                    path == "/api/v1/auth/refresh" -> {
                        refreshCount.incrementAndGet()
                        // 400 ms: every other call has long hit its 401 and waits for the same refresh
                        MockResponse.Builder().code(200).headersDelay(400, TimeUnit.MILLISECONDS)
                            .body("""{"accessToken":"new-access","refreshToken":"ref-2","accessTokenExpiresIn":900,"accountId":"a1","emailVerified":true}""")
                            .build()
                    }
                    request.headers["Authorization"] == "Bearer new-access" ->
                        MockResponse.Builder().code(200).body("""{"id":"a1","email":"x@example.com","firstName":"A","lastName":"B"}""").build()
                    else -> MockResponse.Builder().code(401).body("""{"code":"UNAUTHENTICATED","message":"x"}""").build()
                }
            }
        }
        server.start()
        val store = InMemoryTokenStore()
        val publicApi = ApiClient(server.url("/"))
        val session = AuthSession(AuthApi(publicApi), store, "Android app (Test)")
        session.begin(tokens("old-access", "ref-1"))
        val api = ApiClient(server.url("/"), auth = session)

        val results = (1..20).map { async(Dispatchers.IO) { api.get<Account>(listOf("accounts", "a1")) } }.awaitAll()

        assertEquals(20, results.size)
        assertEquals(1, refreshCount.get(), "exactly one /auth/refresh call")
        assertEquals("ref-2", store.load())
        assertTrue(session.state.value is SessionState.SignedIn)
    }

    @Test
    fun theRefreshRequestCarriesTheStoredTokenAndTheDeviceLabel() = runBlocking<Unit> {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.url.encodedPath == "/api/v1/auth/refresh") {
                    MockResponse.Builder().code(200)
                        .body("""{"accessToken":"n","refreshToken":"ref-2","accessTokenExpiresIn":900,"accountId":"a1"}""").build()
                } else if (request.headers["Authorization"] == "Bearer n") {
                    MockResponse.Builder().code(200).body("""{"id":"a1","email":"x@example.com","firstName":"A","lastName":"B"}""").build()
                } else {
                    MockResponse.Builder().code(401).body("{}").build()
                }
        }
        server.start()
        val session = AuthSession(AuthApi(ApiClient(server.url("/"))), InMemoryTokenStore(), "Android app (Pixel Test)")
        session.begin(tokens("old", "ref-1"))
        ApiClient(server.url("/"), auth = session).get<Account>(listOf("accounts", "a1"))

        server.takeRequest() // the 401
        val refresh = server.takeRequest()
        assertEquals("/api/v1/auth/refresh", refresh.url.encodedPath)
        assertEquals("""{"refreshToken":"ref-1","deviceLabel":"Android app (Pixel Test)"}""", refresh.body?.utf8())
        assertNull(refresh.headers["Authorization"])
    }

    @Test
    fun aRefusedRefreshEndsTheSession() = runBlocking<Unit> {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.url.encodedPath == "/api/v1/auth/refresh") {
                    MockResponse.Builder().code(401).body("""{"code":"INVALID_REFRESH_TOKEN","message":"x"}""").build()
                } else {
                    MockResponse.Builder().code(401).body("""{"code":"UNAUTHENTICATED","message":"x"}""").build()
                }
        }
        server.start()
        val store = InMemoryTokenStore()
        val session = AuthSession(AuthApi(ApiClient(server.url("/"))), store, "Android app")
        session.begin(tokens("old", "ref-1"))
        val api = ApiClient(server.url("/"), auth = session)

        val e = assertFailsWith<ApiError> { api.get<Account>(listOf("accounts", "a1")) }

        assertEquals(401, e.status)
        assertEquals(SessionState.SignedOut, session.state.value)
        assertNull(store.load(), "the stored refresh token is cleared")
        assertNull(session.accessToken())
    }

    @Test
    fun aSessionWithoutATokenFailsLocallyWithUnauthenticated() = runBlocking<Unit> {
        server.start()
        val session = AuthSession(AuthApi(ApiClient(server.url("/"))), InMemoryTokenStore(), "Android app")
        val api = ApiClient(server.url("/"), auth = session)
        val e = assertFailsWith<ApiError> { api.get<Account>(listOf("accounts", "a1")) }
        assertEquals(ApiError.UNAUTHENTICATED, e.code)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aSecond401AfterAFreshRefreshIsReturnedAndNotRetriedForever() = runBlocking<Unit> {
        val refreshCount = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.url.encodedPath == "/api/v1/auth/refresh") {
                    refreshCount.incrementAndGet()
                    MockResponse.Builder().code(200)
                        .body("""{"accessToken":"n","refreshToken":"r2","accessTokenExpiresIn":900,"accountId":"a1"}""").build()
                } else {
                    MockResponse.Builder().code(401).body("""{"code":"UNAUTHENTICATED","message":"x"}""").build()
                }
        }
        server.start()
        val session = AuthSession(AuthApi(ApiClient(server.url("/"))), InMemoryTokenStore(), "Android app")
        session.begin(tokens("old", "r1"))
        val e = assertFailsWith<ApiError> { ApiClient(server.url("/"), auth = session).get<Account>(listOf("accounts", "a1")) }
        assertEquals(401, e.status)
        assertEquals(1, refreshCount.get())
        assertEquals(3, server.requestCount) // 401, refresh, 401
    }

    // ---- with a fake endpoint ----------------------------------------------------------------------------------

    @Test
    fun aNetworkFailureKeepsTheRefreshToken() = runBlocking<Unit> {
        val store = InMemoryTokenStore()
        val endpoint = FakeEndpoint { throw ApiNetworkException(IOException("offline")) }
        val session = AuthSession(endpoint, store, "Android app")
        session.begin(tokens("old", "ref-1"))

        assertFailsWith<ApiNetworkException> { session.refreshAfterRejected("old") }

        assertEquals("ref-1", store.load())
        assertTrue(session.state.value is SessionState.SignedIn)
        // and the next try can succeed
        endpoint.onRefresh = { tokens("fresh", "ref-2") }
        assertEquals("fresh", session.refreshAfterRejected("old"))
        assertEquals("ref-2", store.load())
    }

    @Test
    fun aServerErrorOrRateLimitOnRefreshKeepsTheRefreshToken() = runBlocking<Unit> {
        for (status in listOf(429, 500, 503)) {
            val store = InMemoryTokenStore()
            val session = AuthSession(FakeEndpoint { throw apiError(status, "X") }, store, "Android app")
            session.begin(tokens("old", "ref-1"))
            assertFailsWith<ApiError> { session.refreshAfterRejected("old") }
            assertEquals("ref-1", store.load(), "status $status")
            assertTrue(session.state.value is SessionState.SignedIn)
        }
    }

    @Test
    fun refusedStatusesEndTheSession() = runBlocking<Unit> {
        for (status in listOf(400, 401, 403)) {
            val store = InMemoryTokenStore()
            val session = AuthSession(FakeEndpoint { throw apiError(status, "INVALID_REFRESH_TOKEN") }, store, "Android app")
            session.begin(tokens("old", "ref-1"))
            assertNull(session.refreshAfterRejected("old"), "status $status")
            assertNull(store.load())
            assertEquals(SessionState.SignedOut, session.state.value)
        }
    }

    @Test
    fun theAccessTokenIsRefreshed30SecondsBeforeItExpires() = runBlocking<Unit> {
        val clock = MutableClock()
        val endpoint = FakeEndpoint { tokens("access-2", "ref-2", 900) }
        val session = AuthSession(endpoint, InMemoryTokenStore(), "Android app", clock)
        session.begin(tokens("access-1", "ref-1", expiresIn = 100))

        clock.now = clock.now.plusSeconds(69) // 31 s left
        assertEquals("access-1", session.accessToken())
        assertEquals(0, endpoint.refreshCalls.get())

        clock.now = clock.now.plusSeconds(1) // 30 s left: time to refresh
        assertEquals("access-2", session.accessToken())
        assertEquals(1, endpoint.refreshCalls.get())

        assertEquals("access-2", session.accessToken())
        assertEquals(1, endpoint.refreshCalls.get())
    }

    @Test
    fun manyCallersNearExpiryShareOneRefresh() = runBlocking<Unit> {
        val clock = MutableClock()
        val gate = CompletableDeferred<Unit>()
        val endpoint = FakeEndpoint { gate.await(); tokens("access-2", "ref-2") }
        val session = AuthSession(endpoint, InMemoryTokenStore(), "Android app", clock)
        session.begin(tokens("access-1", "ref-1", expiresIn = 100))
        clock.now = clock.now.plusSeconds(90)

        val callers = (1..30).map { async(Dispatchers.Default) { session.accessToken() } }
        while (endpoint.refreshCalls.get() == 0) yield()
        gate.complete(Unit)

        assertEquals(List(30) { "access-2" }, callers.awaitAll())
        assertEquals(1, endpoint.refreshCalls.get())
    }

    @Test
    fun theRefreshTokenRotatesThroughTheStore() = runBlocking<Unit> {
        val store = InMemoryTokenStore()
        val n = AtomicInteger()
        val endpoint = FakeEndpoint { tokens("a" + n.incrementAndGet(), "r" + (n.get() + 1)) }
        val session = AuthSession(endpoint, store, "Android app")
        session.begin(tokens("a0", "r1"))
        session.refreshAfterRejected("a0")
        session.refreshAfterRejected("a1")
        assertEquals(listOf("r1", "r2"), endpoint.refreshTokensSeen)
        assertEquals("r3", store.load())
    }

    @Test
    fun aCallerThatWasRejectedByAnOldTokenGetsTheAlreadyRefreshedOne() = runBlocking<Unit> {
        val endpoint = FakeEndpoint { tokens("access-2", "ref-2") }
        val session = AuthSession(endpoint, InMemoryTokenStore(), "Android app")
        session.begin(tokens("access-1", "ref-1"))
        assertEquals("access-2", session.refreshAfterRejected("access-1"))
        // a slow second caller was rejected with the same old token: no second refresh
        assertEquals("access-2", session.refreshAfterRejected("access-1"))
        assertEquals(1, endpoint.refreshCalls.get())
    }

    @Test
    fun cancellingTheCallerThatStartedTheRefreshDoesNotLoseTheNewToken() = runBlocking<Unit> {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val store = InMemoryTokenStore()
        val endpoint = FakeEndpoint { started.complete(Unit); gate.await(); tokens("access-2", "ref-2") }
        val session = AuthSession(endpoint, store, "Android app")
        session.begin(tokens("access-1", "ref-1"))

        val first = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { session.refreshAfterRejected("access-1") }
        started.await()
        val second = async(Dispatchers.Default) { session.refreshAfterRejected("access-1") }
        first.cancel()
        gate.complete(Unit)
        first.cancelAndJoin()

        assertEquals("access-2", second.await())
        assertEquals("ref-2", store.load(), "the rotated token was saved although the first caller was cancelled")
        assertEquals(1, endpoint.refreshCalls.get())
    }

    @Test
    fun restoreUsesTheStoredToken() = runBlocking<Unit> {
        val store = InMemoryTokenStore("ref-stored")
        val endpoint = FakeEndpoint { tokens("access-2", "ref-next") }
        val session = AuthSession(endpoint, store, "Android app (Test)")
        assertNull(session.accessToken(), "signed out until restore")

        assertTrue(session.restore())

        assertEquals(listOf("ref-stored"), endpoint.refreshTokensSeen)
        assertEquals(listOf("Android app (Test)"), endpoint.labelsSeen)
        assertEquals("ref-next", store.load())
        assertEquals("access-2", session.accessToken())
    }

    @Test
    fun restoreWithNothingStoredOrARefusedTokenIsFalse() = runBlocking<Unit> {
        assertFalse(AuthSession(FakeEndpoint { error("not called") }, InMemoryTokenStore(), "x").restore())
        val store = InMemoryTokenStore("old")
        assertFalse(AuthSession(FakeEndpoint { throw apiError(401, "INVALID_REFRESH_TOKEN") }, store, "x").restore())
        assertNull(store.load())
    }

    @Test
    fun restoreKeepsTheTokenWhenOffline() = runBlocking<Unit> {
        val store = InMemoryTokenStore("ref-stored")
        val session = AuthSession(FakeEndpoint { throw ApiNetworkException(IOException("offline")) }, store, "x")
        assertFailsWith<ApiNetworkException> { session.restore() }
        assertEquals("ref-stored", store.load())
    }

    @Test
    fun signOutTellsTheApiAndForgetsEverything() = runBlocking<Unit> {
        val store = InMemoryTokenStore()
        val endpoint = FakeEndpoint { error("not called") }
        val session = AuthSession(endpoint, store, "x")
        session.begin(tokens("access-1", "ref-1"))
        session.signOut()
        assertEquals(1, endpoint.logoutCalls)
        assertEquals("access-1", endpoint.logoutAccessToken)
        assertNull(store.load())
        assertEquals(SessionState.SignedOut, session.state.value)
    }

    @Test
    fun signOutForgetsTheTokensEvenWhenTheApiCannotBeReached() = runBlocking<Unit> {
        val store = InMemoryTokenStore()
        val endpoint = FakeEndpoint { error("not called") }.also { it.logoutFails = true }
        val session = AuthSession(endpoint, store, "x")
        session.begin(tokens("access-1", "ref-1"))
        session.signOut()
        assertNull(store.load())
        assertEquals(SessionState.SignedOut, session.state.value)
    }
}
