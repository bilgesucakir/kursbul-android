package com.kursbul.core.search

import com.kursbul.core.model.GeoPoint
import com.kursbul.core.model.MapCluster
import com.kursbul.core.model.MapPin
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt

// The map side of Ara (API doc 18 "Courses on a map"), the same rules as the web `src/search/mapArea.ts`. No Android in here, so it is tested alone.

/** The visible part of the map: a box of two corners. */
public data class MapBounds(val minLat: Double, val minLng: Double, val maxLat: Double, val maxLng: Double)

/** Where the camera is. */
public data class MapView(val lat: Double, val lng: Double, val zoom: Double)

public object MapArea {
    /** The map endpoint refuses a box above 1.5 degrees high or 2.0 wide (400 AREA_TOO_LARGE); the clusters endpoint takes any size. */
    public const val MAX_HEIGHT: Double = 1.5
    public const val MAX_WIDTH: Double = 2.0

    /** Rounded boxes may grow by up to 0.002; leave room so a rounded box never goes over the API's limit. */
    private const val MARGIN = 0.01
    private const val DIGITS = 1000.0

    /** The zoom sent with the request for the clusters of everywhere (the map opens at about this zoom on all of Turkey). */
    public const val ENTRY_ZOOM: Int = 5

    /** The zoom at which pins load: used to fly to a bubble that holds one place. */
    public const val CLUSTER_POINT_ZOOM: Double = 13.0

    /** How long the camera must stand still before the app asks the API. */
    public const val DEBOUNCE_MS: Long = 450

    /** The middle of Turkey, zoomed out: the view when no place is chosen. */
    public val TURKEY_VIEW: MapView = MapView(39.0, 35.2, 5.0)

    /** Rounded outwards to three decimals (about 100 m), so the same view gives the same request and the box never shrinks. */
    public fun round(b: MapBounds): MapBounds = MapBounds(
        minLat = (floor(b.minLat * DIGITS) / DIGITS).coerceIn(-90.0, 90.0),
        minLng = (floor(b.minLng * DIGITS) / DIGITS).coerceIn(-180.0, 180.0),
        maxLat = (ceil(b.maxLat * DIGITS) / DIGITS).coerceIn(-90.0, 90.0),
        maxLng = (ceil(b.maxLng * DIGITS) / DIGITS).coerceIn(-180.0, 180.0),
    )

    /** The box is too large for the pin endpoint: ask for the clusters instead. */
    public fun tooLarge(b: MapBounds): Boolean = b.maxLat - b.minLat > MAX_HEIGHT - MARGIN || b.maxLng - b.minLng > MAX_WIDTH - MARGIN

    public fun valid(b: MapBounds): Boolean =
        listOf(b.minLat, b.minLng, b.maxLat, b.maxLng).all { it.isFinite() } && b.minLat < b.maxLat && b.minLng < b.maxLng

    /** A zoom level that shows a circle of this radius (km) about edge to edge on a phone-sized map. */
    public fun zoomForRadius(km: Double): Double {
        val z = 14.6 - ln(max(km, 0.1)) / ln(2.0)
        return (z.coerceIn(5.0, 15.0) * 2).roundToInt() / 2.0
    }

    /** Where the map starts: near the chosen point, else the middle of the districts of the chosen city, else all of Turkey. */
    public fun startView(filters: SearchFilters, centre: Pair<Double, Double>?): MapView {
        val lat = filters.lat
        val lng = filters.lng
        if (lat != null && lng != null) return MapView(lat, lng, zoomForRadius(filters.radiusKm ?: 10.0))
        if (centre != null) return MapView(centre.first, centre.second, if (filters.districtId != null) 12.0 else 10.0)
        return TURKEY_VIEW
    }

    /** The middle of a list of (lat, lng) points (the districts of a city); null for an empty list. */
    public fun centreOf(points: List<Pair<Double, Double>>): Pair<Double, Double>? =
        if (points.isEmpty()) null else points.sumOf { it.first } / points.size to points.sumOf { it.second } / points.size

    /** The area that holds every cluster (their own boxes included), or null for none. */
    public fun clustersBounds(clusters: List<MapCluster>): MapBounds? =
        if (clusters.isEmpty()) {
            null
        } else {
            MapBounds(clusters.minOf { it.minLat }, clusters.minOf { it.minLng }, clusters.maxOf { it.maxLat }, clusters.maxOf { it.maxLng })
        }

    /** Every pin with its place, to fit the map to the pins. */
    public fun pinsBounds(pins: List<MapPin>): MapBounds? =
        if (pins.isEmpty()) null else MapBounds(pins.minOf { it.lat }, pins.minOf { it.lng }, pins.maxOf { it.lat }, pins.maxOf { it.lng })

    /** The box around some venue points (to fit a small map to them), or null for none. */
    public fun pointsBounds(points: List<GeoPoint>): MapBounds? =
        if (points.isEmpty()) null else MapBounds(points.minOf { it.lat }, points.minOf { it.lng }, points.maxOf { it.lat }, points.maxOf { it.lng })

    /** A cluster that holds one place only: fly to the point instead of fitting a box with no size. */
    public fun isSinglePlace(c: MapCluster): Boolean = c.minLat == c.maxLat && c.minLng == c.maxLng

    /** Font size (in the 28-unit pin box) of the count in a pin: 13, 11 from 10 courses, 9 from 100. */
    public fun pinFontSize(count: Int): Int = if (count >= 100) 9 else if (count >= 10) 11 else 13

    /** Diameter in dp of a cluster bubble: 48 below 10 courses, 60 from 10, 72 from 100 (the web `--target` x 1, 1.25, 1.5). */
    public fun clusterDiameterDp(count: Int): Int = if (count >= 100) 72 else if (count >= 10) 60 else 48

    /** True when the area is smaller than the pin endpoint's limit. */
    public fun shouldAskPins(b: MapBounds): Boolean = valid(b) && !tooLarge(b)

}

/**
 * The filters of the map request, without the place and the sort (the visible area replaces them). Online courses have no pin:
 * "online only" is never asked of the map, "both" is no restriction.
 */
public fun SearchFilters.forMap(): SearchFilters = copy(
    sort = null,
    includeOnline = false,
    lat = null,
    lng = null,
    radiusKm = null,
    cityId = null,
    districtId = null,
    neighborhoodId = null,
    deliveryModes = deliveryModes - DeliveryMode.ONLINE,
)

private fun SearchFilters.mapFilterQuery(): List<Pair<String, String>> =
    forMap().toQuery(0, 1).filter { it.first != "page" && it.first != "size" }

private fun MapBounds.toQuery(): List<Pair<String, String>> =
    listOf("minLat" to minLat.toString(), "minLng" to minLng.toString(), "maxLat" to maxLat.toString(), "maxLng" to maxLng.toString())

/** The request of `GET /courses/map`: the filters and the four box values. */
public fun mapQuery(filters: SearchFilters, bounds: MapBounds): List<Pair<String, String>> = filters.mapFilterQuery() + bounds.toQuery()

/** The request of `GET /courses/map/clusters`: the filters, the area if there is one (none means everywhere) and the zoom (0 to 22). */
public fun clusterQuery(filters: SearchFilters, bounds: MapBounds?, zoom: Int): List<Pair<String, String>> =
    filters.mapFilterQuery() + (bounds?.toQuery() ?: emptyList()) + ("zoom" to zoom.coerceIn(0, 22).toString())
