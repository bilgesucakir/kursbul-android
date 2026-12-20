package com.kursbul.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Branch
import com.kursbul.core.api.City
import com.kursbul.core.api.District
import com.kursbul.core.api.Neighborhood
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.model.CourseType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One reference list on its way, ready or failed. */
sealed interface Listed<out T> {
    data object Loading : Listed<Nothing>

    data class Ready<T>(val items: List<T>) : Listed<T>

    data object Failed : Listed<Nothing>
}

data class ReferenceState(
    val cities: Listed<City>? = null,
    val districts: Map<Int, Listed<District>> = emptyMap(),
    val neighborhoods: Map<Int, Listed<Neighborhood>> = emptyMap(),
    val branches: Map<CourseType, Listed<Branch>> = emptyMap(),
)

/**
 * The lists the filter sheet and the course finder pick from (cities, districts, branches; API doc 14). Each is asked for on first use and
 * kept; a failed list is asked for again the next time the screen needs it ([loadCities] and the others are safe to call on every show).
 */
class ReferenceViewModel(private val reference: ReferenceCatalog) : ViewModel() {
    private val _state = MutableStateFlow(ReferenceState())
    val state: StateFlow<ReferenceState> = _state.asStateFlow()

    fun loadCities() {
        if (_state.value.cities is Listed.Loading || _state.value.cities is Listed.Ready) return
        _state.update { it.copy(cities = Listed.Loading) }
        viewModelScope.launch {
            val result = attempt { reference.cities() }
            _state.update { it.copy(cities = result) }
        }
    }

    fun loadDistricts(cityId: Int) {
        val now = _state.value.districts[cityId]
        if (now is Listed.Loading || now is Listed.Ready) return
        _state.update { it.copy(districts = it.districts + (cityId to Listed.Loading)) }
        viewModelScope.launch {
            val result = attempt { reference.districts(cityId) }
            _state.update { it.copy(districts = it.districts + (cityId to result)) }
        }
    }

    fun loadNeighborhoods(districtId: Int) {
        val now = _state.value.neighborhoods[districtId]
        if (now is Listed.Loading || now is Listed.Ready) return
        _state.update { it.copy(neighborhoods = it.neighborhoods + (districtId to Listed.Loading)) }
        viewModelScope.launch {
            val result = attempt { reference.neighborhoods(districtId) }
            _state.update { it.copy(neighborhoods = it.neighborhoods + (districtId to result)) }
        }
    }

    fun loadBranches(type: CourseType) {
        val now = _state.value.branches[type]
        if (now is Listed.Loading || now is Listed.Ready) return
        _state.update { it.copy(branches = it.branches + (type to Listed.Loading)) }
        viewModelScope.launch {
            val result = attempt { reference.branches(type) }
            _state.update { it.copy(branches = it.branches + (type to result)) }
        }
    }

    private suspend fun <T> attempt(load: suspend () -> List<T>): Listed<T> = try {
        Listed.Ready(load())
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        Listed.Failed
    }
}
