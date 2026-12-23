package com.kursbul.app.feature.notifications

import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Notifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The number on the bell (web `useUnreadNotifications`): one store for the app, in memory only. The shell reads it when the account signs in,
 * on every page change and every 60 seconds while the app is in front; sign-out clears it. The Bildirimler page changes it after marking.
 */
class UnreadNotifications(private val api: Notifications) {
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()
    private var token = 0

    /** Reads the number for [accountId]. Several at once: the last one wins. A failed read keeps the old number. */
    suspend fun refresh(accountId: String) {
        val mine = ++token
        try {
            val n = api.unreadCount(accountId)
            if (mine == token) _count.value = n
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            // the bell keeps its last number
        }
    }

    fun set(n: Int) {
        token++
        _count.value = n.coerceAtLeast(0)
    }

    /** One row was read on the page: one less, until the next read from the API. */
    fun decrement() {
        _count.value = (_count.value - 1).coerceAtLeast(0)
    }

    fun reset() = set(0)

    companion object {
        const val POLL_MS: Long = 60_000
    }
}
