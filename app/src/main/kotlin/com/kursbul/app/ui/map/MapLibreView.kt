package com.kursbul.app.ui.map

import com.kursbul.core.panel.MapPoi
import com.kursbul.core.panel.NearbyStop
import com.kursbul.core.panel.NearbyStops
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Point
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kursbul.core.search.MapBounds
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * The basemap: the public OpenFreeMap instance (https://openfreemap.org), a ready-made MapLibre style, no API key. The light style is the one the
 * web uses (`mapStyle.ts`). The web turns it dark with a CSS filter; a phone cannot, so the dark theme takes OpenFreeMap's own dark style.
 * The attribution button (OpenStreetMap, OpenFreeMap, MapLibre) stays on, as the map licences ask.
 */
object MapStyles {
    const val LIGHT = "https://tiles.openfreemap.org/styles/positron"
    const val DARK = "https://tiles.openfreemap.org/styles/dark"

    fun forTheme(dark: Boolean): String = if (dark) DARK else LIGHT
}

/** What a screen needs from a running map: the map itself and its style, once they are ready. [styleVersion] changes with every (re)loaded style. */
@Stable
class MapController {
    var map: MapLibreMap? = null
        internal set
    var style: Style? = null
        internal set
    var styleVersion by mutableIntStateOf(0)
        internal set

    /** The map's style could not be loaded (no network, the tile server is down). */
    var failed by mutableStateOf(false)
        internal set

    /** The visible area now. */
    fun visibleBounds(): MapBounds? = map?.projection?.visibleRegion?.latLngBounds?.let {
        MapBounds(it.latitudeSouth, it.longitudeWest, it.latitudeNorth, it.longitudeEast)
    }

    /** Fits [b] (not zoomed in past [maxZoom]); [animate] false jumps. */
    fun fit(b: MapBounds, maxZoom: Double, animate: Boolean = true, padding: IntArray = defaultPadding()) {
        val m = map ?: return
        val box = LatLngBounds.Builder().include(LatLng(b.minLat, b.minLng)).include(LatLng(b.maxLat, b.maxLng)).build()
        val camera = m.getCameraForLatLngBounds(box, padding) ?: return
        val target = CameraPosition.Builder(camera).zoom(minOf(camera.zoom, maxZoom)).build()
        if (animate) m.easeCamera(CameraUpdateFactory.newCameraPosition(target), 600) else m.moveCamera(CameraUpdateFactory.newCameraPosition(target))
    }

    /** Padding in pixels for [fit]. */
    private fun defaultPadding(): IntArray = FIT_PADDING_DP.map { (it * density).toInt() }.toIntArray()

    /** Screen density, set when the map comes up. */
    internal var density: Float = 1f

    fun flyTo(lat: Double, lng: Double, zoom: Double) {
        map?.easeCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), zoom), 600)
    }

    fun jumpTo(lat: Double, lng: Double, zoom: Double) {
        map?.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), zoom))
    }

    internal var view: MapView? = null

    /**
     * The stops around a point, read from the tiles the map loads (no request of our own). The camera goes over the area for a moment and
     * comes back. Null when the map is not available.
     */
    suspend fun stopsAround(lat: Double, lng: Double): List<NearbyStop>? {
        val before = map?.cameraPosition ?: return null
        val found = mutableListOf<MapPoi>()
        try {
            for ((a, b) in NearbyStops.viewpoints(lat, lng)) {
                found += poisAt(a, b) ?: return null
            }
        } finally {
            map?.moveCamera(CameraUpdateFactory.newCameraPosition(before))
        }
        return NearbyStops.find(found, lat, lng)
    }

    private suspend fun poisAt(lat: Double, lng: Double): List<MapPoi>? {
        val v = view ?: return null
        val settled = withTimeoutOrNull(TILES_TIMEOUT_MS) {
            suspendCancellableCoroutine { go ->
                val idle = object : MapView.OnDidBecomeIdleListener {
                    override fun onDidBecomeIdle() {
                        v.removeOnDidBecomeIdleListener(this)
                        if (go.isActive) go.resume(Unit)
                    }
                }
                v.addOnDidBecomeIdleListener(idle)
                go.invokeOnCancellation { v.removeOnDidBecomeIdleListener(idle) }
                jumpTo(lat, lng, NearbyStops.TILE_ZOOM.toDouble())
                map?.triggerRepaint()
            }
        }
        val source = style?.getSourceAs<VectorSource>("openmaptiles")
        if (settled == null || source == null) return null
        return source.querySourceFeatures(arrayOf("poi"), null).mapNotNull { f ->
            val at = f.geometry() as? Point ?: return@mapNotNull null
            fun text(k: String) = if (f.hasNonNullValueForProperty(k)) f.getProperty(k).asString.trim() else ""
            MapPoi(text("name:tr").ifEmpty { text("name") }.ifEmpty { text("name:latin") }, text("class"), text("subclass"), at.latitude(), at.longitude())
        }
    }

    companion object {
        private const val TILES_TIMEOUT_MS = 8_000L

        /** left, top, right, bottom in dp: room on top for the status chip (about 68 dp) and the 65 dp pin that stands above its point and the attribution button below. */
        val FIT_PADDING_DP = intArrayOf(48, 150, 48, 64)
    }
}

@Composable
fun rememberMapController(): MapController = remember { MapController() }

/** `#RRGGBB` of a theme colour, for the map's style expressions (the map reads colours as text). */
fun Color.toMapColor(): String = String.format("#%06X", toArgb() and 0xFFFFFF)

/**
 * A MapLibre map in Compose: a small `AndroidView` wrapper (no third-party library). The `MapView` follows the lifecycle of the screen (start, stop,
 * destroy through a [LifecycleEventObserver]) and is released when the composable leaves. [onStyle] runs every time a style finished loading
 * (also after a theme change swaps the style), so sources and layers are added there. [onIdle] reports the visible area after the camera
 * stops. [interactive] false turns every gesture and button off (a page map inside a scrolling page). [description] is read by screen readers
 * for the whole map.
 */
@Composable
fun MapLibreView(
    controller: MapController,
    description: String,
    dark: Boolean,
    startLat: Double,
    startLng: Double,
    startZoom: Double,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onStyle: (Style) -> Unit = {},
    onIdle: ((MapBounds, Double) -> Unit)? = null,
    onTap: ((LatLng) -> Boolean)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val styleUrl = MapStyles.forTheme(dark)
    val latestOnStyle by rememberUpdatedState(onStyle)
    val latestOnIdle by rememberUpdatedState(onIdle)
    val latestOnTap by rememberUpdatedState(onTap)
    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { it.onCreate(null) }
    }

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        // The composable may enter when the screen is already started or resumed: catch up.
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            val now = lifecycle.currentState
            if (now.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (now.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
            controller.map = null
            controller.view = null
            controller.style = null
        }
    }

    // The map comes up once; a theme change only swaps the style.
    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            controller.map = map
            controller.view = mapView
            controller.density = density
            map.cameraPosition = CameraPosition.Builder().target(LatLng(startLat, startLng)).zoom(startZoom).build()
            val ui = map.uiSettings
            ui.isRotateGesturesEnabled = false
            ui.isTiltGesturesEnabled = false
            ui.isCompassEnabled = false
            if (!interactive) {
                ui.setAllGesturesEnabled(false)
                // The big MapLibre mark is dropped on the small map; the (i) attribution button stays, as the licences ask.
                ui.isLogoEnabled = false
            }
            // The attribution button sits in the bottom-right corner with room around it (MapLibre's usual place is bottom-left, next to the logo).
            val margin = (8 * density).toInt()
            ui.attributionGravity = android.view.Gravity.BOTTOM or android.view.Gravity.END
            ui.setAttributionMargins(margin, margin, margin, margin)
            if (interactive) {
                ui.logoGravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
                ui.setLogoMargins(margin, margin, margin, margin)
            }
            map.addOnCameraIdleListener {
                latestOnIdle?.let { cb -> controller.visibleBounds()?.let { b -> cb(b, map.cameraPosition.zoom) } }
            }
            map.addOnMapClickListener { point -> latestOnTap?.invoke(point) ?: false }
        }
        mapView.addOnDidFailLoadingMapListener { if (controller.style == null) controller.failed = true }
    }
    LaunchedEffect(mapView, styleUrl) {
        mapView.getMapAsync { map ->
            controller.style = null
            map.setStyle(styleUrl) { style ->
                controller.style = style
                controller.failed = false
                controller.styleVersion += 1
                latestOnStyle(style)
                latestOnIdle?.let { cb -> controller.visibleBounds()?.let { b -> cb(b, map.cameraPosition.zoom) } }
            }
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    )
}
