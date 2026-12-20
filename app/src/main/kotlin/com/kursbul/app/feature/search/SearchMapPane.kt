package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.kursbul.app.R
import com.kursbul.app.ui.components.TypeDot
import com.kursbul.app.ui.components.typeColor
import com.kursbul.app.ui.map.MapController
import com.kursbul.app.ui.map.MapLibreView
import com.kursbul.app.ui.map.rememberMapController
import com.kursbul.app.ui.map.toMapColor
import com.kursbul.app.ui.theme.KursbulColors
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.MapCluster
import com.kursbul.core.model.MapCourse
import com.kursbul.core.model.MapPin
import com.kursbul.core.search.MapArea
import com.kursbul.core.search.SearchFilters
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val SOURCE = "kb-points"
private const val CIRCLES = "kb-points-circle"
private const val LABELS = "kb-points-label"
private const val PROP_KIND = "kind"
private const val PROP_INDEX = "i"
private const val KIND_PIN = "pin"
private const val KIND_CLUSTER = "cluster"

/** How many courses of one pin the card lists (the rest is named in a line). */
private const val CARD_COURSES = 2

/**
 * Ara, Harita (the web `SearchMap` + `PinMap`): the map under the band. The filters are the list's. Pins are circles in the course type's colour
 * (the action blue when a place holds several types) with the course count in them; in a wide view round count bubbles are drawn instead and a tap
 * zooms to one. A tap on a pin opens a small card above the map with its courses; a tap on a course opens the course page. No location permission
 * is asked: the map starts on the chosen place, else on all of Turkey ("Konumumu kullan" is in the filters).
 */
@Composable
fun SearchMapPane(
    filters: SearchFilters,
    centre: Pair<Double, Double>?,
    vm: SearchMapViewModel,
    onOpenCourse: (String) -> Unit,
    onShowList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val controller = rememberMapController()
    val density = LocalDensity.current.density
    val start = remember(filters.lat, filters.lng, filters.radiusKm, filters.districtId, centre) { MapArea.startView(filters, centre) }
    var selected by remember { mutableStateOf<MapPin?>(null) }

    LaunchedEffect(filters) { vm.setFilters(filters) }
    // The answer changed: a card of an old pin must not stay.
    LaunchedEffect(state.pins) { selected = null }

    Box(modifier = modifier.fillMaxSize().background(colors.sunk)) {
        if (controller.failed) {
            MapFailed(onShowList)
        } else {
            val pins = state.pins
            val clusters = state.clusters
            MapLibreView(
                controller = controller,
                description = if (state.answered) pluralStringResource(R.plurals.map_cd, state.courseCount, state.courseCount) else stringResource(R.string.map_cd_empty),
                dark = colors.isDark,
                startLat = start.lat,
                startLng = start.lng,
                startZoom = start.zoom,
                modifier = Modifier.fillMaxSize(),
                onStyle = { style -> installLayers(style, colors) },
                onIdle = vm::onCameraIdle,
                onTap = { point ->
                    when (val hit = hitAt(controller, point, density)) {
                        is Hit.Pin -> {
                            pins.getOrNull(hit.index)?.let { selected = it }
                            true
                        }
                        is Hit.Cluster -> {
                            clusters.getOrNull(hit.index)?.let { vm.pickCluster(it) }
                            true
                        }
                        null -> {
                            selected = null
                            false
                        }
                    }
                },
            )
            // Draw what the API sent whenever it, the style or the theme changes.
            LaunchedEffect(pins, clusters, controller.styleVersion, colors) { drawPoints(controller, pins, clusters, colors) }
            LaunchedEffect(centre, filters.lat, filters.lng, filters.radiusKm, filters.districtId, controller.styleVersion) {
                // A place chosen or its centre found after the map came up: move there (the web does the same).
                if (controller.map != null && (filters.hasPlace)) controller.jumpTo(start.lat, start.lng, start.zoom)
            }
            LaunchedEffect(state.fit?.id, controller.styleVersion) {
                val fit = state.fit ?: return@LaunchedEffect
                fit.bounds?.let { controller.fit(it, fit.maxZoom) }
                fit.point?.let { controller.flyTo(it.lat, it.lng, fit.zoom) }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(KursbulSpacing.s3),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        ) {
            MapStatus(state = state, onRetry = vm::retry)
        }

        selected?.let { pin ->
            MapPinCard(
                pin = pin,
                onOpenCourse = onOpenCourse,
                onClose = { selected = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    // Above the map's own attribution button.
                    .padding(start = KursbulSpacing.s3, end = KursbulSpacing.s3, bottom = KursbulSpacing.s7 + KursbulSpacing.s2),
            )
        }
    }
}

/** What a tap landed on. */
private sealed interface Hit {
    data class Pin(val index: Int) : Hit

    data class Cluster(val index: Int) : Hit
}

/** The pin or bubble under a tap (a 24 dp reach around the finger, since the circles are small). */
private fun hitAt(controller: MapController, point: LatLng, density: Float): Hit? {
    val map = controller.map ?: return null
    val screen = map.projection.toScreenLocation(point)
    val reach = 24f * density
    val box = android.graphics.RectF(screen.x - reach, screen.y - reach, screen.x + reach, screen.y + reach)
    val feature = map.queryRenderedFeatures(box, CIRCLES).firstOrNull() ?: return null
    val index = feature.getNumberProperty(PROP_INDEX)?.toInt() ?: return null
    return when (feature.getStringProperty(PROP_KIND)) {
        KIND_PIN -> Hit.Pin(index)
        KIND_CLUSTER -> Hit.Cluster(index)
        else -> null
    }
}


/** The source and its two layers: a circle per point and the count in it. */
private fun installLayers(style: org.maplibre.android.maps.Style, colors: KursbulColors) {
    if (style.getSource(SOURCE) != null) return
    style.addSource(GeoJsonSource(SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>()), GeoJsonOptions()))
    val circles = CircleLayer(CIRCLES, SOURCE).withProperties(
        PropertyFactory.circleRadius(Expression.get("r")),
        PropertyFactory.circleColor(Expression.get("color")),
        PropertyFactory.circleStrokeColor(colors.surface.toMapColor()),
        PropertyFactory.circleStrokeWidth(2.5f),
    )
    val labels = SymbolLayer(LABELS, SOURCE).withProperties(
        PropertyFactory.textField(Expression.get("label")),
        PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
        PropertyFactory.textSize(13f),
        PropertyFactory.textColor(Expression.get("ink")),
        PropertyFactory.textAllowOverlap(true),
        PropertyFactory.textIgnorePlacement(true),
    )
    style.addLayer(circles)
    style.addLayer(labels)
}

/** Writes the pins (or, in a wide view, the bubbles) into the source. */
private fun drawPoints(controller: MapController, pins: List<MapPin>, clusters: List<MapCluster>, colors: KursbulColors) {
    val source = controller.style?.getSourceAs<GeoJsonSource>(SOURCE) ?: return
    val features = ArrayList<Feature>(pins.size + clusters.size)
    pins.forEachIndexed { i, pin ->
        val type = MapArea.pinType(pin)
        val f = Feature.fromGeometry(Point.fromLngLat(pin.lng, pin.lat))
        f.addStringProperty(PROP_KIND, KIND_PIN)
        f.addNumberProperty(PROP_INDEX, i)
        f.addStringProperty("color", (type?.let { colors.typeColor(it) } ?: colors.primary).toMapColor())
        f.addStringProperty("ink", (if (type != null) colors.onType else colors.onPrimary).toMapColor())
        f.addStringProperty("label", if (pin.courseCount > 1) pin.courseCount.toString() else "")
        f.addNumberProperty("r", if (pin.courseCount > 1) 15 else 10)
        features += f
    }
    clusters.forEachIndexed { i, c ->
        val f = Feature.fromGeometry(Point.fromLngLat(c.lng, c.lat))
        f.addStringProperty(PROP_KIND, KIND_CLUSTER)
        f.addNumberProperty(PROP_INDEX, i)
        f.addStringProperty("color", colors.primary.toMapColor())
        f.addStringProperty("ink", colors.onPrimary.toMapColor())
        f.addStringProperty("label", c.courseCount.toString())
        f.addNumberProperty("r", if (c.courseCount >= 100) 26 else if (c.courseCount >= 10) 21 else 17)
        features += f
    }
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

@Composable
private fun MapStatus(state: SearchMapState, onRetry: () -> Unit) {
    val colors = KursbulTheme.colors
    val text = when {
        state.onlineOnly -> stringResource(R.string.map_online_note)
        state.error != null -> stringResource(R.string.map_error)
        state.loading && !state.answered -> stringResource(R.string.map_loading)
        state.isEmpty -> stringResource(R.string.map_none)
        state.answered -> pluralStringResource(R.plurals.map_counts, state.courseCount, state.courseCount, state.venueCount)
        else -> ""
    }
    if (text.isEmpty()) return
    Row(
        modifier = Modifier
            .clip(KursbulShapes.pill)
            .background(colors.surface)
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = if (state.error != null) colors.error else colors.ink)
        if (state.error != null) {
            Text(
                text = stringResource(R.string.action_retry),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.primaryText,
                modifier = Modifier.clickable(role = Role.Button, onClick = onRetry).padding(vertical = KursbulSpacing.s2),
            )
        }
    }
    if (state.truncated && state.error == null && !state.onlineOnly) {
        Text(
            text = stringResource(R.string.map_truncated),
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink,
            modifier = Modifier.clip(KursbulShapes.card).background(colors.surface).padding(KursbulSpacing.s3),
        )
    }
}

@Composable
private fun MapFailed(onShowList: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(KursbulSpacing.s5),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = stringResource(R.string.map_failed), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
        Text(
            text = stringResource(R.string.map_go_list),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.primaryText,
            modifier = Modifier.clickable(role = Role.Button, onClick = onShowList).padding(KursbulSpacing.s4),
        )
    }
}

/** The small card of a tapped pin: its courses in the row look (type dot, name, kurum, price); a tap opens the course. */
@Composable
private fun MapPinCard(pin: MapPin, onOpenCourse: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().clip(KursbulShapes.card).background(colors.surface).padding(vertical = KursbulSpacing.s2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                for (course in pin.courses.take(CARD_COURSES)) MapCourseRow(course, onClick = { onOpenCourse(course.id) })
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top).size(KursbulSpacing.target)) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.map_card_close), tint = colors.faint)
            }
        }
        val more = pin.courseCount - minOf(pin.courses.size, CARD_COURSES)
        if (more > 0) {
            Text(
                text = pluralStringResource(R.plurals.map_pin_more, more, more),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                modifier = Modifier.padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s1),
            )
        }
    }
}

@Composable
private fun MapCourseRow(course: MapCourse, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeDot(course.type)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = course.name,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = KursbulType.row, fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = course.providerName, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val price = mapPrice(course)
        if (price.isNotEmpty()) Text(text = price, style = MaterialTheme.typography.titleSmall, color = if (course.free) colors.success else colors.ink)
    }
}

@Composable
private fun mapPrice(course: MapCourse): String = when {
    course.free -> stringResource(R.string.price_free)
    course.monthlyPrice != null -> PriceFormat.withPeriod(requireNotNull(course.monthlyPrice), null, BillingPeriod.MONTHLY, currentLocale(), priceUnits())
    else -> ""
}
