package com.kursbul.app.push

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.kursbul.app.KursbulApp
import com.kursbul.app.MainActivity
import com.kursbul.app.R

/**
 * FCM's entry point (API doc 35). While the app is in the background Android shows the push itself (title, body, channel from the
 * API) and a tap opens [MainActivity] with the data as extras. While the app is in front FCM hands the message here instead, and
 * it is shown the same way, so a push never goes unseen.
 */
// Lint still asks for onNewToken (registration tokens); with Firebase Installation IDs onRegistered replaces it (FCM migration guide).
@android.annotation.SuppressLint("MissingFirebaseInstanceTokenRefresh")
class KursbulMessagingService : FirebaseMessagingService() {
    companion object {
        /** The click_action of every push (API doc 35); MainActivity has an intent filter for it. */
        const val OPEN_ACTION = "com.kursbul.app.OPEN_NOTIFICATION"
    }


    /** The Firebase Installation ID of this phone (also again with the same value during routine syncs: always sent, API doc 35). */
    override fun onRegistered(installationId: String) {
        (application as KursbulApp).container.push.registered(installationId)
    }

    override fun onUnregistered(installationId: String) {
        (application as KursbulApp).container.push.unregistered()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val n = message.notification ?: return
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        val open = Intent(OPEN_ACTION).setClass(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            message.data.forEach { (k, v) -> putExtra(k, v) }
        }
        val id = message.data["notificationId"]?.hashCode() ?: System.currentTimeMillis().toInt()
        val pending = PendingIntent.getActivity(this, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, PushChannels.known(n.channelId))
            .setSmallIcon(R.drawable.ic_tab_bell)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            manager.notify(n.tag, id, notification)
        } catch (e: SecurityException) {
            // The permission was taken back meanwhile: nothing to show.
        }
    }
}
