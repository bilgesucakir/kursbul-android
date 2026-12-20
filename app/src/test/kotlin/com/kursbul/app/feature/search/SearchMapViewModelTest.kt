package com.kursbul.app.feature.search

import com.kursbul.app.testing.FakeCatalog
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.core.model.CourseClusterResult
import com.kursbul.core.model.CourseMapResult
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.MapCluster
import com.kursbul.core.model.MapCourse
import com.kursbul.core.model.MapPin
import com.kursbul.core.search.DeliveryMode
import com.kursbul.core.search.MapArea
import com.kursbul.core.search.MapBounds
import com.kursbul.core.search.SearchFilters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchMapViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val catalog = FakeCatalog()
    private fun vm() = SearchMapViewModel(catalog)

    /** Lets the debounce pass. */
    private fun pastDebounce() = main.dispatcher.scheduler.advanceTimeBy(MapArea.DEBOUNCE_MS + 1)

    private val small = MapBounds(40.9, 28.9, 41.1, 29.1)
    private val wide = MapBounds(36.0, 26.0, 42.0, 45.0)

    private fun pin(lat: Double, lng: Double) = MapPin(lat, lng, 1, listOf(MapCourse(id = "c", type = CourseType.SPORTS)))

    @Test
    fun withNoPlaceTheMapOpensOnTheClustersOfEverywhereAndFitsToThem() {
        catalog.onClusters = { _, _ ->
            CourseClusterResult(listOf(MapCluster(41.0, 29.0, 3, 1, 40.9, 28.9, 41.1, 29.1)), 1, 3, 1)
        }
        val vm = vm()
        vm.setFilters(SearchFilters())
        vm.onCameraIdle(wide, 5.0)
        assertEquals(listOf<Pair<MapBounds?, Int>>(null to MapArea.ENTRY_ZOOM), catalog.clusterCalls)
        val s = vm.state.value
        assertEquals(3, s.courseCount)
        assertTrue(s.answered)
        assertEquals(MapBounds(40.9, 28.9, 41.1, 29.1), s.fit?.bounds)
    }

    @Test
    fun aSmallViewAsksForPinsAfterTheDebounceAndAWideOneForClusters() {
        val vm = vm()
        vm.setFilters(SearchFilters(cityId = 34))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        assertEquals(listOf(MapArea.round(small)), catalog.mapCalls)
        vm.onCameraIdle(wide, 6.0)
        pastDebounce()
        assertEquals(listOf<Pair<MapBounds?, Int>>(MapArea.round(wide) to 6), catalog.clusterCalls)
    }

    @Test
    fun aSeriesOfMovesAsksOnce() {
        val vm = vm()
        vm.setFilters(SearchFilters(cityId = 34))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        catalog.mapCalls.clear()
        vm.onCameraIdle(small.copy(minLat = 40.91), 12.0)
        main.dispatcher.scheduler.advanceTimeBy(MapArea.DEBOUNCE_MS / 2)
        vm.onCameraIdle(small.copy(minLat = 40.92), 12.0)
        main.dispatcher.scheduler.advanceTimeBy(MapArea.DEBOUNCE_MS / 2)
        vm.onCameraIdle(small.copy(minLat = 40.93), 12.0)
        pastDebounce()
        assertEquals(listOf(MapArea.round(small.copy(minLat = 40.93))), catalog.mapCalls)
    }

    @Test
    fun theSameViewIsNotAskedTwice() {
        val vm = vm()
        vm.setFilters(SearchFilters(cityId = 34))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        assertEquals(1, catalog.mapCalls.size)
    }

    @Test
    fun onlineOnlyIsNeverAskedAndSaysSo() {
        val vm = vm()
        vm.setFilters(SearchFilters(deliveryModes = setOf(DeliveryMode.ONLINE)))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        assertTrue(catalog.mapCalls.isEmpty())
        assertTrue(catalog.clusterCalls.isEmpty())
        assertTrue(vm.state.value.onlineOnly)
    }

    @Test
    fun changedFiltersAskAgainForTheSameView() {
        val vm = vm()
        vm.setFilters(SearchFilters(cityId = 34))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        vm.setFilters(SearchFilters(cityId = 34, free = true))
        pastDebounce()
        assertEquals(2, catalog.mapCalls.size)
        assertEquals(true, catalog.mapFiltersSeen.last().free)
    }

    @Test
    fun aChangedTextReloadsTheMap() {
        val vm = vm()
        vm.setFilters(SearchFilters(cityId = 34))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        vm.setFilters(SearchFilters(cityId = 34, q = "yüzme"))
        pastDebounce()
        assertEquals(2, catalog.mapCalls.size)
    }

    @Test
    fun pinsAreKeptAndTheyFitWhenTheyFillOnlyASmallPartOfAPlace() {
        catalog.onMap = { CourseMapResult(listOf(pin(41.0, 29.0), pin(41.001, 29.001)), 2, 2, false) }
        val vm = vm()
        vm.setFilters(SearchFilters(cityId = 34))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        assertEquals(2, vm.state.value.pins.size)
        assertNotNull(vm.state.value.fit?.bounds)
        assertNull(vm.state.value.fit?.point)
    }

    @Test
    fun anErrorShowsAndRetryAsksAgain() {
        var fail = true
        catalog.onMap = {
            if (fail) throw apiError(500, "INTERNAL")
            CourseMapResult(listOf(pin(41.0, 29.0)), 1, 1, false)
        }
        val vm = vm()
        vm.setFilters(SearchFilters(cityId = 34))
        vm.onCameraIdle(small, 12.0)
        pastDebounce()
        assertNotNull(vm.state.value.error)
        assertFalse(vm.state.value.loading)
        fail = false
        vm.retry()
        pastDebounce()
        assertNull(vm.state.value.error)
        assertEquals(1, vm.state.value.pins.size)
    }

    @Test
    fun pressingABubbleZoomsToItsBoxOrFliesToItsPoint() {
        val vm = vm()
        vm.pickCluster(MapCluster(41.0, 29.0, 5, 2, 40.9, 28.9, 41.1, 29.1))
        assertEquals(MapBounds(40.9, 28.9, 41.1, 29.1), vm.state.value.fit?.bounds)
        assertEquals(MapArea.CLUSTER_POINT_ZOOM + 2, vm.state.value.fit?.maxZoom)
        vm.pickCluster(MapCluster(41.0, 29.0, 1, 1))
        assertEquals(41.0, vm.state.value.fit?.point?.lat)
        assertEquals(MapArea.CLUSTER_POINT_ZOOM, vm.state.value.fit?.zoom)
    }
}
