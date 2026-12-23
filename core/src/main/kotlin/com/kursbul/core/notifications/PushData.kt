package com.kursbul.core.notifications

import com.kursbul.core.model.AppNotification
import com.kursbul.core.model.NotificationPayload

/**
 * The data of a push (API doc 35: `notificationId`, `type`, `side` and the payload fields, all strings) as the in-app notification
 * it stands for, so a tap opens the same page as the Bildirimler row ([Inbox.target]). Null when it is not one of ours.
 */
public object PushData {
    public fun toNotification(data: Map<String, String?>): AppNotification? {
        val id = data["notificationId"]?.takeIf { it.isNotBlank() } ?: return null
        val type = data["type"]?.takeIf { it.isNotBlank() } ?: return null
        val payload = NotificationPayload(
            applicationId = data["applicationId"],
            courseId = data["courseId"],
            providerId = data["providerId"],
            announcementId = data["announcementId"],
            eventId = data["eventId"],
            conversationId = data["conversationId"],
            joinId = data["joinId"],
            kind = data["kind"],
            status = data["status"],
            courseName = data["courseName"],
            providerName = data["providerName"],
            periodStart = data["periodStart"],
            startDay = data["startDay"]?.toIntOrNull(),
            endDay = data["endDay"]?.toIntOrNull(),
            dueDay = data["dueDay"]?.toIntOrNull(),
        )
        return AppNotification(id = id, type = type, payload = payload)
    }

    /** Whether the push was written for the kurum side (the app opens the user pages only for the user side). */
    public fun isManager(data: Map<String, String?>): Boolean = data["side"] == "manager"
}
