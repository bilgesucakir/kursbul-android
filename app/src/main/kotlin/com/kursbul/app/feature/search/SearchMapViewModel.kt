package com.kursbul.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.model.GeoPoint
import com.kursbul.core.model.MapCluster
import com.kursbul.core.model.MapPin
import com.kursbul.core.search.MapArea
import com.kursbul.core.search.MapBounds
import com.kursbul.core.search.SearchFilters
import com.kursbul.core.search.forMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A request to move the camera: fit an area (not past [maxZoom]) or fly to a [point] at [zoom]. [id] makes every request new. */
data class MapFit(val id: Int, val bounds: MapBounds? = null, val maxZoom: Double = 15.0, val point: GeoPoint? = null, val zoom: Double = 13.0)

data class SearchMapState(
    val pins: List<MapPin> = emptyList(),
    val clusters: List<MapCluster> = emptyList(),
    val courseCount: Int = 0,
    val venueCount: Int = 0,
    /** More courses exist than were read: the screen says to zoom in or add filters. */
    val truncated: Boolean = false,
    val loading: Boolean = false,
    /** An answer has arrived for the current filters (so "nothing here" can be said). */
    val answered: Boolean = false,
    val error: ErrorText? = null,
    val fit: MapFit? = null,
    /** Only online courses are asked for: they have no pin. */
    val onlineOnly: Boolean = false,
) {
    /** The answer holds nothing to show. */
    val isEmpty: Boolean get() = answered && error == null && pins.isEmpty() && clusters.isEmpty()
}

/**
 * Ara, Harita: the pins or count bubbles of the visible area, with the filters of the list (the web `SearchMap`). A view up to 1.5 x 2.0 degrees
 * asks `/courses/map` (pins), a wider one `/courses/map/clusters`. The first view with no place chosen asks for the clusters of everywhere and fits
 * to them. The camera is reported after it stops moving; the request waits [MapArea.DEBOUNCE_MS] more so a series of small moves asks once.
 * An answer for an older request is dropped.
 */
class SearchMapViewModel(private val catalog: PublicCatalog) : ViewModel() {
    private val _state = MutableStateFlow(SearchMapState())
    val state: StateFlow<SearchMapState> = _state.asStateFlow()

    private var filters = SearchFilters()
    private var bounds: MapBounds? = null
    private var zoom = MapArea.ENTRY_ZOOM.toDouble()
    private var debounce: Job? = null
    private var fitId = 0
    private var opening = Opening.WAITING

    /** The place and filters the map was last fitted to (the pins of a chosen place are fitted once, not at every pan). */
    private var fittedFor: SearchFilters? = null

    /** The request that was answered last, so the same view and filters are not asked twice. */
    private var lastKey: Pair<SearchFilters, Any>? = null

    private enum class Opening { WAITING, RUNNING, DONE }

    /** Takes the filters of Ara (the same as the list). A change of what the map asks for reloads the visible area. */
    fun setFilters(next: SearchFilters) {
        val n = next.normalized()
        val before = filters
        filters = n
        _state.update { it.copy(onlineOnly = n.onlineOnly) }
        if (before.forMap() == n.forMap() && before.hasPlace == n.hasPlace) return
        lastKey = null
        if (before.hasPlace != n.hasPlace || before.lat != n.lat || before.cityId != n.cityId || before.districtId != n.districtId) fittedFor = null
        if (opening == Opening.DONE || opening == Opening.RUNNING) {
            if (bounds != null) schedule(immediately = true)
        }
    }

    /** The map stopped moving: [b] is the visible area and [z] its zoom. */
    fun onCameraIdle(b: MapBounds, z: Double) {
        bounds = b
        zoom = z
        if (opening == Opening.RUNNING) return
        if (opening == Opening.WAITING) {
            if (!filters.hasPlace && !filters.onlineOnly) {
                open()
            } else {
                opening = Opening.DONE
                schedule(immediately = true)
            }
            return
        }
        schedule(immediately = false)
    }

    /** A bubble was pressed: zoom to the courses it holds. */
    fun pickCluster(c: MapCluster) {
        _state.update {
            it.copy(
                fit = if (MapArea.isSinglePlace(c)) {
                    MapFit(id = ++fitId, point = GeoPoint(c.lat, c.lng), zoom = MapArea.CLUSTER_POINT_ZOOM)
                } else {
                    MapFit(id = ++fitId, bounds = MapBounds(c.minLat, c.minLng, c.maxLat, c.maxLng), maxZoom = MapArea.CLUSTER_POINT_ZOOM + 2)
                },
            )
        }
    }

    /** Asks the same view again after an error. */
    fun retry() {
        lastKey = null
        schedule(immediately = true)
    }

    private fun schedule(immediately: Boolean) {
        debounce?.cancel()
        debounce = viewModelScope.launch {
            if (!immediately) delay(MapArea.DEBOUNCE_MS)
            load()
        }
    }

    private suspend fun load() {
        val view = bounds ?: return
        if (filters.onlineOnly || opening == Opening.RUNNING) return
        val b = MapArea.round(view)
        if (!MapArea.valid(b)) return
        val z = zoom.roundToInt()
        val wide = MapArea.tooLarge(b)
        val key = filters.forMap() to (if (wide) listOf(b, z) else b)
        if (key == lastKey && _state.value.error == null) return
        _state.update { it.copy(loading = true) }
        val current = filters
        try {
            if (wide) {
                val res = catalog.clusters(current, b, z)
                if (current != filters) return
                _state.update {
                    it.copy(
                        clusters = res.clusters, pins = emptyList(), courseCount = res.courseCount, venueCount = res.venueCount,
                        truncated = res.truncated, loading = false, answered = true, error = null,
                    )
                }
            } else {
                val res = catalog.map(current, b)
                if (current != filters) return
                _state.update {
                    it.copy(
                        pins = res.pins, clusters = emptyList(), courseCount = res.courseCount, venueCount = res.pinCount,
                        truncated = res.truncated, loading = false, answered = true, error = null,
                    )
                }
                fitToPins(res.pins, b)
            }
            lastKey = key
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _state.update { it.copy(loading = false, error = e.toErrorText()) }
        }
    }

    /** After the first answer for a chosen place: show all its pins when they sit in a small part of the view. */
    private fun fitToPins(pins: List<MapPin>, view: MapBounds) {
        if (!filters.hasPlace || fittedFor == filters || pins.size < 2) return
        fittedFor = filters
        val p = MapArea.pinsBounds(pins) ?: return
        val small = p.maxLat - p.minLat < (view.maxLat - view.minLat) / 2 && p.maxLng - p.minLng < (view.maxLng - view.minLng) / 2
        if (small) _state.update { it.copy(fit = MapFit(id = ++fitId, bounds = p, maxZoom = 15.0)) }
    }

    /** The map opens with no place: ask for the clusters of everywhere and fit to all of them (none: the Turkey view stays). */
    private fun open() {
        opening = Opening.RUNNING
        val current = filters
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            var fitted = false
            try {
                val res = catalog.clusters(current, null, MapArea.ENTRY_ZOOM)
                _state.update {
                    it.copy(
                        clusters = res.clusters, pins = emptyList(), courseCount = res.courseCount, venueCount = res.venueCount,
                        truncated = res.truncated, loading = false, answered = true, error = null,
                    )
                }
                MapArea.clustersBounds(res.clusters)?.let { all ->
                    _state.update { it.copy(fit = MapFit(id = ++fitId, bounds = all, maxZoom = MapArea.CLUSTER_POINT_ZOOM)) }
                    fitted = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loading = false, error = e.toErrorText()) }
            } finally {
                opening = Opening.DONE
            }
            // The filters changed while the answer was on its way, or the map will not move: ask the normal way.
            val view = bounds
            if (current != filters || (!fitted && view != null && !MapArea.tooLarge(MapArea.round(view)))) load()
        }
    }
}
