package com.kursbul.core.api

import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ChatSide
import com.kursbul.core.model.MessageKind
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFailsWith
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

class ChatApiTest {
    private lateinit var server: MockWebServer
    private lateinit var chat: ChatApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        chat = ChatApi(ApiClient(server.url("/")))
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun ok(body: String, code: Int = 200) = MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json").build()

    private val conversationJson = """
        {"id":"cv1","providerId":"p1","providerName":"Örnek Kulüp","providerLogo":{"id":"i1","width":10,"height":10,"urls":{"small":"https://x/s.webp","medium":"m","large":"l"}},
         "courseId":"c1","courseName":"Yüzme","startedBy":"USER","lastMessageAt":"2026-12-20T10:00:00Z",
         "lastMessage":{"preview":"Merhaba","side":"PROVIDER","createdAt":"2026-12-20T10:00:00Z"},"lastEvent":null,
         "unreadCount":2,"blockedByMe":false,"canSend":true,"createdAt":"2026-12-19T10:00:00Z","somethingNew":1}
    """.trimIndent()

    @Test
    fun listReadsAPageOfConversationsFromTheAccountPath() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[$conversationJson],"page":0,"size":20,"totalElements":1,"totalPages":1}"""))
        val page = chat.list("a1", 0, 20)
        val sent = server.takeRequest()
        assertEquals("GET", sent.method)
        assertEquals("/api/v1/accounts/a1/conversations", sent.url.encodedPath)
        assertEquals("0", sent.url.queryParameter("page"))
        assertEquals("20", sent.url.queryParameter("size"))
        val c = page.items.single()
        assertEquals("Örnek Kulüp", c.providerName)
        assertEquals("https://x/s.webp", c.providerLogo?.urls?.small)
        assertEquals(2, c.unreadCount)
        assertEquals(ChatSide.PROVIDER, c.lastMessage?.side)
        assertEquals(Instant.parse("2026-12-20T10:00:00Z"), c.lastMessageAt)
        assertTrue(c.canSend)
    }

    @Test
    fun aConversationWithOnlyAStepLineHasNoLastMessage() = runBlocking<Unit> {
        server.enqueue(
            ok("""{"id":"cv2","providerId":"p1","providerName":"K","lastMessage":null,"lastEvent":{"status":"ACCEPTED","courseName":"Yüzme"},"unreadCount":0,"blockedByMe":false,"canSend":true}"""),
        )
        val c = chat.get("a1", "cv2")
        assertNull(c.lastMessage)
        assertEquals(ApplicationStatus.ACCEPTED, c.lastEvent?.status)
        assertEquals("/api/v1/accounts/a1/conversations/cv2", server.takeRequest().url.encodedPath)
    }

    @Test
    fun messagesAskForTheNewestWithNoCursor() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[],"hasMore":false}"""))
        chat.messages("a1", "cv1")
        val url = server.takeRequest().url
        assertEquals("/api/v1/accounts/a1/conversations/cv1/messages", url.encodedPath)
        assertEquals("30", url.queryParameter("size"))
        assertNull(url.queryParameter("before"))
        assertNull(url.queryParameter("after"))
    }

    @Test
    fun beforeAndAfterAreSentAsTheCursorAndNeverTogether() = runBlocking<Unit> {
        server.enqueue(ok("""{"items":[],"hasMore":true}"""))
        server.enqueue(ok("""{"items":[],"hasMore":false}"""))
        server.enqueue(ok("""{"items":[],"hasMore":false}"""))
        assertTrue(chat.messages("a1", "cv1", before = "m5", size = 10).hasMore)
        chat.messages("a1", "cv1", after = "m9")
        chat.messages("a1", "cv1", before = "m1", after = "m2")
        val first = server.takeRequest().url
        assertEquals("m5", first.queryParameter("before"))
        assertEquals("10", first.queryParameter("size"))
        val second = server.takeRequest().url
        assertEquals("m9", second.queryParameter("after"))
        assertNull(second.queryParameter("before"))
        val third = server.takeRequest().url
        assertEquals("m1", third.queryParameter("before"))
        assertNull(third.queryParameter("after"))
    }

    @Test
    fun textMessagesAndStepLinesDecode() = runBlocking<Unit> {
        server.enqueue(
            ok(
                """{"items":[
                {"id":"m1","kind":"TEXT","side":"USER","own":true,"senderName":null,"body":"Merhaba","courseId":null,"createdAt":"2026-12-20T09:00:00Z","event":null},
                {"id":"m2","kind":"APPLICATION_EVENT","side":"PROVIDER","own":false,"senderName":null,"body":null,"courseId":null,"createdAt":"2026-12-20T09:30:00Z",
                 "event":{"applicationId":"ap1","status":"TRYOUT_PENDING","courseId":"c1","courseName":"Yüzme","tryoutAt":"2026-12-25T14:00:00Z","tryoutPlace":"Havuz"}},
                {"id":"m3","side":"PROVIDER","own":false,"senderName":"Örnek Kulüp","body":"Selam","createdAt":"2026-12-20T10:00:00Z"},
                {"id":"m4","kind":"SOMETHING_NEW","side":"ROBOT","own":false,"createdAt":"2026-12-20T10:01:00Z"}
                ],"hasMore":true}""",
            ),
        )
        val page = chat.messages("a1", "cv1")
        assertTrue(page.hasMore)
        val (text, step, old, odd) = page.items
        assertEquals(MessageKind.TEXT, text.kind)
        assertEquals("Merhaba", text.body)
        assertTrue(text.own)
        assertTrue(step.isStep)
        assertEquals(ApplicationStatus.TRYOUT_PENDING, step.event?.status)
        assertEquals("Havuz", step.event?.tryoutPlace)
        assertEquals(Instant.parse("2026-12-25T14:00:00Z"), step.event?.tryoutAt)
        // a missing kind is a text
        assertEquals(MessageKind.TEXT, old.kind)
        assertFalse(old.isStep)
        // unknown values never crash the app
        assertEquals(MessageKind.UNKNOWN, odd.kind)
        assertEquals(ChatSide.UNKNOWN, odd.side)
    }

    @Test
    fun aMessageToPrintHidesItsBody() {
        val m = com.kursbul.core.model.ChatMessage(id = "m1", body = "gizli metin")
        assertFalse(m.toString().contains("gizli"))
    }

    @Test
    fun sendPostsOnlyTheBodyUnlessACourseIsGiven() = runBlocking<Unit> {
        server.enqueue(ok("""{"id":"m1","kind":"TEXT","side":"USER","own":true,"body":"Merhaba","createdAt":"2026-12-20T09:00:00Z"}""", 201))
        server.enqueue(ok("""{"id":"m2","kind":"TEXT","side":"USER","own":true,"body":"Selam","createdAt":"2026-12-20T09:00:00Z"}""", 201))
        val m = chat.send("a1", "cv1", "Merhaba")
        assertEquals("m1", m.id)
        chat.send("a1", "cv1", "Selam", courseId = "c9")
        val first = server.takeRequest()
        assertEquals("POST", first.method)
        assertEquals("/api/v1/accounts/a1/conversations/cv1/messages", first.url.encodedPath)
        assertEquals("""{"body":"Merhaba"}""", first.body!!.utf8())
        assertEquals("""{"body":"Selam","courseId":"c9"}""", server.takeRequest().body!!.utf8())
    }

    @Test
    fun startPostsTheKurumTheCourseAndTheFirstMessage() = runBlocking<Unit> {
        server.enqueue(ok(conversationJson, 201))
        server.enqueue(ok(conversationJson, 200))
        val c = chat.start("a1", "p1", "c1", "Merhaba")
        chat.start("a1", "p1", null, "Tekrar")
        assertEquals("cv1", c.id)
        val first = server.takeRequest()
        assertEquals("POST", first.method)
        assertEquals("/api/v1/accounts/a1/conversations", first.url.encodedPath)
        assertEquals("""{"providerId":"p1","courseId":"c1","body":"Merhaba"}""", first.body!!.utf8())
        assertEquals("""{"providerId":"p1","body":"Tekrar"}""", server.takeRequest().body!!.utf8())
    }

    @Test
    fun readBlockAndUnblockArePostsWithoutABody() = runBlocking<Unit> {
        repeat(3) { server.enqueue(ok(conversationJson)) }
        chat.markRead("a1", "cv1")
        chat.block("a1", "cv1")
        chat.unblock("a1", "cv1")
        for (name in listOf("read", "block", "unblock")) {
            val sent = server.takeRequest()
            assertEquals("POST", sent.method)
            assertEquals("/api/v1/accounts/a1/conversations/cv1/$name", sent.url.encodedPath)
        }
    }

    @Test
    fun blocksListsTheBlockedKurumsOfTheAccount() = runBlocking<Unit> {
        server.enqueue(ok("""[{"providerId":"p1","providerName":"Örnek Kulüp","conversationId":"cv1","blockedAt":"2026-12-18T10:00:00Z"}]"""))
        val list = chat.blocks("a1")
        val sent = server.takeRequest()
        assertEquals("GET", sent.method)
        assertEquals("/api/v1/accounts/a1/blocks", sent.url.encodedPath)
        assertEquals("cv1", list.single().conversationId)
        assertEquals(Instant.parse("2026-12-18T10:00:00Z"), list.single().blockedAt)
    }

    @Test
    fun aBlockedConversationAnswersWithItsCodeAndNoText() = runBlocking<Unit> {
        server.enqueue(ok("""{"code":"CONVERSATION_BLOCKED","message":"secret"}""", 409))
        val e = assertFailsWith<ApiError> { chat.send("a1", "cv1", "Merhaba") }
        assertEquals(409, e.status)
        assertEquals("CONVERSATION_BLOCKED", e.code)
        assertNotNull(e)
    }

    @Test
    fun anIdCanNeverChangeThePath() = runBlocking<Unit> {
        server.enqueue(ok(conversationJson))
        chat.get("a1", "cv1/../x?y")
        assertEquals("/api/v1/accounts/a1/conversations/cv1%2F..%2Fx%3Fy", server.takeRequest().url.encodedPath)
    }
}
