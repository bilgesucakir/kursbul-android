package com.kursbul.app.platform

import kotlinx.coroutines.withTimeoutOrNull
import android.os.SystemClock
import android.location.LocationRequest
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.kursbul.core.search.SearchFilters
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** What "Konumumu kullan" came back with. */
sealed interface PlaceResult {
    /** An approximate position, two decimals. */
    data class Found(val lat: Double, val lng: Double) : PlaceResult

    /** The person said no to the permission. */
    data object Denied : PlaceResult

    /** Allowed, but the phone gave no position (location off, no signal). */
    data object Failed : PlaceResult
}

/** How long one reading may take before "Konumunuz alınamadı". */
private const val READ_TIMEOUT_MS = 15_000L

/** A last known position younger than this is used as it is. */
private const val RECENT_MS = 5 * 60_000L

/** Approximate (coarse) device position, never stored and never sent anywhere but as the rounded `lat` / `lng` of a search. */
object DeviceLocation {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun recent(manager: LocationManager, providers: List<String>): Location? = providers.distinct().mapNotNull {
        runCatching { manager.getLastKnownLocation(it) }.getOrNull()
    }.filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < RECENT_MS * 1_000_000 }.maxByOrNull { it.elapsedRealtimeNanos }

    @SuppressLint("MissingPermission")
    suspend fun approximate(context: Context): PlaceResult {
        if (!hasPermission(context)) return PlaceResult.Denied
        val manager = context.getSystemService(LocationManager::class.java) ?: return PlaceResult.Failed
        // Fused first (Android 12+: Wi-Fi, cell and GPS together, coarsened for an approximate permission), then network, then passive.
        // The emulator has no network location, only fused and GPS: its mock position (adb emu geo fix) comes through fused.
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val provider = candidates.firstOrNull {
            runCatching { manager.isProviderEnabled(it) }.getOrDefault(false)
        } ?: return PlaceResult.Failed
        val location: Location? = try {
            // A position from the last few minutes is good enough and comes at once
            recent(manager, candidates + LocationManager.GPS_PROVIDER) ?: when {
                // One proper reading, at most 15 s. The default request is low-power, which never turns on GPS: on a phone with only GPS
                // (and on the emulator) it gave nothing and the button seemed dead (owner 2026-12-23).
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> withTimeoutOrNull(READ_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        val request = LocationRequest.Builder(0L)
                            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                            .setDurationMillis(READ_TIMEOUT_MS)
                            .build()
                        manager.getCurrentLocation(provider, request, signal, ContextCompat.getMainExecutor(context)) { cont.resume(it) }
                    }
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> withTimeoutOrNull(READ_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { cont.resume(it) }
                    }
                }
                else -> manager.getLastKnownLocation(provider)
            }
        } catch (e: SecurityException) {
            return PlaceResult.Denied
        }
        return location?.let { PlaceResult.Found(SearchFilters.roundCoord(it.latitude), SearchFilters.roundCoord(it.longitude)) } ?: PlaceResult.Failed
    }
}

/**
 * Returns a function to call when the person taps "Konumumu kullan": it asks for the approximate-location permission right then (if not yet
 * allowed), reads the position and hands the result to [onResult]. Without the permission nothing else in the app changes.
 */
@Composable
fun rememberLocationRequest(onResult: (PlaceResult) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { latest.value(DeviceLocation.approximate(context)) } else latest.value(PlaceResult.Denied)
    }
    return {
        if (DeviceLocation.hasPermission(context)) {
            scope.launch { latest.value(DeviceLocation.approximate(context)) }
        } else {
            launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }
}
