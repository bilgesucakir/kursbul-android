package com.kursbul.core.api

import com.kursbul.core.model.BlockedProvider
import com.kursbul.core.model.ChatMessage
import com.kursbul.core.model.Conversation
import com.kursbul.core.model.MessagePage
import com.kursbul.core.model.Page
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

@Serializable
internal data class StartConversationRequest(val providerId: String, val courseId: String? = null, val body: String)

@Serializable
internal data class SendMessageRequest(val body: String, val courseId: String? = null)

/**
 * What Mesajlar needs from the API, user side (doc 21). A fake replaces it in tests. The account id is always in the path; there is no `/me`.
 * Message bodies are personal data: they are only sent and returned, never logged or stored here.
 */
public interface Chat {
    /** `GET /accounts/{accountId}/conversations`: newest activity first; [page] counts from 0. */
    /** [sort] NEWEST, OLDEST, NAME_ASC or NAME_DESC: the kurum side only; null leaves it out. */
    public suspend fun list(accountId: String, page: Int, size: Int = SearchApi.PAGE_SIZE, sort: String? = null): Page<Conversation>

    /** `GET .../conversations/{conversationId}`; 404 `CONVERSATION_NOT_FOUND` when it is not this account's. */
    public suspend fun get(accountId: String, conversationId: String): Conversation

    /**
     * `GET .../messages`: with no cursor the newest [size] messages; [before] = older than that message id (scrolling back);
     * [after] = newer than that message id (polling). Both together is refused by the API; here [before] wins.
     */
    public suspend fun messages(accountId: String, conversationId: String, before: String? = null, after: String? = null, size: Int = MESSAGE_PAGE_SIZE): MessagePage

    /** `POST .../messages` (201): [body] is trimmed by the caller, 1 to [MESSAGE_MAX] characters. */
    public suspend fun send(accountId: String, conversationId: String, body: String, courseId: String? = null): ChatMessage

    /** `POST /accounts/{accountId}/conversations`: 201 a new thread, 200 the existing one reused; either way [body] is sent as a message. */
    public suspend fun start(accountId: String, providerId: String, courseId: String?, body: String): Conversation

    /** `POST .../read`: the conversation with `unreadCount` 0. */
    public suspend fun markRead(accountId: String, conversationId: String): Conversation

    /** `POST .../block` (idempotent). */
    public suspend fun block(accountId: String, conversationId: String): Conversation

    /** `POST .../unblock` (idempotent; clears only this side's block). */
    public suspend fun unblock(accountId: String, conversationId: String): Conversation

    /** `GET /accounts/{accountId}/blocks`: the kurums this account blocked. */
    public suspend fun blocks(accountId: String): List<BlockedProvider>

    public companion object {
        /** One message is 1 to 2000 characters after trimming (doc 21). */
        public const val MESSAGE_MAX: Int = 2000

        /** The size of one messages request (the API default). */
        public const val MESSAGE_PAGE_SIZE: Int = 30
    }
}

/**
 * [root] "accounts" is the user's side (the ids are account ids); "providers" is the kurum's side (API doc 21, the ids are kurum ids, one
 * shared read mark for the kurum). The kurum side has no [start] or [blocks]: it starts a thread only from an application.
 */
public class ChatApi(private val api: ApiClient, private val root: String = "accounts") : Chat {
    private fun base(ownerId: String) = listOf(root, ownerId, "conversations")

    override suspend fun list(accountId: String, page: Int, size: Int, sort: String?): Page<Conversation> =
        api.get(base(accountId), listOfNotNull(sort?.let { "sort" to it }, "page" to page.toString(), "size" to size.toString()))

    override suspend fun get(accountId: String, conversationId: String): Conversation = api.get(base(accountId) + conversationId)

    override suspend fun messages(accountId: String, conversationId: String, before: String?, after: String?, size: Int): MessagePage {
        val query = buildList {
            if (before != null) add("before" to before) else if (after != null) add("after" to after)
            add("size" to size.toString())
        }
        return api.get(base(accountId) + conversationId + "messages", query)
    }

    override suspend fun send(accountId: String, conversationId: String, body: String, courseId: String?): ChatMessage =
        api.post(base(accountId) + conversationId + "messages", SendMessageRequest(body, courseId))

    override suspend fun start(accountId: String, providerId: String, courseId: String?, body: String): Conversation =
        api.post(base(accountId), StartConversationRequest(providerId, courseId, body))

    override suspend fun markRead(accountId: String, conversationId: String): Conversation = action(accountId, conversationId, "read")

    override suspend fun block(accountId: String, conversationId: String): Conversation = action(accountId, conversationId, "block")

    override suspend fun unblock(accountId: String, conversationId: String): Conversation = action(accountId, conversationId, "unblock")

    override suspend fun blocks(accountId: String): List<BlockedProvider> =
        api.request(ApiRequest("GET", listOf("accounts", accountId, "blocks")), ListSerializer(BlockedProvider.serializer()))

    private suspend fun action(accountId: String, conversationId: String, name: String): Conversation =
        api.request(ApiRequest("POST", base(accountId) + conversationId + name), Conversation.serializer())
}
