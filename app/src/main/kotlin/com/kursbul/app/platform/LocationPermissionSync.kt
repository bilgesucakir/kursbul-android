package com.kursbul.app.platform

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kursbul.core.api.AccountApi
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.AppPermissionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.locationDataStore: DataStore<Preferences> by preferencesDataStore(name = "kursbul_location")

/**
 * The location permission and the API's record of it (API doc 17, "App permissions"; owner 2026-12-23). Per account on this phone it keeps
 * whether the app already asked once after sign-in, and the answer last sent to the API, so an answer is sent only when it changed (also
 * when the person changed it in the phone settings). Nothing else is stored: never a position.
 */
class LocationPermissionSync(context: Context, private val accounts: AccountApi, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val store = app.locationDataStore
    private val mutex = Mutex()

    private fun askedKey(accountId: String) = booleanPreferencesKey("asked_$accountId")

    private fun sentKey(accountId: String) = stringPreferencesKey("sent_$accountId")

    /** True when this account was not asked on this phone yet and the permission is not given. */
    suspend fun shouldAsk(accountId: String): Boolean =
        !DeviceLocation.hasPermission(app) && store.data.first()[askedKey(accountId)] != true

    suspend fun markAsked(accountId: String) {
        store.edit { it[askedKey(accountId)] = true }
    }

    /** Sends the phone's answer now when it differs from the last one sent. A failed send is tried again on the next check. */
    fun sync(accountId: String) {
        scope.launch {
            mutex.withLock {
                val now = if (DeviceLocation.hasPermission(app)) AppPermissionStatus.GRANTED else AppPermissionStatus.DENIED
                // Never asked and never given: there is no answer to record yet.
                val prefs = store.data.first()
                if (now == AppPermissionStatus.DENIED && prefs[askedKey(accountId)] != true && prefs[sentKey(accountId)] == null) return@withLock
                if (prefs[sentKey(accountId)] == now.name) return@withLock
                try {
                    accounts.reportLocationPermission(accountId, now)
                    store.edit { it[sentKey(accountId)] = now.name }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiException) {
                    // Offline or the server said no: the next resume tries again.
                }
            }
        }
    }
}

/**
 * For a signed-in USER: asks for the approximate location once, right after sign-in (also for an account that signed in before this
 * version and never gave it), and keeps the API's record in step each time the app comes to the front.
 */
@Composable
fun LocationPermissionGate(accountId: String, sync: LocationPermissionSync) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sync.sync(accountId) }
    LaunchedEffect(accountId) {
        if (sync.shouldAsk(accountId)) {
            sync.markAsked(accountId)
            launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        } else {
            sync.sync(accountId)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { sync.sync(accountId) }
}
