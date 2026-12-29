package com.kursbul.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.kursbul.core.search.SearchFilters
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** What "Konumumu kullan" came back with. */
sealed interface PlaceResult {
    /** An approximate position, two decimals. */
    data class Found(val lat: Double, val lng: Double) : PlaceResult

    /** The person said no to the permission. */
    data object Denied : PlaceResult

    /** Allowed, but the phone's own location switch is off. */
    data object Off : PlaceResult

    /** Allowed and on, but the phone gave no position (no signal, no source answered). */
    data object Failed : PlaceResult
}

/** How long the phone may take before "Konumunuz alınamadı". */
private const val READ_TIMEOUT_MS = 20_000L

/** With an older position at hand, a fresh one gets only this long. */
private const val SHORT_TIMEOUT_MS = 4_000L

/** A last known position younger than this is used as it is. */
private const val RECENT_MS = 5 * 60_000L

/** An older position is still good enough for a search in kilometres when no fresh one comes. */
private const val USABLE_MS = 2 * 60 * 60_000L

/** Asks every source at the same time and returns the first real answer; null when all of them came back empty or [timeoutMs] passed. */
internal suspend fun <T : Any> firstAnswer(sources: List<suspend () -> T?>, timeoutMs: Long): T? = withTimeoutOrNull(timeoutMs) {
    coroutineScope {
        val answers = Channel<T?>(sources.size)
        val jobs = sources.map { source -> launch { answers.send(source()) } }
        var found: T? = null
        var left = sources.size
        while (found == null && left > 0) {
            found = answers.receive()
            left--
        }
        jobs.forEach { it.cancel() }
        found
    }
}

/** Approximate (coarse) device position, never stored and never sent anywhere but as the rounded `lat` / `lng` of a search. */
object DeviceLocation {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun ageMs(location: Location): Long = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000

    @SuppressLint("MissingPermission")
    private fun lastKnown(manager: LocationManager): Location? = manager.allProviders.mapNotNull {
        runCatching { manager.getLastKnownLocation(it) }.getOrNull()
    }.filter { ageMs(it) < USABLE_MS }.minByOrNull(::ageMs)

    /** One reading of one source. A source this phone does not let us ask (GPS with an approximate permission before Android 12) gives null. */
    @SuppressLint("MissingPermission")
    private suspend fun read(context: Context, manager: LocationManager, provider: String): Location? = suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        val executor = ContextCompat.getMainExecutor(context)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // The default request is low-power, which never turns on GPS: on a phone with only GPS it gave nothing (owner 2026-12-23)
                val request = LocationRequest.Builder(0L)
                    .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                    .setDurationMillis(READ_TIMEOUT_MS)
                    .build()
                manager.getCurrentLocation(provider, request, signal, executor) { cont.resume(it) }
            } else {
                LocationManagerCompat.getCurrentLocation(manager, provider, signal, executor) { cont.resume(it) }
            }
        } catch (_: SecurityException) {
            cont.resume(null)
        } catch (_: IllegalArgumentException) {
            cont.resume(null)
        }
    }

    suspend fun approximate(context: Context): PlaceResult {
        if (!hasPermission(context)) return PlaceResult.Denied
        val manager = context.getSystemService(LocationManager::class.java) ?: return PlaceResult.Failed
        if (!LocationManagerCompat.isLocationEnabled(manager)) return PlaceResult.Off
        val known = lastKnown(manager)
        // A position from the last few minutes is good enough and comes at once
        val location = known?.takeIf { ageMs(it) < RECENT_MS } ?: run {
            // Every source at once: asking only the first one failed on a real phone, where it was on but gave nothing (owner 2026-12-29)
            val sources = manager.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
                .map { provider -> suspend { read(context, manager, provider) } }
            firstAnswer(sources, if (known != null) SHORT_TIMEOUT_MS else READ_TIMEOUT_MS) ?: known
        }
        return location?.let { PlaceResult.Found(SearchFilters.roundCoord(it.latitude), SearchFilters.roundCoord(it.longitude)) } ?: PlaceResult.Failed
    }
}

/** "Konumumu kullan" on a page: [ask] starts it, [locating] is true while the phone looks for the position. */
class LocationRequester internal constructor(val locating: Boolean, val ask: () -> Unit)

/**
 * For "Konumumu kullan": [LocationRequester.ask] asks for the approximate-location permission right then (if not yet allowed), reads the
 * position and hands the result to [onResult]. Without the permission nothing else in the app changes.
 */
@Composable
fun rememberLocationRequest(onResult: (PlaceResult) -> Unit): LocationRequester {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest = rememberUpdatedState(onResult)
    var locating by remember { mutableStateOf(false) }
    fun read() {
        if (locating) return
        locating = true
        scope.launch {
            val result = try {
                DeviceLocation.approximate(context)
            } finally {
                locating = false
            }
            latest.value(result)
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) read() else latest.value(PlaceResult.Denied)
    }
    return LocationRequester(locating) {
        if (DeviceLocation.hasPermission(context)) read() else launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
}
