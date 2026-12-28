package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kursbul.app.R
import com.kursbul.app.platform.openDirections
import com.kursbul.app.ui.map.MapController
import com.kursbul.app.ui.map.MapLibreView
import com.kursbul.app.ui.map.rememberMapController
import com.kursbul.app.ui.map.MapMarkers
import com.kursbul.app.ui.theme.KursbulColors
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.GeoPoint
import com.kursbul.core.search.MapArea
import com.kursbul.core.model.PublicTransitStop
import com.kursbul.core.model.TransitMode
import com.kursbul.core.model.Wheelchair
import kotlin.math.abs
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val VENUE_SOURCE = "kb-venues"
private const val VENUE_SYMBOL = "kb-venues-symbol"
private const val VENUE_ZOOM = 15.0

/** The touch box of a pin: a little more than the drawn marker. */
private const val PIN_HALF_WIDTH_DP = 24f
private const val PIN_HEIGHT_DP = 52f
private const val PIN_BELOW_DP = 8f

/** A place with an exact point; [name] is what the map app shows at it. */
data class VenuePlace(val point: GeoPoint, val name: String)

/**
 * The map of one venue or of a kurum's venues on a public page (the web `VenueMap`): the same OpenFreeMap basemap and MapLibre's own default marker, nothing else.
 * Only exact points are given: a venue that shows only its district has none and is never drawn.
 * The small map does not take gestures (the page scrolls over it); a tap opens the same map big, where it can be moved and zoomed.
 * A tap on a pin, on either map, opens the place in Google Maps with its name and the way there (owner 2026-12-28); each address has the same as a "Yol tarifi" button.
 */
@Composable
fun VenueMap(places: List<VenuePlace>, description: String, modifier: Modifier = Modifier) {
    if (places.isEmpty()) return
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val small = rememberMapController()
    val big = rememberMapController()
    val enlarge = stringResource(R.string.map_enlarge)
    val go = { p: VenuePlace -> openDirections(context, p.point, p.name) }
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth().height(200.dp).clip(KursbulShapes.card).background(KursbulTheme.colors.sunk)) {
        VenueMapBody(small, places, description = description, interactive = false, modifier = Modifier.fillMaxSize())
        // The map takes no touch of its own here; this layer turns a tap into the way there (on a pin) or "open the big map".
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(places) {
                    detectTapGestures { at -> small.placeAt(places, at.x, at.y, density)?.let(go) ?: run { open = true } }
                }
                .semantics {
                    role = Role.Button
                    onClick(label = enlarge) {
                        open = true
                        true
                    }
                },
        )
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(modifier = Modifier.fillMaxSize().background(KursbulTheme.colors.sunk)) {
                VenueMapBody(big, places, description = description, interactive = true, modifier = Modifier.fillMaxSize(), onPlace = go)
                IconButton(
                    onClick = { open = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(KursbulSpacing.s3)
                        .size(KursbulSpacing.target)
                        .clip(KursbulShapes.pill)
                        .background(KursbulTheme.colors.surface),
                ) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.map_close), tint = KursbulTheme.colors.ink)
                }
            }
        }
    }
}

/** The pin under a touch at [x], [y] (pixels of the map view): its point is the pin's foot, the pin stands above it. */
private fun MapController.placeAt(places: List<VenuePlace>, x: Float, y: Float, density: Float): VenuePlace? {
    val projection = map?.projection ?: return null
    return places.firstOrNull { p ->
        val foot = projection.toScreenLocation(LatLng(p.point.lat, p.point.lng))
        abs(x - foot.x) <= PIN_HALF_WIDTH_DP * density && y - foot.y in -PIN_HEIGHT_DP * density..PIN_BELOW_DP * density
    }
}

@Composable
private fun VenueMapBody(controller: MapController, places: List<VenuePlace>, description: String, interactive: Boolean, modifier: Modifier, onPlace: ((VenuePlace) -> Unit)? = null) {
    val colors = KursbulTheme.colors
    val points = remember(places) { places.map { it.point } }
    val density = LocalDensity.current.density
    val first = points.first()
    val box = MapArea.pointsBounds(points)
    val pad = (40 * density).toInt()
    if (controller.failed) return
    MapLibreView(
        controller = controller,
        description = description,
        dark = colors.isDark,
        startLat = first.lat,
        startLng = first.lng,
        startZoom = VENUE_ZOOM,
        modifier = modifier,
        interactive = interactive,
        onStyle = { style -> installVenueLayers(style) },
        onTap = onPlace?.let { go ->
            { at: LatLng ->
                val touch = controller.map?.projection?.toScreenLocation(at)
                val place = touch?.let { controller.placeAt(places, it.x, it.y, density) }
                place?.let(go)
                place != null
            }
        },
    )
    LaunchedEffect(points, controller.styleVersion, colors) {
        drawVenues(controller, points, colors, density)
        if (box != null && points.size > 1) controller.fit(box, VENUE_ZOOM, animate = false, padding = intArrayOf(pad, pad, pad, pad))
    }
}

private fun installVenueLayers(style: Style) {
    if (style.getSource(VENUE_SOURCE) != null) return
    style.addSource(GeoJsonSource(VENUE_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(
        SymbolLayer(VENUE_SYMBOL, VENUE_SOURCE).withProperties(
            PropertyFactory.iconImage(MapMarkers.VENUE_NAME),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )
}

private fun drawVenues(controller: MapController, points: List<GeoPoint>, colors: KursbulColors, density: Float) {
    val style = controller.style ?: return
    val source = style.getSourceAs<GeoJsonSource>(VENUE_SOURCE) ?: return
    MapMarkers.ensure(style, MapMarkers.VENUE_NAME) { MapMarkers.venue(colors, density) }
    source.setGeoJson(FeatureCollection.fromFeatures(points.map { Feature.fromGeometry(Point.fromLngLat(it.lng, it.lat)) }))
}

/** "Yol tarifi" under an address (web `.way`). */
@Composable
fun DirectionsButton(place: VenuePlace) {
    val context = LocalContext.current
    val ink = KursbulTheme.colors.primaryText
    // No space of its own at the left, so it stands in line with the address above it
    Row(
        modifier = Modifier
            .heightIn(min = KursbulSpacing.target)
            .clip(KursbulShapes.pill)
            .clickable(role = Role.Button) { openDirections(context, place.point, place.name) }
            .padding(end = KursbulSpacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Icon(painterResource(R.drawable.ic_external), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(text = stringResource(R.string.map_directions), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = ink)
    }
}

/** The nearby stops of a course (the web "Yakındaki toplu taşıma"): the mode, the name, the distance and the lines, closest first. */
@Composable
fun TransitStops(stops: List<PublicTransitStop>) {
    if (stops.isEmpty()) return
    val colors = KursbulTheme.colors
    Text(
        text = stringResource(R.string.course_transit),
        style = MaterialTheme.typography.titleSmall,
        color = colors.ink,
        modifier = Modifier.padding(top = KursbulSpacing.s2),
    )
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        for (stop in stops.sortedWith(compareBy({ it.distanceM ?: Int.MAX_VALUE }, { it.stopName }))) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(TransitTexts.mode(stop.mode)),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.primaryText,
                        modifier = Modifier.background(colors.primarySoft, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = 2.dp),
                    )
                    Text(text = stop.stopName, style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f, fill = false))
                    stop.distanceM?.let { Text(text = stringResource(R.string.course_transit_distance, it), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
                }
                if (stop.lineRefs.isNotEmpty()) {
                    Text(text = stringResource(R.string.course_transit_lines, stop.lineRefs.joinToString(", ")), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
                TransitTexts.wheelchair(stop.wheelchair)?.let { Text(text = stringResource(it), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
            }
        }
    }
}

/** The words of the transit modes and the wheelchair answer. */
object TransitTexts {
    fun mode(mode: TransitMode): Int = when (mode) {
        TransitMode.METRO -> R.string.transit_metro
        TransitMode.BUS -> R.string.transit_bus
        TransitMode.TRAM -> R.string.transit_tram
        TransitMode.FERRY -> R.string.transit_ferry
        TransitMode.TRAIN -> R.string.transit_train
        TransitMode.OTHER, TransitMode.UNKNOWN -> R.string.transit_other
    }

    /** Null when nothing is known (the web shows nothing then). */
    fun wheelchair(w: Wheelchair): Int? = when (w) {
        Wheelchair.YES -> R.string.course_transit_wheelchair_yes
        Wheelchair.NO -> R.string.course_transit_wheelchair_no
        Wheelchair.UNKNOWN -> null
    }
}

/** The venue's address line, unless it only repeats the label (the same words in another case): the name is shown once. */
fun com.kursbul.core.model.ExactVenue.addressOrNull(): String? {
    val address = addressLine?.takeIf { it.isNotBlank() } ?: return null
    val turkish = java.util.Locale.forLanguageTag("tr")
    return if (label != null && label!!.trim().lowercase(turkish) == address.trim().lowercase(turkish)) null else address
}
