package com.kursbul.app.feature.panel.courses

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.Branch
import com.kursbul.core.api.BranchCategory
import com.kursbul.core.api.Providers
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.PanelLocation
import com.kursbul.core.panel.CourseForm
import com.kursbul.core.panel.CourseFormRules
import com.kursbul.core.panel.CourseFormTab
import com.kursbul.core.panel.FormProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ListLoad { IDLE, LOADING, READY, FAILED }

/** A line above the Kaydet button: [text] with an optional [arg] (a tab name), red unless [ok]. */
data class FormNotice(@StringRes val text: Int, val ok: Boolean = false, @StringRes val arg: Int? = null, val withFix: Boolean = false)

data class CourseFormState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    val notFound: Boolean = false,
    val form: CourseForm = CourseForm(),
    /** The saved answers (version left out); the form is dirty while it differs. */
    val baseline: CourseForm = CourseForm(),
    val errors: Map<String, FormProblem> = emptyMap(),
    val attempted: Boolean = false,
    val tab: CourseFormTab = CourseFormTab.INFO,
    val busy: Boolean = false,
    val notice: FormNotice? = null,
    /** After 409 STALE_VERSION: the save was refused; "Son hâlini yükle" is offered. */
    val stale: Boolean = false,
    /** After loading the latest: what the person had typed, to bring back. */
    val mine: CourseForm? = null,
    val branches: List<Branch> = emptyList(),
    val branchCategories: List<BranchCategory> = emptyList(),
    val branchLoad: ListLoad = ListLoad.IDLE,
    val branchError: ErrorText? = null,
    val locations: List<PanelLocation> = emptyList(),
    val locationLoad: ListLoad = ListLoad.LOADING,
    /** Set once: the new course's id (open it) or true for a saved edit (go back). */
    val createdId: String? = null,
    val saved: Boolean = false,
) {
    val dirty: Boolean get() = form.input != baseline.input
}

/**
 * Kurs ekle / Düzenle (web CourseShellView + src/panel/courseForm.ts): one form over the two tabs Bilgiler and Program ve ücret.
 * Kaydet checks everything first (the wrong fields' tab opens), then POSTs a new course as a draft or PUTs the whole course with
 * its version. 409 STALE_VERSION offers the latest version and then the person's own input back.
 */
class CourseFormViewModel(
    private val providerId: String,
    private val courseId: String?,
    private val providers: Providers,
    private val reference: ReferenceCatalog,
) : ViewModel() {
    private val _state = MutableStateFlow(CourseFormState(loading = courseId != null))
    val state: StateFlow<CourseFormState> = _state.asStateFlow()
    private var branchJob: Job? = null

    init {
        loadLocations()
        if (courseId != null) load() else _state.update { it.copy(loading = false) }
    }

    fun retry() = load()

    /** Back from Konumlar: a location added there can be chosen now. */
    fun onResumed() { if (_state.value.locationLoad != ListLoad.LOADING && _state.value.locations.isEmpty()) loadLocations() }

    /** "Vazgeç" on the unsaved changes bar: everything as it was saved. */
    fun discard() {
        val before = _state.value.form.type
        _state.update { it.copy(form = it.baseline.copy(version = it.form.version), errors = emptyMap(), attempted = false, notice = null) }
        if (_state.value.form.type != before) loadBranches(_state.value.form.type)
    }

    private fun load() {
        val id = courseId ?: return
        _state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            try {
                val form = CourseFormRules.fromCourse(providers.course(providerId, id))
                _state.update { it.copy(loading = false, form = form, baseline = form, errors = emptyMap(), attempted = false) }
                loadBranches(form.type)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.update { it.copy(loading = false, notFound = e.status == 404, failed = e.status != 404, loadError = e.toPanelErrorText()) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }

    private fun loadLocations() {
        viewModelScope.launch {
            try {
                val list = providers.locations(providerId)
                _state.update { it.copy(locations = list, locationLoad = ListLoad.READY) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(locationLoad = ListLoad.FAILED) }
            }
        }
    }

    private fun loadBranches(type: CourseType?) {
        branchJob?.cancel()
        if (type == null) {
            _state.update { it.copy(branches = emptyList(), branchLoad = ListLoad.IDLE) }
            return
        }
        _state.update { it.copy(branchLoad = ListLoad.LOADING) }
        branchJob = viewModelScope.launch {
            try {
                // a scope of its own: a failed part lands in the catch below instead of ending the app
                coroutineScope {
                    val groups = async { reference.branchCategories(type) }
                    val list = reference.branches(type)
                    val categories = groups.await()
                    _state.update { it.copy(branches = list, branchCategories = categories, branchLoad = ListLoad.READY) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(branchLoad = ListLoad.FAILED, branchError = e.toPanelErrorText()) }
            }
        }
    }

    fun retryBranches() = loadBranches(_state.value.form.type)

    /** Every change goes through here; after a first Kaydet the marks follow the input. */
    fun edit(change: (CourseForm) -> CourseForm) {
        _state.update { s ->
            val form = change(s.form)
            s.copy(form = form, errors = if (s.attempted) CourseFormRules.validate(form) else s.errors)
        }
    }

    fun changeType(type: CourseType) {
        val before = _state.value.form.type
        edit { CourseFormRules.changeType(it, type) }
        if (before != type) loadBranches(type)
    }

    fun selectTab(tab: CourseFormTab) = _state.update { it.copy(tab = tab) }

    fun save() {
        val s = _state.value
        if (s.busy) return
        val errors = CourseFormRules.validate(s.form)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(attempted = true, errors = errors, notice = null) }
            showErrors(errors)
            return
        }
        _state.update { it.copy(attempted = true, errors = emptyMap(), busy = true, notice = null) }
        viewModelScope.launch {
            try {
                val body = CourseFormRules.toRequest(s.form)
                if (courseId == null) {
                    val created = providers.createCourse(providerId, body)
                    _state.update { it.copy(busy = false, baseline = it.form, createdId = created.id) }
                } else {
                    val fresh = CourseFormRules.fromCourse(providers.updateCourse(providerId, courseId, body))
                    _state.update { it.copy(busy = false, form = fresh, baseline = fresh, stale = false, mine = null, saved = true) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = (e as? ApiError)?.code
                val field = CourseFormRules.fieldForCode(code)
                when {
                    code == "STALE_VERSION" -> _state.update { it.copy(busy = false, stale = true, notice = FormNotice(R.string.pcf_stale)) }
                    field != null -> {
                        val errs = mapOf(field to FormProblem(FormProblem.Code.SERVER, apiCode = code))
                        _state.update { it.copy(busy = false, errors = errs) }
                        showErrors(errs)
                    }
                    else -> _state.update { it.copy(busy = false, notice = FormNotice(refusedText(code))) }
                }
            }
        }
    }

    /** Opens the tab of the first wrong field (unless this tab has one) and says whether the other tab has some too. */
    private fun showErrors(errors: Map<String, FormProblem>) {
        val tabs = errors.keys.map(CourseFormRules::tabOf).toSet()
        var here = _state.value.tab
        if (here !in tabs) here = CourseFormRules.firstTabWithErrors(errors) ?: here
        val other = if (here == CourseFormTab.INFO) CourseFormTab.SCHEDULE else CourseFormTab.INFO
        val notice = if (other in tabs) FormNotice(R.string.pcf_fix_other_tab, arg = other.label(), withFix = true) else FormNotice(R.string.pcf_fix_fields)
        _state.update { it.copy(tab = here, notice = notice) }
    }

    /** "Son hâlini yükle": the latest saved version is shown; what was typed is kept to bring back. */
    fun reloadLatest() {
        val id = courseId ?: return
        val mine = _state.value.form
        viewModelScope.launch {
            try {
                val latest = CourseFormRules.fromCourse(providers.course(providerId, id))
                _state.update {
                    it.copy(
                        form = latest, baseline = latest, errors = emptyMap(), attempted = false, stale = false,
                        mine = mine.takeIf { m -> m.input != latest.input }, notice = FormNotice(R.string.pcf_reloaded, ok = true),
                    )
                }
                if (latest.type != mine.type) loadBranches(latest.type)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(notice = FormNotice(refusedText((e as? ApiError)?.code))) }
            }
        }
    }

    /** Puts the person's own input back on top of the latest version (whose version it keeps). */
    fun restoreMine() {
        val mine = _state.value.mine ?: return
        _state.update { it.copy(form = mine.copy(version = it.form.version), mine = null, notice = FormNotice(R.string.pcf_mine_restored, ok = true)) }
        loadBranches(mine.type)
    }

    fun dropMine() = _state.update { it.copy(mine = null) }

    private fun refusedText(code: String?): Int = when (code) {
        "COURSE_ARCHIVED" -> R.string.pc_archived_note
        "PLAN_LIMIT_REACHED" -> R.string.pc_err_plan
        "MEMBERSHIP_REQUIRED" -> R.string.pc_err_membership
        "COURSE_ON_ADMIN_HOLD" -> R.string.pc_err_hold
        else -> R.string.pc_err_generic
    }
}

fun CourseFormTab.label(): Int = if (this == CourseFormTab.INFO) R.string.pc_tab_info else R.string.pc_tab_schedule
