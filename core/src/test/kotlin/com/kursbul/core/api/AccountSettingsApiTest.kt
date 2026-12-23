package com.kursbul.core.api

import com.kursbul.core.model.AppPermissionStatus
import com.kursbul.core.model.ChangePasswordRequest
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.EmailChangeRequest
import com.kursbul.core.model.NotificationPreference
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertTrue
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

/** The account settings calls (API docs 13 "Settings", 17 and 20): paths with the account id, bodies, answers. */
class AccountSettingsApiTest {
    private lateinit var server: MockWebServer
    private lateinit var account: AccountApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        account = AccountApi(ApiClient(server.url("/")))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).addHeader("Content-Type", "application/json").build()

    private fun empty(code: Int) = MockResponse.Builder().code(code).build()

    @Test
    fun theLocationAnswerIsPutOnTheAndroidLocationPathWithOnlyTheStatus() = runBlocking<Unit> {
        server.enqueue(empty(204))
        account.reportLocationPermission("a1", AppPermissionStatus.DENIED)
        val sent = server.takeRequest()
        assertEquals("PUT", sent.method)
        assertEquals("/api/v1/accounts/a1/app-permissions/android/location", sent.url.encodedPath)
        assertEquals("""{"status":"DENIED"}""", sent.body!!.utf8())
    }

    @Test
    fun changePasswordPutsBothPasswords() = runBlocking<Unit> {
        server.enqueue(empty(204))
        account.changePassword("a1", ChangePasswordRequest("eski-sifre1", "yeni-sifre12"))
        val sent = server.takeRequest()
        assertEquals("PUT", sent.method)
        assertEquals("/api/v1/accounts/a1/password", sent.url.encodedPath)
        assertEquals("""{"currentPassword":"eski-sifre1","newPassword":"yeni-sifre12"}""", sent.body!!.utf8())
    }

    @Test
    fun theEmailChangeStepsUseTheirOwnPathsAndLeaveOutTheUnusedProof() = runBlocking<Unit> {
        server.enqueue(empty(202))
        server.enqueue(empty(202))
        server.enqueue(empty(202))
        server.enqueue(empty(204))
        account.sendEmailChangeCode("a1")
        account.requestEmailChange("a1", EmailChangeRequest("yeni@example.com", currentPassword = "sifre12345"))
        account.requestEmailChange("a1", EmailChangeRequest("yeni@example.com", code = "123456"))
        account.confirmEmailChange("a1", "654321")

        val code = server.takeRequest()
        assertEquals("POST", code.method)
        assertEquals("/api/v1/accounts/a1/email-change/code", code.url.encodedPath)

        val withPassword = server.takeRequest().body!!.utf8()
        assertEquals("""{"newEmail":"yeni@example.com","currentPassword":"sifre12345"}""", withPassword)
        val withCode = server.takeRequest()
        assertEquals("/api/v1/accounts/a1/email-change", withCode.url.encodedPath)
        assertEquals("""{"newEmail":"yeni@example.com","code":"123456"}""", withCode.body!!.utf8())

        val confirm = server.takeRequest()
        assertEquals("/api/v1/accounts/a1/email-change/confirm", confirm.url.encodedPath)
        assertEquals("""{"code":"654321"}""", confirm.body!!.utf8())
    }

    @Test
    fun secretsNeverShowInToString() {
        assertFalse(ChangePasswordRequest("p1", "p2").toString().contains("p1"))
        assertFalse(EmailChangeRequest("e@x.com", currentPassword = "gizli").toString().contains("gizli"))
    }

    @Test
    fun preferencesReadAndSaveOnlyTheListedSwitches() = runBlocking<Unit> {
        server.enqueue(ok("""{"preferences":[{"type":"NEW_MESSAGE","channel":"EMAIL","enabled":false},{"type":"NEW_MESSAGE","channel":"PUSH","enabled":true}]}"""))
        server.enqueue(ok("""{"preferences":[{"type":"NEW_MESSAGE","channel":"EMAIL","enabled":true}]}"""))
        val read = account.notificationPreferences("a1")
        assertEquals(2, read.preferences.size)
        assertFalse(read.preferences.first().enabled)
        val saved = account.saveNotificationPreferences("a1", listOf(NotificationPreference("NEW_MESSAGE", "EMAIL", true)))
        assertTrue(saved.preferences.single().enabled)

        assertEquals("/api/v1/accounts/a1/notification-preferences", server.takeRequest().url.encodedPath)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("""{"preferences":[{"type":"NEW_MESSAGE","channel":"EMAIL","enabled":true}]}""", put.body!!.utf8())
    }

    @Test
    fun interestsReadAndReplaceTheWholeSet() = runBlocking<Unit> {
        server.enqueue(ok("""[{"id":7,"slug":"yuzme","nameTr":"Yüzme","nameEn":"Swimming","type":"SPORTS"}]"""))
        server.enqueue(ok("""[]"""))
        val list = account.branchInterests("a1")
        assertEquals(7, list.single().id)
        assertEquals(CourseType.SPORTS, list.single().type)
        assertEquals(emptyList(), account.setBranchInterests("a1", emptyList()))

        assertEquals("/api/v1/accounts/a1/branch-interests", server.takeRequest().url.encodedPath)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("""{"branchIds":[]}""", put.body!!.utf8())
    }

    @Test
    fun exportReturnsTheFileText() = runBlocking<Unit> {
        server.enqueue(ok("""{"formatVersion":1}"""))
        assertEquals("""{"formatVersion":1}""", account.exportData("a1"))
        val sent = server.takeRequest()
        assertEquals("GET", sent.method)
        assertEquals("/api/v1/accounts/a1/data-export", sent.url.encodedPath)
    }
}
