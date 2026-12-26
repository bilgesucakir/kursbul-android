package com.kursbul.app.feature.search

import com.kursbul.app.ui.components.QuietButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import com.kursbul.app.ui.map.toMapColor
import com.kursbul.app.platform.rememberLocationRequest
import com.kursbul.app.platform.PlaceResult
import com.kursbul.app.platform.DeviceLocation
import org.maplibre.android.style.layers.CircleLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.key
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
import com.kursbul.app.ui.map.MapController
import com.kursbul.app.ui.map.MapLibreView
import com.kursbul.app.ui.map.rememberMapController
import com.kursbul.app.ui.map.MapMarkers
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
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val SOURCE = "kb-points"
private const val SYMBOLS = "kb-points-symbol"
private const val PROP_KIND = "kind"
private const val PROP_INDEX = "i"
private const val KIND_PIN = "pin"
private const val KIND_CLUSTER = "cluster"
private const val ME_SOURCE = "kb-me"
private const val ME_HALO = "kb-me-halo"
private const val ME_DOT = "kb-me-dot"

/** The zoom the map moves to on the person's position: a few districts around them. */
private const val MY_ZOOM = 12.5

/** Courses listed under the map, as the web (`LIST_UNDER_MAP`). */
private const val LIST_UNDER_MAP = 60

/**
 * Ara, Harita (the web `SearchMap` + `PinMap`): the map under the band. The filters are the list's. Pins are circles in the course type's colour
 * (the action blue when a place holds several types) with the course count in them; in a wide view round count bubbles are drawn instead and a tap
 * zooms to one. A tap on a pin opens a small card above the map with its courses; a tap on a course opens the course page. The map starts on
 * the chosen place; else, when location is allowed, on the person (a blue dot); else on all of Turkey. "Konumumu bul" (bottom right) asks for
 * the permission when needed and moves to the person.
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
    val context = LocalContext.current
    // The person's approximate position (two decimals), drawn as a dot; never stored
    var me by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locateNote by remember { mutableStateOf<Int?>(null) }
    var startedOnMe by remember { mutableStateOf(false) }
    // True while the position is being read (up to 15 s): the button shows a spinner instead of looking dead
    var locating by remember { mutableStateOf(false) }
    val locate = rememberLocationRequest { result ->
        locating = false
        when (result) {
            is PlaceResult.Found -> {
                me = result.lat to result.lng
                locateNote = null
                controller.flyTo(result.lat, result.lng, MY_ZOOM)
            }
            PlaceResult.Denied -> locateNote = R.string.map_locate_denied
            PlaceResult.Failed -> locateNote = R.string.map_locate_failed
        }
    }
    LaunchedEffect(locateNote) {
        if (locateNote != null) {
            delay(5_000)
            locateNote = null
        }
    }

    LaunchedEffect(filters) { vm.setFilters(filters) }
    // The answer changed: a card of an old pin must not stay.
    LaunchedEffect(state.pins) { selected = null }

    // The map, and under it the courses on it (the web "Haritadaki kurslar"); a wide view of count bubbles has no list
    // A pin of several courses narrows the list under the map to that place (owner 2026-12-23); new pins clear it
    var place by remember { mutableStateOf<MapPin?>(null) }
    LaunchedEffect(state.pins) { place = null }
    val listed = remember(state.pins, place) { place?.courses ?: state.pins.flatMap { it.courses } }
    Column(modifier = modifier.fillMaxSize()) {
    Box(modifier = Modifier.fillMaxWidth().weight(if (listed.isEmpty()) 1f else 0.6f).background(colors.sunk)) {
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
                onStyle = { style -> installLayers(style) },
                onIdle = vm::onCameraIdle,
                onTap = { point ->
                    when (val hit = hitAt(controller, point, density)) {
                        is Hit.Pin -> {
                            pins.getOrNull(hit.index)?.let { pin ->
                                // One course: its card on the map. Several: the list under the map shows that place.
                                if (pin.courseCount > 1) {
                                    selected = null
                                    place = pin
                                } else {
                                    selected = pin
                                }
                            }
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
            LaunchedEffect(pins, clusters, controller.styleVersion, colors) { drawPoints(controller, pins, clusters, colors, density) }
            LaunchedEffect(centre, filters.lat, filters.lng, filters.radiusKm, filters.districtId, controller.styleVersion) {
                // A place chosen or its centre found after the map came up: move there (the web does the same).
                if (controller.map != null && (filters.hasPlace)) controller.jumpTo(start.lat, start.lng, start.zoom)
            }
            // Location allowed and no place chosen: the map opens on the person (owner 2026-12-23), once
            LaunchedEffect(controller.styleVersion) {
                if (startedOnMe || controller.map == null || filters.hasPlace || !DeviceLocation.hasPermission(context)) return@LaunchedEffect
                startedOnMe = true
                (DeviceLocation.approximate(context) as? PlaceResult.Found)?.let {
                    me = it.lat to it.lng
                    controller.jumpTo(it.lat, it.lng, MY_ZOOM)
                }
            }
            LaunchedEffect(me, controller.styleVersion, colors) { drawMe(controller, me, colors) }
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

        if (!controller.failed && selected == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    // Above the map's own attribution button.
                    .padding(end = KursbulSpacing.s3, bottom = KursbulSpacing.s7 + KursbulSpacing.s2),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            ) {
                locateNote?.let {
                    Text(
                        text = stringResource(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink,
                        modifier = Modifier.widthIn(max = 260.dp).clip(KursbulShapes.card).background(colors.surface).padding(KursbulSpacing.s3),
                    )
                }
                // Konumumu bul: asks for the permission if needed, then moves to the person and marks them
                IconButton(
                    onClick = {
                        if (!locating) {
                            locating = true
                            locate()
                        }
                    },
                    modifier = Modifier.size(KursbulSpacing.target).clip(CircleShape).background(colors.surface),
                ) {
                    if (locating) {
                        CircularProgressIndicator(modifier = Modifier.size(KursbulSpacing.icon), color = colors.primaryText, strokeWidth = 2.dp)
                    } else {
                        Icon(painterResource(R.drawable.ic_locate), contentDescription = stringResource(R.string.map_locate_cd), tint = colors.primaryText)
                    }
                }
            }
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
    if (listed.isNotEmpty()) {
        MapCourseList(
            courses = listed,
            total = place?.courseCount ?: state.courseCount,
            place = place,
            onClearPlace = { place = null },
            onOpenCourse = onOpenCourse,
            modifier = Modifier.fillMaxWidth().weight(0.4f),
        )
    }
    }
}

/** Under the map: the courses of the pins on it (at most [LIST_UNDER_MAP]), then how many more there are. */
@Composable
private fun MapCourseList(
    courses: List<MapCourse>,
    total: Int,
    place: MapPin?,
    onClearPlace: () -> Unit,
    onOpenCourse: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KursbulTheme.colors
    LazyColumn(modifier = modifier.background(colors.surface), contentPadding = PaddingValues(vertical = KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        item(key = "title") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
                modifier = Modifier.fillMaxWidth().padding(start = KursbulSpacing.s4, end = KursbulSpacing.s2),
            ) {
                Box(Modifier.size(width = 7.dp, height = 23.dp).background(colors.typeEducation, KursbulShapes.pill))
                Text(
                    text = if (place == null) stringResource(R.string.map_list_title) else stringResource(R.string.map_place_title, place.courseCount),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    modifier = Modifier.weight(1f).padding(vertical = KursbulSpacing.s2),
                )
                if (place != null) QuietButton(text = stringResource(R.string.map_place_clear), onClick = onClearPlace)
            }
        }
        items(courses.take(LIST_UNDER_MAP), key = { it.id }) { c -> MapCourseRow(c, onClick = { onOpenCourse(c.id) }) }
        val more = total - minOf(courses.size, LIST_UNDER_MAP)
        if (more > 0) {
            item(key = "more") {
                Text(
                    text = if (place == null) pluralStringResource(R.plurals.map_list_more, more, more) else pluralStringResource(R.plurals.map_place_more, more, more),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
                )
            }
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
    val feature = map.queryRenderedFeatures(box, SYMBOLS).firstOrNull() ?: return null
    val index = feature.getNumberProperty(PROP_INDEX)?.toInt() ?: return null
    return when (feature.getStringProperty(PROP_KIND)) {
        KIND_PIN -> Hit.Pin(index)
        KIND_CLUSTER -> Hit.Cluster(index)
        else -> null
    }
}


/** The source and the one symbol layer: every pin and bubble is a picture (drawn in `MapMarkers`), tip- or centre-anchored per point. */
private fun installLayers(style: org.maplibre.android.maps.Style) {
    if (style.getSource(SOURCE) != null) return
    style.addSource(GeoJsonSource(SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>()), GeoJsonOptions()))
    style.addLayer(
        SymbolLayer(SYMBOLS, SOURCE).withProperties(
            PropertyFactory.iconImage(Expression.get("img")),
            PropertyFactory.iconAnchor(Expression.get("anchor")),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )
    style.addSource(GeoJsonSource(ME_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>()), GeoJsonOptions()))
    style.addLayerBelow(CircleLayer(ME_HALO, ME_SOURCE), SYMBOLS)
    style.addLayerBelow(CircleLayer(ME_DOT, ME_SOURCE), SYMBOLS)
}

/** The person's dot: a soft halo and a solid action-blue dot with a white ring, under the pins. Nothing drawn without a position. */
private fun drawMe(controller: MapController, me: Pair<Double, Double>?, colors: KursbulColors) {
    val style = controller.style ?: return
    val source = style.getSourceAs<GeoJsonSource>(ME_SOURCE) ?: return
    val features = me?.let { listOf(Feature.fromGeometry(Point.fromLngLat(it.second, it.first))) } ?: emptyList()
    style.getLayerAs<CircleLayer>(ME_HALO)?.setProperties(
        PropertyFactory.circleRadius(22f),
        PropertyFactory.circleColor(colors.primary.toMapColor()),
        PropertyFactory.circleOpacity(0.18f),
    )
    style.getLayerAs<CircleLayer>(ME_DOT)?.setProperties(
        PropertyFactory.circleRadius(7f),
        PropertyFactory.circleColor(colors.primary.toMapColor()),
        PropertyFactory.circleStrokeColor("#FFFFFF"),
        PropertyFactory.circleStrokeWidth(3f),
    )
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

/** Writes the pins (or, in a wide view, the bubbles) into the source, with the pictures they need. */
private fun drawPoints(controller: MapController, pins: List<MapPin>, clusters: List<MapCluster>, colors: KursbulColors, density: Float) {
    val style = controller.style ?: return
    val source = style.getSourceAs<GeoJsonSource>(SOURCE) ?: return
    val features = ArrayList<Feature>(pins.size + clusters.size)
    pins.forEachIndexed { i, pin ->
        val img = MapMarkers.pinName(pin.courseCount)
        MapMarkers.ensure(style, img) { MapMarkers.pin(pin.courseCount, colors, density) }
        val f = Feature.fromGeometry(Point.fromLngLat(pin.lng, pin.lat))
        f.addStringProperty(PROP_KIND, KIND_PIN)
        f.addNumberProperty(PROP_INDEX, i)
        f.addStringProperty("img", img)
        f.addStringProperty("anchor", "bottom")
        features += f
    }
    clusters.forEachIndexed { i, c ->
        val img = MapMarkers.clusterName(c.courseCount)
        MapMarkers.ensure(style, img) { MapMarkers.cluster(c.courseCount, colors, density) }
        val f = Feature.fromGeometry(Point.fromLngLat(c.lng, c.lat))
        f.addStringProperty(PROP_KIND, KIND_CLUSTER)
        f.addNumberProperty(PROP_INDEX, i)
        f.addStringProperty("img", img)
        f.addStringProperty("anchor", "center")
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

/** The small card of a tapped pin of one course: the course in the row look (type dot, name, kurum, price); a tap opens it. */
@Composable
private fun MapPinCard(pin: MapPin, onOpenCourse: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().clip(KursbulShapes.card).background(colors.surface).padding(vertical = KursbulSpacing.s2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                for (course in pin.courses.take(1)) MapCourseRow(course, onClick = { onOpenCourse(course.id) })
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top).size(KursbulSpacing.target)) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.map_card_close), tint = colors.faint)
            }
        }
    }
}

@Composable
private fun MapCourseRow(course: MapCourse, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier
            .padding(horizontal = KursbulSpacing.s4)
            .fillMaxWidth()
            .clip(KursbulShapes.card)
            .background(colors.field)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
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
