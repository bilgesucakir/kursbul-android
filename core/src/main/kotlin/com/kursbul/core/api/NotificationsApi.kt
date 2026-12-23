package com.kursbul.core.api

import com.kursbul.core.model.AppNotification
import com.kursbul.core.model.UnreadCount
import com.kursbul.core.model.Page

/** The inbox (web `notificationApi`, API doc 20): one page at a time, all or unread only; one read, or all read. */
public interface Notifications {
    public suspend fun list(accountId: String, unreadOnly: Boolean, page: Int, size: Int = SearchApi.PAGE_SIZE): Page<AppNotification>

    /** `GET .../notifications/unread-count`: the number on the bell. */
    public suspend fun unreadCount(accountId: String): Int

    public suspend fun markRead(accountId: String, id: String)

    public suspend fun markAllRead(accountId: String)
}

public class NotificationsApi(private val api: ApiClient) : Notifications {
    override suspend fun list(accountId: String, unreadOnly: Boolean, page: Int, size: Int): Page<AppNotification> =
        api.get(
            listOf("accounts", accountId, "notifications"),
            listOf("unreadOnly" to unreadOnly.toString(), "page" to page.toString(), "size" to size.toString()),
        )

    override suspend fun unreadCount(accountId: String): Int =
        api.get<UnreadCount>(listOf("accounts", accountId, "notifications", "unread-count")).unread.coerceAtLeast(0)

    override suspend fun markRead(accountId: String, id: String) {
        api.postEmpty(listOf("accounts", accountId, "notifications", id, "read"))
    }

    override suspend fun markAllRead(accountId: String) {
        api.postEmpty(listOf("accounts", accountId, "notifications", "read-all"))
    }
}
