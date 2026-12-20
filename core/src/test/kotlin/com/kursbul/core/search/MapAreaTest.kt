package com.kursbul.core.search

import com.kursbul.core.api.KursbulJson
import com.kursbul.core.model.CourseClusterResult
import com.kursbul.core.model.CourseMapResult
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.ExactVenue
import com.kursbul.core.model.GeoPoint
import com.kursbul.core.model.MapCluster
import com.kursbul.core.model.MapCourse
import com.kursbul.core.model.MapPin
import com.kursbul.core.model.PublicCourseDetails
import com.kursbul.core.model.TransitMode
import com.kursbul.core.model.Wheelchair
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test

class MapAreaTest {
    private val istanbul = MapBounds(40.9, 28.9, 41.1, 29.1)

    @Test
    fun roundingGrowsTheBoxOutwards() {
        val r = MapArea.round(MapBounds(40.90012, 28.90034, 41.10056, 29.10078))
        assertEquals(MapBounds(40.9, 28.9, 41.101, 29.101), r)
    }

    @Test
    fun roundingKeepsTheBoxInsideTheWorld() {
        val r = MapArea.round(MapBounds(-95.0, -190.0, 95.0, 190.0))
        assertEquals(MapBounds(-90.0, -180.0, 90.0, 180.0), r)
    }

    @Test
    fun aBoxAboveTheLimitIsTooLargeForPins() {
        assertFalse(MapArea.tooLarge(istanbul))
        assertTrue(MapArea.tooLarge(MapBounds(40.0, 28.0, 41.6, 29.0)))
        assertTrue(MapArea.tooLarge(MapBounds(40.0, 28.0, 40.5, 30.1)))
        // The margin keeps a rounded box under the API's own limit.
        assertTrue(MapArea.tooLarge(MapBounds(40.0, 28.0, 41.495, 29.0)))
    }

    @Test
    fun invalidBoxesAreNeverAsked() {
        assertTrue(MapArea.valid(istanbul))
        assertFalse(MapArea.valid(MapBounds(41.0, 28.0, 40.0, 29.0)))
        assertFalse(MapArea.valid(MapBounds(40.0, 28.0, Double.NaN, 29.0)))
        assertTrue(MapArea.shouldAskPins(istanbul))
        assertFalse(MapArea.shouldAskPins(MapBounds(30.0, 20.0, 45.0, 45.0)))
    }

    @Test
    fun theMapRequestHasTheFiltersAndTheBoxButNoPlaceOrSort() {
        val filters = SearchFilters(
            types = setOf(CourseType.SPORTS),
            cityId = 34,
            districtId = 5,
            lat = 41.0,
            lng = 29.0,
            radiusKm = 5.0,
            sort = SearchSort.DISTANCE,
            free = true,
        )
        val q = mapQuery(filters, istanbul).toMap()
        assertEquals("SPORTS", q["types"])
        assertEquals("true", q["free"])
        assertEquals("40.9", q["minLat"])
        assertEquals("29.1", q["maxLng"])
        for (key in listOf("cityId", "districtId", "lat", "lng", "radiusKm", "sort", "includeOnline", "page", "size", "zoom")) {
            assertFalse(key in q, "$key must not be sent")
        }
    }

    @Test
    fun onlineOnlyIsNeverAskedOfTheMapAndBothIsNoRestriction() {
        val onlineOnly = SearchFilters(deliveryModes = setOf(DeliveryMode.ONLINE))
        assertFalse("deliveryModes" in mapQuery(onlineOnly, istanbul).toMap())
        val both = SearchFilters(deliveryModes = setOf(DeliveryMode.ONLINE, DeliveryMode.IN_PERSON))
        assertEquals("IN_PERSON", mapQuery(both, istanbul).toMap()["deliveryModes"])
    }

    @Test
    fun theClusterRequestHasTheZoomAndAnOptionalBox() {
        val withBox = clusterQuery(SearchFilters(), istanbul, 9).toMap()
        assertEquals("9", withBox["zoom"])
        assertEquals("40.9", withBox["minLat"])
        val everywhere = clusterQuery(SearchFilters(), null, 5).toMap()
        assertEquals(mapOf("zoom" to "5"), everywhere)
        assertEquals("22", clusterQuery(SearchFilters(), null, 30).toMap()["zoom"])
        assertEquals("0", clusterQuery(SearchFilters(), null, -2).toMap()["zoom"])
    }

    @Test
    fun theMapStartsNearThePointOrTheCityOrOnTurkey() {
        assertEquals(MapArea.TURKEY_VIEW, MapArea.startView(SearchFilters(), null))
        assertEquals(MapView(41.0, 29.0, 10.0), MapArea.startView(SearchFilters(cityId = 34), 41.0 to 29.0))
        assertEquals(12.0, MapArea.startView(SearchFilters(cityId = 34, districtId = 2), 41.0 to 29.0).zoom)
        val point = MapArea.startView(SearchFilters(lat = 39.9, lng = 32.8, radiusKm = 10.0), null)
        assertEquals(39.9, point.lat)
        assertEquals(11.5, point.zoom)
    }

    @Test
    fun zoomForRadiusStaysBetween5And15() {
        assertEquals(15.0, MapArea.zoomForRadius(0.01))
        assertEquals(5.0, MapArea.zoomForRadius(100000.0))
    }

    @Test
    fun boundsOfClustersAndPins() {
        assertNull(MapArea.clustersBounds(emptyList()))
        assertNull(MapArea.pinsBounds(emptyList()))
        val clusters = listOf(MapCluster(41.0, 29.0, 3, 1, 40.9, 28.9, 41.1, 29.1), MapCluster(39.9, 32.8, 2, 1, 39.8, 32.7, 40.0, 32.9))
        assertEquals(MapBounds(39.8, 28.9, 41.1, 32.9), MapArea.clustersBounds(clusters))
        val pins = listOf(MapPin(41.0, 29.0, 1), MapPin(40.0, 30.0, 1))
        assertEquals(MapBounds(40.0, 29.0, 41.0, 30.0), MapArea.pinsBounds(pins))
        assertTrue(MapArea.isSinglePlace(MapCluster(41.0, 29.0, 2, 1)))
        assertFalse(MapArea.isSinglePlace(clusters[0]))
    }

    @Test
    fun venuePointsMakeABox() {
        assertNull(MapArea.pointsBounds(emptyList()))
        assertEquals(MapBounds(40.0, 28.0, 41.0, 29.0), MapArea.pointsBounds(listOf(GeoPoint(41.0, 28.0), GeoPoint(40.0, 29.0))))
    }

    @Test
    fun aPinTakesTheTypeOfItsCoursesOnlyWhenTheyShareOne() {
        fun course(type: CourseType) = MapCourse(id = "c", type = type)
        assertEquals(CourseType.ART, MapArea.pinType(MapPin(1.0, 1.0, 2, listOf(course(CourseType.ART), course(CourseType.ART)))))
        assertNull(MapArea.pinType(MapPin(1.0, 1.0, 2, listOf(course(CourseType.ART), course(CourseType.MUSIC)))))
        assertNull(MapArea.pinType(MapPin(1.0, 1.0, 1, emptyList())))
    }

    @Test
    fun theMapAnswersDecode() {
        val pins = KursbulJson.decodeFromString<CourseMapResult>(
            """{"pins":[{"lat":41.01,"lng":29.02,"courseCount":12,"courses":[{"id":"a","name":"Yüzme","providerName":"Kulüp","type":"SPORTS",
               "branch":null,"customBranchName":null,"free":false,"monthlyPrice":900.0,"thumbnailUrl":null}]}],
               "pinCount":1,"courseCount":12,"truncated":true}""",
        )
        assertEquals(12, pins.pins.single().courseCount)
        assertEquals(CourseType.SPORTS, pins.pins.single().courses.single().type)
        assertTrue(pins.truncated)
        val clusters = KursbulJson.decodeFromString<CourseClusterResult>(
            """{"clusters":[{"lat":41.0,"lng":29.0,"courseCount":7,"venueCount":3,"minLat":40.9,"minLng":28.9,"maxLat":41.1,"maxLng":29.1}],
               "clusterCount":1,"courseCount":7,"venueCount":3,"truncated":false}""",
        )
        assertEquals(7, clusters.clusters.single().courseCount)
        assertEquals(41.1, clusters.clusters.single().maxLat)
    }

    @Test
    fun theVenuePointAndTheTransitStopsDecode() {
        val venue = KursbulJson.decodeFromString<ExactVenue>("""{"label":"Salon","addressLine":"Sok. 1","latitude":41.0,"longitude":29.0}""")
        assertEquals(GeoPoint(41.0, 29.0), venue.point)
        assertNull(ExactVenue(label = "x", latitude = 41.0).point)
        val details = KursbulJson.decodeFromString<PublicCourseDetails>(
            """{"transitStops":[{"stopName":"Moda","mode":"TRAM","lineRefs":["T3"],"distanceM":250,"wheelchair":"YES"},
               {"stopName":"Başka","mode":"HOVERCRAFT","lineRefs":[],"distanceM":null,"wheelchair":"MAYBE"}]}""",
        )
        assertEquals(TransitMode.TRAM, details.transitStops[0].mode)
        assertEquals(250, details.transitStops[0].distanceM)
        assertEquals(Wheelchair.YES, details.transitStops[0].wheelchair)
        assertEquals(TransitMode.UNKNOWN, details.transitStops[1].mode)
        assertEquals(Wheelchair.UNKNOWN, details.transitStops[1].wheelchair)
    }
}
