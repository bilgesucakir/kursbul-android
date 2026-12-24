package com.kursbul.core.model

import com.kursbul.core.api.UnknownFallbackEnumSerializer
import kotlinx.serialization.Serializable
import java.time.Instant

// Chat, user side (API doc 21). Every enum decodes an unknown value to UNKNOWN. A message body is a person's text: the classes that hold one
// print without it, so a log line can never leak it.

/** Who wrote a message or caused a step. */
@Serializable(with = ChatSideSerializer::class)
public enum class ChatSide { USER, PROVIDER, UNKNOWN }

internal object ChatSideSerializer :
    UnknownFallbackEnumSerializer<ChatSide>("ChatSide", ChatSide.entries.toTypedArray(), ChatSide.UNKNOWN)

/** A text message, or a quiet line about an application step (`APPLICATION_EVENT`). A missing kind is a text. */
@Serializable(with = MessageKindSerializer::class)
public enum class MessageKind { TEXT, APPLICATION_EVENT, UNKNOWN }

internal object MessageKindSerializer :
    UnknownFallbackEnumSerializer<MessageKind>("MessageKind", MessageKind.entries.toTypedArray(), MessageKind.UNKNOWN)

/** The newest text of a thread: the first 100 characters, who wrote it and when. */
@Serializable
public data class LastMessage(
    val preview: String = "",
    val side: ChatSide = ChatSide.UNKNOWN,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
) {
    override fun toString(): String = "LastMessage(side=$side)"
}

/** Set on a thread when its newest item is an application step line. */
@Serializable
public data class LastEvent(
    val status: ApplicationStatus = ApplicationStatus.UNKNOWN,
    val courseName: String? = null,
)

/** The user's view of a thread: the other side is the kurum, by name only. `canSend` is false while either side blocked or the kurum is switched off. */
@Serializable
public data class Conversation(
    val id: String,
    val providerId: String = "",
    val providerName: String = "",
    val providerLogo: ImageRef? = null,
    val courseId: String? = null,
    val courseName: String? = null,
    val startedBy: ChatSide = ChatSide.UNKNOWN,
    @Serializable(with = InstantSerializer::class) val lastMessageAt: Instant? = null,
    val lastMessage: LastMessage? = null,
    val lastEvent: LastEvent? = null,
    val unreadCount: Int = 0,
    /** Only whether this side blocked; who blocked is never said. */
    val blockedByMe: Boolean = false,
    val canSend: Boolean = true,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    /** The kurum's view only: the account holder's first and last name, nothing else. */
    val userFirstName: String = "",
    val userLastName: String = "",
) {
    /** The account holder's name, for the kurum's view. */
    val userName: String get() = listOf(userFirstName, userLastName).filter { it.isNotBlank() }.joinToString(" ")

    override fun toString(): String = "Conversation(id=$id)"
}

/** A step of an application, shown as a quiet line in the thread. Never the tryout notes or any answer of the form. */
@Serializable
public data class ApplicationEvent(
    val applicationId: String? = null,
    val status: ApplicationStatus = ApplicationStatus.UNKNOWN,
    val courseId: String? = null,
    val courseName: String? = null,
    @Serializable(with = InstantSerializer::class) val tryoutAt: Instant? = null,
    val tryoutPlace: String? = null,
)

/** One item of a thread. [own] is true when the viewer's side wrote it; [body] is null on a step line. */
@Serializable
public data class ChatMessage(
    val id: String,
    val kind: MessageKind = MessageKind.TEXT,
    val side: ChatSide = ChatSide.UNKNOWN,
    val own: Boolean = false,
    val senderName: String? = null,
    val body: String? = null,
    val courseId: String? = null,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
    val event: ApplicationEvent? = null,
) {
    /** A step line (not a text): it has an event. */
    val isStep: Boolean get() = kind == MessageKind.APPLICATION_EVENT && event != null

    override fun toString(): String = "ChatMessage(id=$id, own=$own)"
}

/** Always oldest first inside a page. [hasMore]: further messages exist in the direction that was asked. */
@Serializable
public data class MessagePage(val items: List<ChatMessage> = emptyList(), val hasMore: Boolean = false)

/** A kurum this account blocked in chat; unblock goes through the thread ([conversationId]). */
@Serializable
public data class BlockedProvider(
    val providerId: String = "",
    val providerName: String = "",
    val conversationId: String = "",
    @Serializable(with = InstantSerializer::class) val blockedAt: Instant? = null,
)
