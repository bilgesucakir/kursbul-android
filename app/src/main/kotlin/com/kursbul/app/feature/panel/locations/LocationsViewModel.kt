package com.kursbul.app.feature.panel.locations

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.AdminLocation
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.City
import com.kursbul.core.api.District
import com.kursbul.core.api.GeocodeCandidate
import com.kursbul.core.api.LocationAdmin
import com.kursbul.core.api.Neighborhood
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.api.TransitStopRequest
import com.kursbul.core.panel.NearbyStop
import com.kursbul.core.panel.NearbyStops
import com.kursbul.core.panel.FormProblem
import com.kursbul.core.panel.LocationForms
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LocNotice(@StringRes val text: Int, val ok: Boolean)

/** "Durak öner": the stops found around the pin and the ticked ones; nothing is saved until "Seçili durakları kaydet". */
data class StopSearch(
    val searching: Boolean = false,
    val found: List<NearbyStop>? = null,
    val page: Int = 0,
    val ticked: Set<String> = emptySet(),
    val saving: Boolean = false,
    @StringRes val note: Int? = null,
)

/** The open form: [saved] is null for a new location until its first save. */
data class LocationEdit(
    val saved: AdminLocation?,
    val form: LocationForms.Form,
    val baseline: LocationForms.Form,
    val errors: Map<String, FormProblem> = emptyMap(),
    val busy: Boolean = false,
    val notice: LocNotice? = null,
    val stale: Boolean = false,
    val districts: List<District> = emptyList(),
    val neighborhoods: List<Neighborhood> = emptyList(),
    val finding: Boolean = false,
    @StringRes val geoMessage: Int? = null,
    val geoCount: Int = 0,
    val candidates: List<GeocodeCandidate> = emptyList(),
    val candidate: Int = 0,
    val stops: StopSearch = StopSearch(),
) {
    val dirty: Boolean get() = form != baseline
    val centre: Pair<Double, Double>? get() = districts.firstOrNull { it.id == form.districtId }?.centroid?.let { it.lat to it.lon }
}

data class LocationsState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    /** A list of cities, districts or neighbourhoods did not load: said over the choices, with "Tekrar dene". */
    val areaError: ErrorText? = null,
    val items: List<AdminLocation> = emptyList(),
    val notice: LocNotice? = null,
    val cities: List<City> = emptyList(),
    val edit: LocationEdit? = null,
    val toDelete: AdminLocation? = null,
    val deleting: Boolean = false,
)

/**
 * Kurum › Konumlar (web LocationsView + LocationForm): the list, one form at a time in its place (new or edit), deleting with a question.
 * A new location with a pin stays open after its first save, as on the web, so its saved stops show.
 */
class LocationsViewModel(
    private val providerId: String,
    private val api: LocationAdmin,
    private val reference: ReferenceCatalog,
) : ViewModel() {
    private val _state = MutableStateFlow(LocationsState())
    val state: StateFlow<LocationsState> = _state.asStateFlow()

    init {
        load()
        loadCities()
    }

    fun retry() = load()
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearEditNotice() = updateEdit { it.copy(notice = null) }

    /** Reads the lists of the open form again after [LocationsState.areaError]. */
    fun retryAreas() {
        val f = _state.value.edit?.form
        _state.update { it.copy(areaError = null) }
        if (_state.value.cities.isEmpty()) loadCities()
        f?.cityId?.let { loadDistricts(it) }
        f?.districtId?.let { loadNeighborhoods(it) }
    }

    private fun <T> area(call: suspend () -> T, set: (T) -> Unit) = viewModelScope.launch {
        try {
            set(call())
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            _state.update { it.copy(areaError = e.toPanelErrorText()) }
        }
    }

    private fun loadCities() = area({ reference.cities() }) { c -> _state.update { it.copy(cities = c) } }

    private fun load() {
        _state.update { it.copy(loading = it.items.isEmpty(), failed = false) }
        viewModelScope.launch {
            try {
                val list = api.list(providerId)
                _state.update { it.copy(loading = false, items = list) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = it.items.isEmpty(), loadError = e.toPanelErrorText()) }
            }
        }
    }

    fun open(target: AdminLocation?) {
        val form = target?.let(LocationForms::fromLocation) ?: LocationForms.Form()
        _state.update { it.copy(edit = LocationEdit(saved = target, form = form, baseline = form), notice = null) }
        form.cityId?.let { loadDistricts(it) }
        form.districtId?.let { loadNeighborhoods(it) }
    }

    fun close() = _state.update { it.copy(edit = null) }

    private fun updateEdit(change: (LocationEdit) -> LocationEdit) = _state.update { s -> s.edit?.let { s.copy(edit = change(it)) } ?: s }

    fun edit(change: (LocationForms.Form) -> LocationForms.Form) = updateEdit { e ->
        val next = change(e.form)
        e.copy(form = next, errors = if (e.errors.isEmpty()) e.errors else LocationForms.validate(next), notice = null)
    }

    fun pickCity(id: Int) {
        edit { it.copy(cityId = id, districtId = null, neighborhoodId = null) }
        updateEdit { it.copy(districts = emptyList(), neighborhoods = emptyList()) }
        loadDistricts(id)
    }

    fun pickDistrict(id: Int) {
        edit { it.copy(districtId = id, neighborhoodId = null) }
        updateEdit { it.copy(neighborhoods = emptyList()) }
        loadNeighborhoods(id)
    }

    private fun loadDistricts(cityId: Int) = area({ reference.districts(cityId) }) { d -> updateEdit { if (it.form.cityId == cityId) it.copy(districts = d) else it } }

    private fun loadNeighborhoods(districtId: Int) = area({ reference.neighborhoods(districtId) }) { n -> updateEdit { if (it.form.districtId == districtId) it.copy(neighborhoods = n) else it } }

    fun setPin(lat: Double?, lng: Double?) = updateEdit { e ->
        val next = LocationForms.withPin(e.form, lat, lng)
        e.copy(form = next, errors = e.errors - "pin" - "showExactAddress")
    }

    fun findOnMap() {
        val e = _state.value.edit ?: return
        val n = e.form.neighborhoodId
        if (n == null || e.form.addressLine.isBlank()) {
            updateEdit { it.copy(geoMessage = R.string.ploc_find_needs) }
            return
        }
        updateEdit { it.copy(finding = true, geoMessage = null) }
        viewModelScope.launch {
            try {
                val r = api.geocode(providerId, e.form.addressLine.trim(), n)
                val first = r.candidates.firstOrNull()
                updateEdit {
                    it.copy(
                        finding = false,
                        candidates = r.candidates,
                        candidate = 0,
                        geoCount = r.candidates.size,
                        geoMessage = when {
                            first == null -> R.string.ploc_not_found
                            r.candidates.size > 1 -> R.string.ploc_found_more
                            else -> null
                        },
                    )
                }
                if (first != null) setPin(first.lat, first.lng)
            } catch (c: CancellationException) {
                throw c
            } catch (x: Exception) {
                val msg = if (x is ApiError && x.code == "GEOCODER_BUSY") R.string.ploc_geocoder_busy else R.string.ploc_geocode_failed
                updateEdit { it.copy(finding = false, geoMessage = msg) }
            }
        }
    }

    fun pickCandidate(i: Int) {
        val c = _state.value.edit?.candidates?.getOrNull(i) ?: return
        updateEdit { it.copy(candidate = i) }
        setPin(c.lat, c.lng)
    }

    fun save() {
        val e = _state.value.edit ?: return
        if (e.busy) return
        val errors = LocationForms.validate(e.form)
        if (errors.isNotEmpty()) {
            updateEdit { it.copy(errors = errors, notice = LocNotice(R.string.ploc_fix, false)) }
            return
        }
        updateEdit { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                val created = e.saved == null
                val body = LocationForms.request(e.form, e.saved?.version)
                val saved = if (e.saved == null) api.create(providerId, body) else api.update(providerId, e.saved.id, body)
                if (created && saved.hasCoordinates) {
                    val form = LocationForms.fromLocation(saved)
                    updateEdit { it.copy(saved = saved, form = form, baseline = form, busy = false, errors = emptyMap(), notice = LocNotice(R.string.ploc_created, true)) }
                } else {
                    _state.update { it.copy(edit = null, notice = LocNotice(if (created) R.string.ploc_created_no_pin else R.string.ploc_saved, true)) }
                }
                load()
            } catch (c: CancellationException) {
                throw c
            } catch (x: ApiError) {
                val field = LocationForms.fieldForCode(x.code)
                updateEdit {
                    it.copy(
                        busy = false,
                        stale = x.code == "STALE_VERSION",
                        errors = if (field != null) it.errors + (field to FormProblem(FormProblem.Code.SERVER, apiCode = x.code)) else it.errors,
                        notice = LocNotice(saveError(x.code, field != null), false),
                    )
                }
            } catch (_: Exception) {
                updateEdit { it.copy(busy = false, notice = LocNotice(R.string.ploc_save_error, false)) }
            }
        }
    }

    private fun saveError(code: String?, atField: Boolean): Int = when {
        code == "STALE_VERSION" -> R.string.ploc_stale
        code == "LOCATION_LIMIT_REACHED" -> R.string.ploc_err_limit
        code == "PLAN_LIMIT_REACHED" -> R.string.ploc_err_plan
        code == "COORDINATES_OUTSIDE_DISTRICT" -> R.string.ploc_err_outside_district
        code == "LOCATION_OUTSIDE_TURKEY" -> R.string.ploc_err_outside_turkey
        atField -> R.string.ploc_fix
        else -> R.string.ploc_save_error
    }

    /** After 409 STALE_VERSION: back to the list, read again. */
    fun reloadLatest() {
        _state.update { it.copy(edit = null) }
        load()
    }

    private fun stops(change: (StopSearch) -> StopSearch) = updateEdit { it.copy(stops = change(it.stops)) }

    /** [find] asks the map; null means the map is not available. It runs in the page's own scope, because it needs the map on screen. */
    suspend fun suggestStops(find: suspend (Double, Double) -> List<NearbyStop>?) {
        val f = _state.value.edit?.form ?: return
        val lat = f.latitude
        val lng = f.longitude
        if (lat == null || lng == null) {
            stops { StopSearch(note = R.string.ploc_stops_needs_pin) }
            return
        }
        stops { StopSearch(searching = true) }
        var result = StopSearch(note = R.string.ploc_stops_map_failed)
        try {
            find(lat, lng)?.let { result = StopSearch(found = it) }
        } catch (c: CancellationException) {
            result = StopSearch()
            throw c
        } finally {
            stops { result }
        }
    }

    fun moreStops() = stops { it.copy(page = it.page + 1) }
    fun tickStop(key: String, on: Boolean) = stops { it.copy(ticked = if (on) it.ticked + key else it.ticked - key) }

    fun keepStops() {
        val e = _state.value.edit ?: return
        val saved = e.saved ?: return
        val have = saved.transitStops.map { NearbyStops.key(it.stopName, it.mode) }.toSet()
        val chosen = e.stops.found.orEmpty().filter { it.key in e.stops.ticked && it.key !in have }
        if (chosen.isEmpty() || e.stops.saving) return
        stops { it.copy(saving = true) }
        viewModelScope.launch {
            var ok = true
            try {
                for (s in chosen) {
                    val stop = api.addStop(providerId, saved.id, TransitStopRequest(s))
                    updateEdit {
                        val now = it.saved ?: return@updateEdit it
                        it.copy(saved = now.copy(transitStops = (now.transitStops + stop).sortedBy { x -> x.distanceM ?: Int.MAX_VALUE }))
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                ok = false
            }
            updateEdit {
                it.copy(
                    stops = it.stops.copy(saving = false, ticked = if (ok) emptySet() else it.stops.ticked),
                    notice = LocNotice(if (ok) R.string.ploc_stops_kept else R.string.ploc_save_error, ok),
                )
            }
            load()
        }
    }

    fun removeStop(stopId: String) {
        val saved = _state.value.edit?.saved ?: return
        viewModelScope.launch {
            try {
                api.deleteStop(providerId, saved.id, stopId)
                updateEdit { it.copy(saved = saved.copy(transitStops = saved.transitStops.filter { s -> s.id != stopId }), notice = LocNotice(R.string.ploc_stop_removed, true)) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                updateEdit { it.copy(notice = LocNotice(R.string.ploc_save_error, false)) }
            }
        }
    }

    fun askDelete(l: AdminLocation?) = _state.update { it.copy(toDelete = l) }

    fun confirmDelete() {
        val target = _state.value.toDelete ?: return
        _state.update { it.copy(deleting = true, notice = null) }
        viewModelScope.launch {
            try {
                api.delete(providerId, target.id)
                _state.update { it.copy(deleting = false, toDelete = null, notice = LocNotice(R.string.ploc_deleted, true)) }
                load()
            } catch (c: CancellationException) {
                throw c
            } catch (x: Exception) {
                val msg = if (x is ApiError && x.code == "LOCATION_IN_USE") R.string.ploc_err_in_use else R.string.ploc_delete_error
                _state.update { it.copy(deleting = false, toDelete = null, notice = LocNotice(msg, false)) }
            }
        }
    }
}
