package com.kursbul.core.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyStopsTest {
    private val lat = 40.2
    private val lng = 28.95

    /** [m] metres north of the pin. */
    private fun poi(name: String, cls: String, sub: String, m: Double) = MapPoi(name, cls, sub, lat + m / 111_195, lng)

    @Test
    fun modesFollowTheWeb() {
        assertEquals("BUS", NearbyStops.mode("bus", "bus_stop", "Çarşı"))
        assertEquals("TRAM", NearbyStops.mode("railway", "tram_stop", "Çarşı"))
        assertEquals("METRO", NearbyStops.mode("railway", "station", "Nilüfer Metro"))
        assertEquals("TRAIN", NearbyStops.mode("railway", "station", "Haydarpaşa"))
        assertEquals("FERRY", NearbyStops.mode("ferry_terminal", "", "Kadıköy"))
        assertNull(NearbyStops.mode("shop", "bakery", "Fırın"))
    }

    @Test
    fun busesAreNearAndRailIsWider() {
        val found = NearbyStops.find(
            listOf(poi("Uzak durak", "bus", "bus_stop", 900.0), poi("Yakın durak", "bus", "bus_stop", 300.0), poi("23 Nisan", "railway", "subway", 950.0), poi("Uzak metro", "railway", "subway", 1300.0), poi(" ", "bus", "bus_stop", 10.0)),
            lat, lng,
        )
        assertEquals(listOf("Yakın durak", "23 Nisan"), found.map { it.name })
    }

    @Test
    fun theSameStopIsListedOnceWithItsNearestDistance() {
        val found = NearbyStops.find(listOf(poi("Çarşı", "bus", "bus_stop", 200.0), poi("ÇARŞI", "bus", "bus_stop", 100.0)), lat, lng)
        assertEquals(1, found.size)
        assertEquals(100, found[0].distanceM)
    }

    @Test
    fun theViewpointsCoverEveryTileOfTheSquare() {
        val seen = NearbyStops.viewpoints(lat, lng)
        assertEquals(lat to lng, seen.first())
        val tiles = seen.map { NearbyStops.tile(it.first, it.second) }.toSet()
        assertEquals(seen.size, tiles.size)
        for (y in -10..10) for (x in -10..10) {
            val at = NearbyStops.tile(lat + y / 10.0 * 0.01077, lng + x / 10.0 * 0.0141)
            assertTrue("$at", at in tiles)
        }
    }
}
