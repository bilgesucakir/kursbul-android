package com.kursbul.app.push

import android.content.Intent
import com.kursbul.core.model.AppNotification
import com.kursbul.core.notifications.PushData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A tapped push: the notification it stands for and the side it was written for. */
data class PushTap(val notification: AppNotification, val manager: Boolean)

/** The push the person tapped, until the signed-in shell opens its page (as a tap on the Bildirimler row would). */
class PushTaps {
    private val _tap = MutableStateFlow<PushTap?>(null)
    val tap: StateFlow<PushTap?> = _tap.asStateFlow()

    /** Reads the push data from the extras of the intent that opened the app (system notification or our own). */
    fun offer(intent: Intent?) {
        val extras = intent?.extras ?: return
        val data = extras.keySet().associateWith { key -> extras.getString(key) }
        val n = PushData.toNotification(data) ?: return
        _tap.value = PushTap(n, PushData.isManager(data))
        // Taken once: the same intent comes back after a rotation or when the activity is made again.
        intent.removeExtra("notificationId")
    }

    fun take(): PushTap? = _tap.value.also { _tap.value = null }
}
