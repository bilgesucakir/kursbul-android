package com.kursbul.app.feature.panel.info

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.City
import com.kursbul.core.api.District
import com.kursbul.core.api.FilePart
import com.kursbul.core.api.ProviderAdmin
import com.kursbul.core.api.ProviderDetail
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.api.ServiceArea
import com.kursbul.core.model.ImageRef
import com.kursbul.core.panel.FormProblem
import com.kursbul.core.panel.Hours
import com.kursbul.core.panel.ProviderForms
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A line under a part of the page: [text] in green when [ok], else red. */
data class InfoNotice(@StringRes val text: Int, val ok: Boolean)

data class ProviderInfoState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    val provider: ProviderDetail? = null,
    val form: ProviderForms.Form = ProviderForms.Form(),
    val baseline: ProviderForms.Form = ProviderForms.Form(),
    val errors: Map<String, FormProblem> = emptyMap(),
    val busy: Boolean = false,
    val notice: InfoNotice? = null,
    /** Right after creating or joining the kurum: the line on top of the page. */
    @StringRes val welcome: Int? = null,
    /** 409 STALE_VERSION: someone saved first; "Son halini yükle" is offered. */
    val stale: Boolean = false,
    val logo: ImageRef? = null,
    val logoBusy: Boolean = false,
    val logoNotice: InfoNotice? = null,
    // Hizmet bölgeleri (INDIVIDUAL only)
    val areas: List<ServiceArea> = emptyList(),
    val areasBaseline: List<ServiceArea> = emptyList(),
    val areasBusy: Boolean = false,
    val areasNotice: InfoNotice? = null,
    /** The areas or the list of cities did not load: "Tekrar dene" instead of the choices. */
    val areasLoadError: ErrorText? = null,
    val cities: List<City> = emptyList(),
    val cityId: Int? = null,
    val districts: List<District> = emptyList(),
) {
    val dirty: Boolean get() = form != baseline || areas.map { it.districtId } != areasBaseline.map { it.districtId }
}

/**
 * Kurum › Bilgiler (web ProviderInfoView + src/panel/providerForm.ts): one form, saved whole (a full replace with the version).
 * The logo saves on its own the moment it is picked or removed; Hizmet bölgeleri (bireysel eğitmen) has its own Kaydet.
 */
class ProviderInfoViewModel(
    private val providerId: String,
    private val role: String?,
    private val api: ProviderAdmin,
    private val reference: ReferenceCatalog,
    private val onProviderChanged: () -> Unit,
    @StringRes welcome: Int? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(ProviderInfoState(welcome = welcome))
    val state: StateFlow<ProviderInfoState> = _state.asStateFlow()

    init { load() }

    fun retry() = load()

    private fun load() {
        _state.update { it.copy(loading = it.provider == null, failed = false) }
        viewModelScope.launch {
            try {
                val p = api.get(providerId)
                val form = ProviderForms.fromProvider(p)
                _state.update {
                    it.copy(loading = false, provider = p, form = form, baseline = form, errors = emptyMap(), stale = false, logo = p.logo, notice = null)
                }
                if (p.providerType == com.kursbul.core.model.ProviderType.INDIVIDUAL) loadAreas()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = it.provider == null, loadError = e.toPanelErrorText()) }
            }
        }
    }

    fun edit(change: (ProviderForms.Form) -> ProviderForms.Form) = _state.update {
        val next = change(it.form)
        it.copy(form = next, errors = if (it.errors.isEmpty()) it.errors else ProviderForms.validate(next), notice = null)
    }

    fun editHours(change: (Hours.Form) -> Hours.Form) = edit { it.copy(hours = change(it.hours)) }

    fun addPerson() = edit { if (it.keyPeople.size < ProviderForms.Limits.KEY_PEOPLE) it.copy(keyPeople = it.keyPeople + ProviderForms.Person()) else it }
    fun removePerson(i: Int) = edit { it.copy(keyPeople = it.keyPeople.filterIndexed { j, _ -> j != i }) }
    fun editPerson(i: Int, change: (ProviderForms.Person) -> ProviderForms.Person) =
        edit { f -> f.copy(keyPeople = f.keyPeople.mapIndexed { j, p -> if (j == i) change(p) else p }) }

    fun save() {
        val s = _state.value
        val p = s.provider ?: return
        if (s.busy) return
        val errors = ProviderForms.validate(s.form)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, notice = InfoNotice(R.string.pinfo_fix, false)) }
            return
        }
        _state.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                val saved = api.update(providerId, ProviderForms.request(s.form, p.version, role))
                val form = ProviderForms.fromProvider(saved)
                _state.update { it.copy(busy = false, provider = saved, form = form, baseline = form, errors = emptyMap(), welcome = null, notice = InfoNotice(R.string.pinfo_saved, true)) }
                onProviderChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                val field = ProviderForms.fieldForCode(e.code)
                _state.update {
                    it.copy(
                        busy = false,
                        stale = e.code == "STALE_VERSION",
                        errors = if (field != null) it.errors + (field to FormProblem(FormProblem.Code.SERVER, apiCode = e.code)) else it.errors,
                        notice = InfoNotice(if (e.code == "STALE_VERSION") R.string.pinfo_stale else R.string.pinfo_save_error, false),
                    )
                }
            } catch (_: Exception) {
                _state.update { it.copy(busy = false, notice = InfoNotice(R.string.pinfo_save_error, false)) }
            }
        }
    }

    fun reloadLatest() = load()
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearLogoNotice() = _state.update { it.copy(logoNotice = null) }
    fun clearAreasNotice() = _state.update { it.copy(areasNotice = null) }

    /** After the service areas change, only the "incomplete" box may change: the form keeps what is typed. */
    private suspend fun refreshCompleteness() {
        runCatching { api.get(providerId) }.getOrNull()?.let { p -> _state.update { s -> s.copy(provider = s.provider?.copy(completeness = p.completeness, version = p.version)) } }
    }

    /** [bytes] already checked: JPEG or PNG, at most 10 MB. */
    fun uploadLogo(bytes: ByteArray, mimeType: String) {
        if (_state.value.logoBusy) return
        _state.update { it.copy(logoBusy = true, logoNotice = null) }
        viewModelScope.launch {
            try {
                val ext = if (mimeType == "image/png") "png" else "jpg"
                val img = api.uploadLogo(providerId, FilePart(bytes, mimeType, "logo.$ext"))
                _state.update { it.copy(logoBusy = false, logo = img, logoNotice = InfoNotice(R.string.pinfo_logo_saved, true)) }
                onProviderChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.update { it.copy(logoBusy = false, logoNotice = InfoNotice(imageError(e.code), false)) }
            } catch (_: Exception) {
                _state.update { it.copy(logoBusy = false, logoNotice = InfoNotice(R.string.pinfo_logo_error, false)) }
            }
        }
    }

    fun logoRejected(@StringRes why: Int) = _state.update { it.copy(logoNotice = InfoNotice(why, false)) }

    fun removeLogo() {
        if (_state.value.logoBusy) return
        _state.update { it.copy(logoBusy = true, logoNotice = null) }
        viewModelScope.launch {
            try {
                api.deleteLogo(providerId)
                _state.update { it.copy(logoBusy = false, logo = null, logoNotice = InfoNotice(R.string.pinfo_logo_removed, true)) }
                onProviderChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(logoBusy = false, logoNotice = InfoNotice(R.string.pinfo_logo_error, false)) }
            }
        }
    }

    private fun imageError(code: String?): Int = when (code) {
        "UNSUPPORTED_IMAGE_TYPE" -> R.string.pinfo_logo_type
        "FILE_TOO_LARGE", "PAYLOAD_TOO_LARGE" -> R.string.pinfo_logo_size
        else -> R.string.pinfo_logo_error
    }

    // Hizmet bölgeleri

    fun retryAreas() = loadAreas()

    private fun loadAreas() {
        _state.update { it.copy(areasLoadError = null) }
        viewModelScope.launch {
            try {
                val list = api.serviceAreas(providerId)
                _state.update { it.copy(areas = list, areasBaseline = list) }
                if (_state.value.cities.isEmpty()) {
                    val cities = reference.cities()
                    _state.update { it.copy(cities = cities) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(areasLoadError = e.toPanelErrorText()) }
            }
        }
    }

    fun pickCity(id: Int) {
        _state.update { it.copy(cityId = id, districts = emptyList()) }
        viewModelScope.launch {
            try {
                val list = reference.districts(id)
                _state.update { if (it.cityId == id) it.copy(districts = list) else it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(areasNotice = InfoNotice(R.string.pinfo_areas_load_error, false)) }
            }
        }
    }

    fun addArea(d: District) = _state.update { s ->
        when {
            s.areas.any { it.districtId == d.id } -> s
            s.areas.size >= MAX_AREAS -> s.copy(areasNotice = InfoNotice(R.string.pinfo_areas_max, false))
            else -> {
                val city = s.cities.firstOrNull { it.id == s.cityId }
                s.copy(areas = s.areas + ServiceArea(d.id, d.name, city?.id, city?.name), areasNotice = null)
            }
        }
    }

    fun removeArea(districtId: Int) = _state.update { s -> s.copy(areas = s.areas.filter { it.districtId != districtId }, areasNotice = null) }

    fun saveAreas() {
        val s = _state.value
        if (s.areasBusy) return
        _state.update { it.copy(areasBusy = true, areasNotice = null) }
        viewModelScope.launch {
            try {
                val saved = api.setServiceAreas(providerId, s.areas.map { it.districtId })
                _state.update { it.copy(areasBusy = false, areas = saved, areasBaseline = saved, areasNotice = InfoNotice(R.string.pinfo_areas_saved, true)) }
                refreshCompleteness()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(areasBusy = false, areasNotice = InfoNotice(R.string.pinfo_save_error, false)) }
            }
        }
    }

    private companion object {
        const val MAX_AREAS = 50
    }
}
