package com.kursbul.core.panel

import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** A stop found on the map around a pin; [mode] is the API's transit mode. */
public data class NearbyStop(val name: String, val mode: String, val distanceM: Int) {
    val key: String get() = NearbyStops.key(name, mode)
}

/** The part of a map feature (OpenMapTiles layer "poi") the search reads. */
public data class MapPoi(val name: String, val cls: String, val subclass: String, val lat: Double, val lng: Double)

/** Stops near the pin from the tiles of the map (web `components/map/nearbyStops.ts`). */
public object NearbyStops {
    public const val MAX: Int = 20

    /** Bus stops: within this many metres. Rail and ferries are looked for wider, because people walk farther to them. */
    public const val BUS_RADIUS_M: Int = 800
    public const val RAIL_RADIUS_M: Int = 1200

    /** The zoom whose tiles hold every stop. */
    public const val TILE_ZOOM: Int = 14

    private val ACCENTS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")
    private val METRO = Regex("metro|subway", RegexOption.IGNORE_CASE)
    private val TR: Locale = Locale.forLanguageTag("tr")

    public fun key(name: String, mode: String): String {
        val plain = Normalizer.normalize(name.lowercase(TR), Normalizer.Form.NFD).replace(ACCENTS, "").replace('ı', 'i')
        return plain.replace(SPACES, " ").trim() + "|" + mode
    }

    /** The transit mode of a poi, or null when it is not a stop. */
    public fun mode(cls: String, subclass: String, name: String): String? {
        val c = cls.trim().lowercase(Locale.ROOT)
        val s = subclass.trim().lowercase(Locale.ROOT)
        return when {
            c == "ferry_terminal" || s == "ferry_terminal" -> "FERRY"
            c == "bus" || s == "bus_stop" || s == "bus_station" -> "BUS"
            s == "tram_stop" -> "TRAM"
            s == "subway" -> "METRO"
            s == "station" || s == "halt" -> if (METRO.containsMatchIn(name)) "METRO" else "TRAIN"
            c == "railway" -> "OTHER"
            else -> null
        }
    }

    internal fun distance(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val rad = PI / 180
        val h = sin((lat2 - lat1) * rad / 2).pow(2) + cos(lat1 * rad) * cos(lat2 * rad) * sin((lng2 - lng1) * rad / 2).pow(2)
        return 2 * 6371008.8 * asin(min(1.0, sqrt(h)))
    }

    /** The named stops around the pin, nearest first; the same name and mode once (the nearest). */
    public fun find(pois: List<MapPoi>, lat: Double, lng: Double): List<NearbyStop> {
        val collator = Collator.getInstance(TR)
        return pois.mapNotNull { p ->
            val name = p.name.trim()
            val mode = if (name.isEmpty()) null else mode(p.cls, p.subclass, name)
            val d = distance(lat, lng, p.lat, p.lng).roundToInt()
            if (mode == null || d > (if (mode == "BUS") BUS_RADIUS_M else RAIL_RADIUS_M)) null else NearbyStop(name, mode, d)
        }
            .sortedWith { a, b -> if (a.distanceM != b.distanceM) a.distanceM.compareTo(b.distanceM) else collator.compare(a.name, b.name) }
            .distinctBy { it.key }
            .take(MAX)
    }

    /**
     * Points to show on the map, one per zoom 14 tile the wider radius touches: the phone's small map covers less than the radius, and a map
     * only holds the tiles in view. A tile is about 1.8 km wide in Turkey, so the edges and the middle of the square find each of them.
     */
    public fun viewpoints(lat: Double, lng: Double): List<Pair<Double, Double>> {
        val dLat = RAIL_RADIUS_M / 111_320.0
        val dLng = dLat / cos(lat * PI / 180).coerceAtLeast(0.2)
        val steps = listOf(0, -1, 1)
        return steps.flatMap { y -> steps.map { x -> (lat + y * dLat) to (lng + x * dLng) } }.distinctBy { (a, b) -> tile(a, b) }
    }

    internal fun tile(lat: Double, lng: Double): Pair<Int, Int> {
        val n = 2.0.pow(TILE_ZOOM)
        val r = lat * PI / 180
        return floor((lng + 180) / 360 * n).toInt() to floor((1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * n).toInt()
    }
}
