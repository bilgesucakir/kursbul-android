package com.kursbul.core.api

import com.kursbul.core.model.DeleteAccountRequest
import com.kursbul.core.model.Identity
import com.kursbul.core.model.UpdateProfileRequest
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Before
import org.junit.Test

class AccountApiTest {
    private lateinit var server: MockWebServer
    private lateinit var account: AccountApi
    private lateinit var actions: UserActionsApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = ApiClient(server.url("/"))
        account = AccountApi(client)
        actions = UserActionsApi(client)
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).addHeader("Content-Type", "application/json").build()

    private fun noContent() = MockResponse.Builder().code(204).build()

    @Test
    fun updateProfilePutsTheFullProfileAndLeavesAnEmptyPhoneOut() = runBlocking<Unit> {
        server.enqueue(ok("""{"id":"a1","email":"x@example.com","firstName":"Ayşe","lastName":"Demir"}"""))
        val saved = account.updateProfile("a1", UpdateProfileRequest("Ayşe", "Demir", phone = null, homeCityId = 34))
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/accounts/a1/profile", request.url.encodedPath)
        val body = request.body!!.utf8()
        assertTrue(body.contains("\"firstName\":\"Ayşe\""))
        assertTrue(body.contains("\"homeCityId\":34"))
        assertFalse(body.contains("phone"))
        assertFalse(body.contains("language"))
        assertEquals("Ayşe", saved.firstName)
    }

    @Test
    fun signInMethodsAreReadLinkedAndRemoved() = runBlocking<Unit> {
        server.enqueue(ok("""[{"id":"i1","method":"EMAIL_PASSWORD","lastUsedAt":"2026-12-01T10:00:00Z"}]"""))
        server.enqueue(ok("""{"id":"i2","method":"GOOGLE","providerEmail":"x@example.com"}"""))
        server.enqueue(MockResponse.Builder().code(204).build())
        assertEquals(Identity.PASSWORD, account.identities("a1").single().method)
        assertEquals("i2", account.linkGoogle("a1", "token").id)
        account.unlinkIdentity("a1", "i2")
        assertEquals("/api/v1/accounts/a1/identities", server.takeRequest().url.encodedPath)
        val link = server.takeRequest()
        assertEquals("/api/v1/accounts/a1/identities/google", link.url.encodedPath)
        assertTrue(link.body!!.utf8().contains("\"idToken\":\"token\""))
        val gone = server.takeRequest()
        assertEquals("DELETE", gone.method)
        assertEquals("/api/v1/accounts/a1/identities/i2", gone.url.encodedPath)
    }

    @Test
    fun sessionsAreReadWithTheCurrentOneMarked() = runBlocking<Unit> {
        server.enqueue(
            ok(
                """[{"id":"s1","createdAt":"2026-12-01T10:00:00Z","lastUsedAt":"2026-12-02T10:00:00+03:00","deviceLabel":"Android app (Pixel)","current":true},
                   {"id":"s2","createdAt":"2026-11-01T10:00:00Z","lastUsedAt":"2026-11-02T10:00:00Z","deviceLabel":null,"current":false}]""",
            ),
        )
        val list = account.sessions("a1")
        assertEquals("/api/v1/accounts/a1/sessions", server.takeRequest().url.encodedPath)
        assertEquals(2, list.size)
        assertTrue(list[0].current)
        assertNull(list[1].deviceLabel)
        assertFalse(list[1].current)
    }

    @Test
    fun endingASessionAndSigningOutEverywhereUseTheirPaths() = runBlocking<Unit> {
        server.enqueue(noContent())
        account.endSession("a1", "s 2")
        val end = server.takeRequest()
        assertEquals("DELETE", end.method)
        assertEquals("/api/v1/accounts/a1/sessions/s%202", end.url.encodedPath)

        server.enqueue(noContent())
        account.revokeAllSessions("a1")
        val all = server.takeRequest()
        assertEquals("POST", all.method)
        assertEquals("/api/v1/accounts/a1/sessions/revoke-all", all.url.encodedPath)
    }

    @Test
    fun deleteAccountSendsTheProofInTheBodyAndTheCodeRequestIsAPost() = runBlocking<Unit> {
        server.enqueue(noContent())
        account.sendDeletionCode("a1")
        val code = server.takeRequest()
        assertEquals("POST", code.method)
        assertEquals("/api/v1/accounts/a1/deletion-code", code.url.encodedPath)

        server.enqueue(noContent())
        account.deleteAccount("a1", DeleteAccountRequest(code = "123456"))
        val delete = server.takeRequest()
        assertEquals("DELETE", delete.method)
        assertEquals("/api/v1/accounts/a1", delete.url.encodedPath)
        assertEquals("""{"code":"123456"}""", delete.body!!.utf8())
    }

    @Test
    fun theDeleteRequestNeverPrintsItsSecret() {
        assertEquals("DeleteAccountRequest()", DeleteAccountRequest(password = "secret").toString())
    }

    @Test
    fun savedCoursesAreReadByPageWithTheSavedDate() = runBlocking<Unit> {
        server.enqueue(
            ok(
                """{"items":[{"savedAt":"2026-12-05T09:00:00Z","card":{"id":"c1","name":"Yüzme","provider":{"id":"p1","name":"Kulüp"}}}],
                   "page":1,"size":20,"totalElements":21,"totalPages":2}""",
            ),
        )
        val page = actions.savedCourses("a1", page = 1)
        val request = server.takeRequest()
        assertEquals("/api/v1/accounts/a1/saved-courses", request.url.encodedPath)
        assertEquals("1", request.url.queryParameter("page"))
        assertEquals("10", request.url.queryParameter("size"))
        assertEquals("c1", page.items.single().card.id)
        assertEquals("2026-12-05T09:00:00Z", page.items.single().savedAt.toString())
        assertEquals(21L, page.totalElements)
        assertFalse(page.hasMore)
    }
}
