package com.kursbul.app.testing

import com.kursbul.core.api.Chat
import com.kursbul.core.model.BlockedProvider
import com.kursbul.core.model.ChatMessage
import com.kursbul.core.model.ChatSide
import com.kursbul.core.model.Conversation
import com.kursbul.core.model.MessagePage
import com.kursbul.core.model.Page
import java.time.Instant

/** Made-up conversation (no real person). */
fun conversation(id: String = "cv1", unread: Int = 0, canSend: Boolean = true, blockedByMe: Boolean = false) = Conversation(
    id = id,
    providerId = "p1",
    providerName = "Örnek Kulüp",
    courseId = "c1",
    courseName = "Kurs c1",
    unreadCount = unread,
    canSend = canSend,
    blockedByMe = blockedByMe,
)

fun chatMessage(id: String, own: Boolean = false, body: String = "metin $id", at: String = "2026-12-20T10:00:00Z") =
    ChatMessage(id = id, side = if (own) ChatSide.USER else ChatSide.PROVIDER, own = own, body = body, createdAt = Instant.parse(at))

fun conversationsPage(page: Int, totalPages: Int, from: Int, count: Int) =
    Page(items = (from until from + count).map { conversation("cv$it") }, page = page, size = count, totalElements = totalPages * count.toLong(), totalPages = totalPages)

/** A scriptable [Chat]: every call is recorded in [calls] by name only (never a message text). */
class FakeChat : Chat {
    val calls = mutableListOf<String>()
    val sent = mutableListOf<String>()

    var onList: suspend (Int) -> Page<Conversation> = { Page() }
    var onGet: suspend (String) -> Conversation = { conversation(it) }
    var onMessages: suspend (before: String?, after: String?) -> MessagePage = { _, _ -> MessagePage() }
    var onSend: suspend (String) -> ChatMessage = { chatMessage("sent-1", own = true, body = it) }
    var onStart: suspend (providerId: String, courseId: String?, body: String) -> Conversation = { _, _, _ -> conversation("started") }
    var onMarkRead: suspend (String) -> Conversation = { conversation(it) }
    var onBlock: suspend (String) -> Conversation = { conversation(it, canSend = false, blockedByMe = true) }
    var onUnblock: suspend (String) -> Conversation = { conversation(it) }
    var onBlocks: suspend () -> List<BlockedProvider> = { emptyList() }

    override suspend fun list(accountId: String, page: Int, size: Int, sort: String?): Page<Conversation> {
        calls += "list $page"
        return onList(page)
    }

    override suspend fun get(accountId: String, conversationId: String): Conversation {
        calls += "get $conversationId"
        return onGet(conversationId)
    }

    override suspend fun messages(accountId: String, conversationId: String, before: String?, after: String?, size: Int): MessagePage {
        calls += "messages ${before?.let { "before $it" } ?: after?.let { "after $it" } ?: "newest"}"
        return onMessages(before, after)
    }

    override suspend fun send(accountId: String, conversationId: String, body: String, courseId: String?): ChatMessage {
        calls += "send"
        sent += body
        return onSend(body)
    }

    override suspend fun start(accountId: String, providerId: String, courseId: String?, body: String): Conversation {
        calls += "start $providerId ${courseId ?: "-"}"
        sent += body
        return onStart(providerId, courseId, body)
    }

    override suspend fun markRead(accountId: String, conversationId: String): Conversation {
        calls += "read $conversationId"
        return onMarkRead(conversationId)
    }

    override suspend fun block(accountId: String, conversationId: String): Conversation {
        calls += "block $conversationId"
        return onBlock(conversationId)
    }

    override suspend fun unblock(accountId: String, conversationId: String): Conversation {
        calls += "unblock $conversationId"
        return onUnblock(conversationId)
    }

    override suspend fun blocks(accountId: String): List<BlockedProvider> {
        calls += "blocks"
        return onBlocks()
    }
}
