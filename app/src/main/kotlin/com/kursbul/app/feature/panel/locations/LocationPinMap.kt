package com.kursbul.app.feature.panel.locations

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kursbul.app.R
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.map.MapController
import com.kursbul.app.ui.map.MapLibreView
import com.kursbul.app.ui.map.MapMarkers
import com.kursbul.app.ui.map.rememberMapController
import com.kursbul.app.ui.theme.KursbulColors
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.util.Locale

private const val PIN_SOURCE = "kb-pin"
private const val PIN_SYMBOL = "kb-pin-symbol"
private const val PIN_ZOOM = 16.0
private const val DISTRICT_ZOOM = 13.0
private const val TURKEY_ZOOM = 5.0
private const val TURKEY_LAT = 39.0
private const val TURKEY_LNG = 35.0

/**
 * The pin of a location (web MapPicker). The small map in the form takes no gestures (the page scrolls over it); a tap opens the map
 * big ([controller] is the small map, which also finds the stops around the pin), where a tap on the map puts the pin. Without a pin the map starts at the district centre, else the middle of Turkey.
 */
@Composable
fun LocationPinMap(lat: Double?, lng: Double?, centre: Pair<Double, Double>?, controller: MapController, onPin: (Double?, Double?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = KursbulTheme.colors
    Box(Modifier.fillMaxWidth().height(180.dp).clip(KursbulShapes.card).background(colors.sunk)) {
        PinMapBody(lat, lng, centre, interactive = false, onTap = null, modifier = Modifier.fillMaxSize(), controller = controller)
        Box(Modifier.matchParentSize().clickable(onClickLabel = stringResource(R.string.ploc_map_open), role = Role.Button) { open = true })
    }
    Text(
        if (lat != null && lng != null) String.format(Locale.ROOT, "%.5f, %.5f", lat, lng) else stringResource(R.string.ploc_no_pin_yet),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.muted,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        QuietButton(text = stringResource(if (lat == null) R.string.ploc_pin_place else R.string.ploc_pin_move), onClick = { open = true })
        if (lat != null) QuietButton(text = stringResource(R.string.ploc_pin_remove), onClick = { onPin(null, null) }, icon = R.drawable.ic_x_circle, danger = true)
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(colors.bg)) {
                Text(
                    stringResource(R.string.ploc_map_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.ink,
                    modifier = Modifier.statusBarsPadding().padding(KursbulSpacing.s4),
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    PinMapBody(lat, lng, centre, interactive = true, onTap = { la, ln -> onPin(la, ln) }, modifier = Modifier.fillMaxSize())
                }
                PrimaryButton(
                    text = stringResource(R.string.ploc_map_done),
                    onClick = { open = false },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(KursbulSpacing.s4),
                )
            }
        }
    }
}

@Composable
private fun PinMapBody(lat: Double?, lng: Double?, centre: Pair<Double, Double>?, interactive: Boolean, onTap: ((Double, Double) -> Unit)?, modifier: Modifier, controller: MapController = rememberMapController()) {
    val colors = KursbulTheme.colors
    val density = LocalDensity.current.density
    if (controller.failed) {
        Text(stringResource(R.string.ploc_map_failed), style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(KursbulSpacing.s4))
        return
    }
    val (startLat, startLng, zoom) = when {
        lat != null && lng != null -> Triple(lat, lng, PIN_ZOOM)
        centre != null -> Triple(centre.first, centre.second, DISTRICT_ZOOM)
        else -> Triple(TURKEY_LAT, TURKEY_LNG, TURKEY_ZOOM)
    }
    MapLibreView(
        controller = controller,
        description = stringResource(R.string.ploc_map_label),
        dark = colors.isDark,
        startLat = startLat,
        startLng = startLng,
        startZoom = zoom,
        modifier = modifier,
        interactive = interactive,
        onStyle = ::installPinLayer,
        onTap = onTap?.let { tap -> { p -> tap(p.latitude, p.longitude); true } },
    )
    LaunchedEffect(lat, lng, controller.styleVersion, colors) {
        drawPin(controller, lat, lng, colors, density)
        // the small map follows the pin; the big one stays where the person moved it
        if (!interactive) controller.jumpTo(startLat, startLng, zoom)
    }
    LaunchedEffect(centre) {
        if (lat == null && centre != null) controller.jumpTo(centre.first, centre.second, DISTRICT_ZOOM)
    }
}

private fun installPinLayer(style: Style) {
    if (style.getSource(PIN_SOURCE) != null) return
    style.addSource(GeoJsonSource(PIN_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(
        SymbolLayer(PIN_SYMBOL, PIN_SOURCE).withProperties(
            PropertyFactory.iconImage(MapMarkers.VENUE_NAME),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )
}

private fun drawPin(controller: MapController, lat: Double?, lng: Double?, colors: KursbulColors, density: Float) {
    val style = controller.style ?: return
    val source = style.getSourceAs<GeoJsonSource>(PIN_SOURCE) ?: return
    MapMarkers.ensure(style, MapMarkers.VENUE_NAME) { MapMarkers.venue(colors, density) }
    val features = if (lat != null && lng != null) listOf(Feature.fromGeometry(Point.fromLngLat(lng, lat))) else emptyList()
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}
