package com.kursbul.core.api

import com.kursbul.core.applications.ApplicationStatuses
import com.kursbul.core.model.ApplicantBlock
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.ApplicationConsents
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.ApplicationRequest
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ApplicationStep
import com.kursbul.core.model.HealthBlock
import com.kursbul.core.model.RejectionReason
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNotNull
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ApplicationApiTest {
    private lateinit var server: MockWebServer
    private lateinit var applications: ApplicationApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        applications = ApplicationApi(ApiClient(server.url("/")))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun ok(body: String, code: Int = 200) = MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json").build()

    private val detailJson = """
        {"id":"ap1","version":2,"status":"TRYOUT_PENDING","courseId":"c1","courseType":"SPORTS","courseName":"Yüzme","providerId":"p1","providerName":"Örnek Kulüp",
         "applicant":{"firstName":"Ali","lastName":"Yılmaz","birthDate":"2016-05-01","age":10,"gender":"MALE","phone":null,"grade":null},
         "relationship":"CHILD","guardian":{"firstName":"Ayşe","lastName":"Yılmaz","phone":"05321234567","relationship":"MOTHER"},
         "notes":"Merhaba","healthWarningsAcknowledged":true,
         "health":{"heightCm":140,"weightKg":35.5,"hasSupportNeeds":false,"supportNeedsText":null},
         "tryout":{"at":"2026-12-25T14:00:00Z","place":"Havuz","notes":null},
         "rejectionReason":null,"rejectionNote":null,"removalNote":null,
         "submittedAt":"2026-12-20T10:00:00Z","updatedAt":"2026-12-21T10:00:00Z","acceptedAt":null,"finalStatusAt":null,"somethingNew":1}
    """.trimIndent()

    @Test
    fun submitPostsTheBodyWithoutEmptyBlocksAndReadsTheNewApplication() = runBlocking<Unit> {
        server.enqueue(ok(detailJson, 201))
        val request = ApplicationRequest(
            courseId = "c1",
            applicant = ApplicantBlock("Ali", "Yılmaz", LocalDate.of(2016, 5, 1), ApplicantGender.MALE),
            relationship = ApplicationRelationship.CHILD,
            consents = ApplicationConsents(privacyNoticeVersion = "p1"),
        )
        val created = applications.submit("a1", request)
        val sent = server.takeRequest()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/accounts/a1/applications", sent.url.encodedPath)
        val body = sent.body!!.utf8()
        assertTrue(body.contains("\"courseId\":\"c1\""))
        assertTrue(body.contains("\"birthDate\":\"2016-05-01\""))
        assertTrue(body.contains("\"gender\":\"MALE\""))
        assertTrue(body.contains("\"relationship\":\"CHILD\""))
        assertTrue(body.contains("\"privacyNoticeVersion\":\"p1\""))
        assertFalse(body.contains("guardian\":{"))
        assertFalse(body.contains("health"))
        assertFalse(body.contains("notes"))
        assertFalse(body.contains("phone"))
        assertEquals("ap1", created.id)
        assertEquals(ApplicationStatus.TRYOUT_PENDING, created.status)
    }

    @Test
    fun healthAndGuardianBlocksAreSentWhenGiven() = runBlocking<Unit> {
        server.enqueue(ok(detailJson, 201))
        val request = ApplicationRequest(
            courseId = "c1",
            applicant = ApplicantBlock("Ali", "Yılmaz", LocalDate.of(2016, 5, 1), ApplicantGender.MALE, grade = 5),
            relationship = ApplicationRelationship.CHILD,
            health = HealthBlock(heightCm = 140, weightKg = 35.5, hasSupportNeeds = false),
            healthWarningsAcknowledged = true,
            consents = ApplicationConsents("p1", healthDataConsent = true, healthConsentVersion = "h1"),
        )
        applications.submit("a1", request)
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body.contains("\"heightCm\":140"))
        assertTrue(body.contains("\"weightKg\":35.5"))
        assertTrue(body.contains("\"hasSupportNeeds\":false"))
        assertTrue(body.contains("\"healthWarningsAcknowledged\":true"))
        assertTrue(body.contains("\"healthDataConsent\":true"))
        assertTrue(body.contains("\"grade\":5"))
    }

    @Test
    fun anApplicationReadsEveryAnswerAndIgnoresNewFields() = runBlocking<Unit> {
        server.enqueue(ok(detailJson))
        val a = applications.get("a1", "ap1")
        assertEquals("/api/v1/accounts/a1/applications/ap1", server.takeRequest().url.encodedPath)
        assertEquals("Ali", a.applicant.firstName)
        assertEquals(LocalDate.of(2016, 5, 1), a.applicant.birthDate)
        assertEquals(ApplicantGender.MALE, a.applicant.gender)
        assertEquals("Ayşe", a.guardian?.firstName)
        assertEquals(35.5, a.health?.weightKg)
        assertEquals("Havuz", a.tryout?.place)
        assertEquals(Instant.parse("2026-12-25T14:00:00Z"), a.tryout?.at)
        assertTrue(a.healthWarningsAcknowledged)
        assertNull(a.rejectionReason)
    }

    @Test
    fun listAsksForTheStatusAndThePageAndReadsTheRows() = runBlocking<Unit> {
        server.enqueue(
            ok(
                """{"items":[{"id":"ap1","version":1,"status":"WITHDRAWN","courseId":null,"courseType":"ART","courseName":"Resim","providerName":"Atölye",
                    "applicantFirstName":"Ali","applicantLastName":"Yılmaz","applicantAge":10,"applicantGrade":null,"relationship":"SELF",
                    "submittedAt":"2026-12-20T10:00:00Z","updatedAt":"2026-12-20T11:00:00Z"},
                    {"id":"ap2","status":"BRAND_NEW_STATUS","courseName":"Kurs"}],
                   "page":1,"size":20,"totalElements":22,"totalPages":2}""",
            ),
        )
        val page = applications.list("a1", ApplicationStatus.WITHDRAWN, page = 1)
        val url = server.takeRequest().url
        assertEquals("/api/v1/accounts/a1/applications", url.encodedPath)
        assertEquals("WITHDRAWN", url.queryParameter("status"))
        assertEquals("1", url.queryParameter("page"))
        assertEquals("10", url.queryParameter("size"))
        assertEquals(2, page.items.size)
        assertEquals(ApplicationStatus.WITHDRAWN, page.items[0].status)
        assertNull(page.items[0].courseId)
        assertEquals(ApplicationStatus.UNKNOWN, page.items[1].status)
        assertTrue(page.hasMore.not())
    }

    @Test
    fun listWithoutAStatusSendsNone() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}"""))
        applications.list("a1", null, page = 0)
        val url = server.takeRequest().url
        assertNull(url.queryParameter("status"))
        assertEquals("0", url.queryParameter("page"))
    }

    @Test
    fun withdrawLeaveAndHealthConsentUseTheirOwnPaths() = runBlocking<Unit> {
        server.enqueue(ok(detailJson.replace("TRYOUT_PENDING", "WITHDRAWN")))
        val withdrawn = applications.withdraw("a1", "ap1")
        val w = server.takeRequest()
        assertEquals("POST", w.method)
        assertEquals("/api/v1/accounts/a1/applications/ap1/withdraw", w.url.encodedPath)
        assertEquals(ApplicationStatus.WITHDRAWN, withdrawn.status)

        server.enqueue(ok(detailJson.replace("TRYOUT_PENDING", "LEFT")))
        applications.leave("a1", "ap1")
        assertEquals("/api/v1/accounts/a1/applications/ap1/leave", server.takeRequest().url.encodedPath)

        server.enqueue(MockResponse.Builder().code(204).build())
        applications.withdrawHealthConsent("a1", "ap1")
        val h = server.takeRequest()
        assertEquals("DELETE", h.method)
        assertEquals("/api/v1/accounts/a1/applications/ap1/health-consent", h.url.encodedPath)
    }

    @Test
    fun anErrorCodeComesThrough() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(409).body("""{"code":"DUPLICATE_APPLICATION","message":"x"}""").build())
        val request = ApplicationRequest(
            "c1", ApplicantBlock("Ali", "Yılmaz", LocalDate.of(2016, 5, 1)), ApplicationRelationship.CHILD, consents = ApplicationConsents("p1"),
        )
        try {
            applications.submit("a1", request)
            throw AssertionError("expected an error")
        } catch (e: ApiError) {
            assertEquals(409, e.status)
            assertEquals("DUPLICATE_APPLICATION", e.code)
        }
    }

    @Test
    fun theRequestAndTheAnswerDoNotPrintTheirPeople() = runBlocking<Unit> {
        server.enqueue(ok(detailJson))
        val a = applications.get("a1", "ap1")
        assertFalse(a.toString().contains("Ali"))
        assertFalse(a.applicant.toString().contains("Ali"))
        assertFalse(a.health.toString().contains("140"))
        assertNotNull(a.guardian)
    }

    // ---- statuses ----

    @Test
    fun onlyAnOpenApplicationCanBeWithdrawnAndOnlyAnAcceptedOneLeft() {
        for (s in listOf(ApplicationStatus.SUBMITTED, ApplicationStatus.IN_REVIEW, ApplicationStatus.TRYOUT_PENDING)) {
            assertTrue(ApplicationStatuses.canWithdraw(s), s.name)
            assertFalse(ApplicationStatuses.canLeave(s), s.name)
        }
        for (s in listOf(ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN, ApplicationStatus.LEFT, ApplicationStatus.REMOVED, ApplicationStatus.COURSE_DELETED, ApplicationStatus.UNKNOWN)) {
            assertFalse(ApplicationStatuses.canWithdraw(s), s.name)
            assertFalse(ApplicationStatuses.canLeave(s), s.name)
        }
        assertTrue(ApplicationStatuses.canLeave(ApplicationStatus.ACCEPTED))
        assertFalse(ApplicationStatuses.canWithdraw(ApplicationStatus.ACCEPTED))
    }

    @Test
    fun statusTonesFollowTheMeaning() {
        assertEquals(ApplicationStatuses.Tone.OK, ApplicationStatuses.tone(ApplicationStatus.ACCEPTED))
        assertEquals(ApplicationStatuses.Tone.WARN, ApplicationStatuses.tone(ApplicationStatus.TRYOUT_PENDING))
        assertEquals(ApplicationStatuses.Tone.NEUTRAL, ApplicationStatuses.tone(ApplicationStatus.SUBMITTED))
        assertEquals(ApplicationStatuses.Tone.NEUTRAL, ApplicationStatuses.tone(ApplicationStatus.IN_REVIEW))
        for (s in listOf(ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN, ApplicationStatus.LEFT, ApplicationStatus.REMOVED, ApplicationStatus.COURSE_DELETED)) {
            assertEquals(ApplicationStatuses.Tone.BAD, ApplicationStatuses.tone(s), s.name)
        }
        assertFalse(ApplicationStatus.COURSE_DELETED in ApplicationStatuses.FILTER)
        assertFalse(ApplicationStatus.UNKNOWN in ApplicationStatuses.FILTER)
    }

    @Test
    fun theTimelineHasTheDatesOldestFirstAndTheEndOnlyForAnEndedStatus() = runBlocking<Unit> {
        server.enqueue(
            ok(
                detailJson.replace("TRYOUT_PENDING", "LEFT").replace("\"acceptedAt\":null", "\"acceptedAt\":\"2026-12-22T10:00:00Z\"")
                    .replace("\"finalStatusAt\":null", "\"finalStatusAt\":\"2026-12-30T10:00:00Z\""),
            ),
        )
        val a = applications.get("a1", "ap1")
        // No history from this (older) answer: the steps come from the dates, newest first
        val t = ApplicationStatuses.steps(a)
        assertEquals(listOf(ApplicationStatus.LEFT, ApplicationStatus.ACCEPTED, ApplicationStatus.SUBMITTED), t.map { it.status })
        // an application that is still open has only its sending
        val open = a.copy(status = ApplicationStatus.IN_REVIEW, acceptedAt = null, finalStatusAt = null)
        assertEquals(listOf(ApplicationStatus.SUBMITTED), ApplicationStatuses.steps(open).map { it.status })
        // With the API history every step shows, newest first, whatever order it came in
        val withHistory = open.copy(
            history = listOf(
                ApplicationStep(ApplicationStatus.SUBMITTED, java.time.Instant.parse("2026-12-19T10:00:00Z")),
                ApplicationStep(ApplicationStatus.IN_REVIEW, java.time.Instant.parse("2026-12-21T10:00:00Z")),
            ),
        )
        assertEquals(listOf(ApplicationStatus.IN_REVIEW, ApplicationStatus.SUBMITTED), ApplicationStatuses.steps(withHistory).map { it.status })
        assertNull(a.rejectionReason)
        assertEquals(RejectionReason.OTHER, a.copy(rejectionReason = RejectionReason.OTHER).rejectionReason)
    }
}
