package com.kursbul.app.push

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.kursbul.app.BuildConfig
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Devices
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private val Context.pushDataStore: DataStore<Preferences> by preferencesDataStore(name = "kursbul_push")

/**
 * This phone as a push target of the signed-in account (API doc 35), with Firebase Installation IDs (FID, firebase-messaging 25.1+).
 *
 * - Auto-init is off (manifest): FCM registers this phone only when [signedIn] calls `register()`. The FID arrives in [registered]
 *   (from the messaging service, also again with the same value) and is sent to `POST /accounts/{id}/devices` every time; the API
 *   answers the same device id for the same FID.
 * - Sign-out: `DELETE .../devices/{id}` first (it needs the session), then `unregister()`, so even a phone the API could not reach
 *   stops getting the old account's pushes (FCM then calls the FID dead and the API drops it). A session that ended by itself only
 *   unregisters. As auto-init is off, nothing registers again until someone signs in.
 * Without `google-services.json` in the build ([BuildConfig.PUSH_CONFIGURED]) none of this runs.
 */
class PushRegistration(context: Context, private val devices: Devices, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val store = app.pushDataStore
    private val mutex = Mutex()

    @Volatile
    private var account: String? = null

    private val fidKey = stringPreferencesKey("fid")
    private fun deviceKey(accountId: String) = stringPreferencesKey("device_$accountId")
    private fun askedKey(accountId: String) = booleanPreferencesKey("asked_$accountId")

    private val _askPermission = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** Account ids for which the notification permission should be asked now (after a first application or message). */
    val askPermission: SharedFlow<String> = _askPermission.asSharedFlow()

    val available: Boolean
        get() = BuildConfig.PUSH_CONFIGURED && FirebaseApp.getApps(app).isNotEmpty()

    /** Android 13+ asks; older phones allow notifications unless the person turned them off. */
    fun permitted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** A signed-in app state was reached (start or sign-in): send the FID we have, and ask FCM to (re)register. */
    fun signedIn(accountId: String) {
        account = accountId
        if (!available) return
        scope.launch {
            store.data.first()[fidKey]?.let { upload(accountId, it) }
            awaitTask(FirebaseMessaging.getInstance().register())
        }
    }

    /** From the messaging service (`onRegistered`). */
    fun registered(fid: String) {
        scope.launch {
            store.edit { it[fidKey] = fid }
            account?.let { upload(it, fid) }
        }
    }

    /** From the messaging service (`onUnregistered`). */
    fun unregistered() {
        scope.launch { store.edit { it.remove(fidKey) } }
    }

    /** Before the session ends on purpose: tells the API, then unregisters. Never fails the sign-out. */
    suspend fun signingOut(accountId: String) {
        if (!available) return
        account = null
        withTimeoutOrNull(4_000) {
            mutex.withLock {
                val deviceId = store.data.first()[deviceKey(accountId)]
                if (deviceId != null) {
                    try {
                        devices.remove(accountId, deviceId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ApiException) {
                        // Offline or already gone: unregistering below stops the pushes anyway.
                    }
                }
                store.edit { it.remove(deviceKey(accountId)) }
            }
        }
        awaitTask(FirebaseMessaging.getInstance().unregister())
    }

    /** After any sign-out (also a session that ended by itself). */
    fun signedOut() {
        val was = account
        account = null
        if (!available) return
        scope.launch {
            if (was != null) store.edit { it.remove(deviceKey(was)) }
            awaitTask(FirebaseMessaging.getInstance().unregister())
        }
    }

    /** After a first application or message: ask for the permission once per account, where it is asked at all. */
    fun offerPermission(accountId: String) {
        if (!available || permitted()) return
        scope.launch {
            if (store.data.first()[askedKey(accountId)] == true) return@launch
            store.edit { it[askedKey(accountId)] = true }
            _askPermission.tryEmit(accountId)
        }
    }

    private suspend fun upload(accountId: String, fid: String) {
        mutex.withLock {
            if (account != accountId) return
            try {
                val device = devices.register(accountId, fid)
                store.edit { it[deviceKey(accountId)] = device.id }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // Offline: the next start or the next onRegistered tries again.
            }
        }
    }

    /** A Play services task as a suspend call: its result, or null when it failed (no Google Play services, offline). */
    private suspend fun <T> awaitTask(task: Task<T>): T? = suspendCancellableCoroutine { c ->
        task.addOnCompleteListener { done -> if (c.isActive) c.resume(if (done.isSuccessful) done.result else null) }
    }
}
