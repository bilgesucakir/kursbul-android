package com.kursbul.core.api

import com.kursbul.core.model.CourseType
import com.kursbul.core.model.MyCourse
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertTrue
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

class MyCoursesApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: MyCoursesApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = MyCoursesApi(ApiClient(server.url("/")))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).addHeader("Content-Type", "application/json").build()

    @Test
    fun coursesReadsTheRowsOfTheAccount() = runBlocking<Unit> {
        server.enqueue(
            ok(
                """{"items":[{"applicationId":"ap1","source":"APPLICATION","courseId":"c1","courseType":"SPORTS","lessonFormat":"GROUP","courseName":"Yüzme",
                "providerId":"p1","providerName":"Örnek Kulüp","applicantFirstName":"Ali","applicantLastName":"Yılmaz","newField":1},
                {"applicationId":null,"source":"ENROLMENT","studentId":"s1","courseId":"c2","courseType":"NEW_TYPE","lessonFormat":"ONE_TO_ONE","courseName":"Piyano",
                "providerId":"p2","providerName":"Müzik Evi","applicantFirstName":"Ayşe","applicantLastName":"Yılmaz"}],"page":0,"size":100,"totalElements":2,"totalPages":1}""",
            ),
        )
        val page = api.courses("acc1")
        val req = server.takeRequest()
        assertEquals("/api/v1/accounts/acc1/courses?page=0&size=100", req.url.let { it.encodedPath + "?" + it.encodedQuery })
        assertEquals(2, page.items.size)
        assertEquals("ap1", page.items[0].key)
        assertEquals(CourseType.SPORTS, page.items[0].courseType)
        assertEquals("e:s1:c2", page.items[1].key)
        assertEquals(CourseType.UNKNOWN, page.items[1].courseType)
    }

    @Test
    fun eventsAndPendingJoinsAskTheirOwnPaths() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[{"id":"e1","courseId":"c1","courseName":"Yüzme","title":"Gösteri","startsAt":"2026-12-28T15:00:00Z","endsAt":null,"place":"Havuz"}],"page":0,"size":5,"totalElements":1,"totalPages":1}"""))
        server.enqueue(ok("""{"items":[{"id":"j1","courseId":"c3","courseName":"Resim","providerName":"Atölye","status":"PENDING","studentFirstName":"Can","studentLastName":"Ak"}],"page":0,"size":100,"totalElements":1,"totalPages":1}"""))
        val events = api.upcomingEvents("acc1")
        val joins = api.pendingJoins("acc1")
        assertEquals("/api/v1/accounts/acc1/events?page=0&size=5", server.takeRequest().url.let { it.encodedPath + "?" + it.encodedQuery })
        assertEquals("/api/v1/accounts/acc1/course-joins?status=PENDING&page=0&size=100", server.takeRequest().url.let { it.encodedPath + "?" + it.encodedQuery })
        assertEquals(Instant.parse("2026-12-28T15:00:00Z"), events.items[0].startsAt)
        assertEquals("Can Ak", joins.items[0].studentName)
    }

    @Test
    fun withdrawJoinPostsToItsPath() = runBlocking<Unit> {
        server.enqueue(ok("""{"id":"j1","courseId":"c3","courseName":"Resim","providerName":"Atölye","status":"WITHDRAWN","studentFirstName":"Can","studentLastName":"Ak"}"""))
        val j = api.withdrawJoin("acc1", "j1")
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/v1/accounts/acc1/course-joins/j1/withdraw", req.url.encodedPath)
        assertEquals("WITHDRAWN", j.status)
    }

    @Test
    fun forOtherComparesTheWholeNameWithoutCaseOrSpaces() {
        val row = MyCourse(courseId = "c1", applicantFirstName = "Ali", applicantLastName = "Yılmaz")
        assertFalse(row.isForOther("ali ", "YILMAZ"))
        assertTrue(row.isForOther("Ayşe", "Yılmaz"))
        assertFalse(row.isForOther(null, "Yılmaz"))
    }
}
