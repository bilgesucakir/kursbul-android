package com.kursbul.core.model

import kotlinx.serialization.Serializable
import java.time.Instant

/** Ids and a status only, no names or texts (API doc 20); which keys are there depends on the type. The dues reminder also names its course. */
@Serializable
public data class NotificationPayload(
    val applicationId: String? = null,
    val courseId: String? = null,
    val providerId: String? = null,
    val announcementId: String? = null,
    val eventId: String? = null,
    val conversationId: String? = null,
    val joinId: String? = null,
    /** "COURSE_JOIN" for join notices; "FIRST" / "LAST" for a dues reminder. */
    val kind: String? = null,
    val status: String? = null,
    val courseName: String? = null,
    val providerName: String? = null,
    val periodStart: String? = null,
    val startDay: Int? = null,
    val endDay: Int? = null,
    val dueDay: Int? = null,
)

/** One notification of the inbox (`GET /accounts/{id}/notifications`). [type] stays a string: an unknown type shows as "Yeni bildirim". */
@Serializable
public data class AppNotification(
    val id: String,
    val type: String = "",
    val payload: NotificationPayload = NotificationPayload(),
    val read: Boolean = false,
    @Serializable(with = InstantSerializer::class) val readAt: Instant? = null,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant? = null,
)

/** `GET .../notifications/unread-count`. */
@Serializable
public data class UnreadCount(val unread: Int = 0)
