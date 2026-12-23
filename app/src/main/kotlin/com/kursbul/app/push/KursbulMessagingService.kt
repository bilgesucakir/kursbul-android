package com.kursbul.app.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.kursbul.app.KursbulApp
import com.kursbul.app.MainActivity

/**
 * FCM's entry point (API doc 35). While the app is in the background Android shows the push itself (title, body, channel from the
 * API) and a tap opens [MainActivity] with the data as extras. While the app is in front FCM hands the message here instead: then
 * nothing is shown (the person is already in the app, owner 2026-12-23) and only the bell number is brought up to date.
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
        (application as KursbulApp).container.pushInFront()
    }
}
