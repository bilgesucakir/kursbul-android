package com.kursbul.app.feature.panel.applications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ProviderApplications
import com.kursbul.core.api.Providers
import com.kursbul.core.model.CourseSort
import com.kursbul.core.panel.ApplicationSort
import com.kursbul.core.panel.PanelApplicationRules
import com.kursbul.core.panel.ProviderApplicationRow
import com.kursbul.core.panel.StatusFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A course in the Kurs filter. */
data class CourseChoice(val id: String, val name: String)

/** What the Başvurular list shows (web ApplicationList): Durum, Sırala and, on the all-courses list, Kurs; one page of rows. */
data class ApplicationsListState(
    val filter: StatusFilter = PanelApplicationRules.DEFAULT_STATUS,
    val sort: ApplicationSort = PanelApplicationRules.defaultSort(PanelApplicationRules.DEFAULT_STATUS),
    val courseId: String? = null,
    val courses: List<CourseChoice> = emptyList(),
    /** The courses an Excel file can be made of: a draft has no applications. */
    val exportCourses: List<CourseChoice> = emptyList(),
    val items: List<ProviderApplicationRow> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
) {
    /** Anything but the first view: the empty text then says nothing matches instead of "no applications yet". */
    val narrowed: Boolean get() = filter != PanelApplicationRules.DEFAULT_STATUS || courseId != null
}

/**
 * The kurum's applications, for every course or for [oneCourse] (the course's Başvurular tab). Every view is all statuses, newest
 * first, as the web (owner 2026-12-23); Yeni lists the unseen ones oldest first. Pages are 10 rows (LIST_SIZE_PHONE).
 */
class PanelApplicationsViewModel(
    private val providerId: String,
    private val oneCourse: String?,
    private val applications: ProviderApplications,
    private val providers: Providers,
    /** The status the list opens on (Genel bakış opens the waiting seçmeler). */
    start: StatusFilter = PanelApplicationRules.DEFAULT_STATUS,
) : ViewModel() {
    private val _state = MutableStateFlow(ApplicationsListState(filter = start, sort = PanelApplicationRules.defaultSort(start)))
    val state: StateFlow<ApplicationsListState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        if (oneCourse == null) loadCourses()
        load()
    }

    /** A new status starts with its own order (Yeni: oldest first). */
    fun status(filter: StatusFilter) {
        if (filter == _state.value.filter) return
        _state.update { it.copy(filter = filter, sort = PanelApplicationRules.defaultSort(filter), page = 0) }
        load()
    }

    fun sort(sort: ApplicationSort) {
        if (sort == _state.value.sort) return
        _state.update { it.copy(sort = sort, page = 0) }
        load()
    }

    fun course(courseId: String?) {
        if (courseId == _state.value.courseId) return
        _state.update { it.copy(courseId = courseId, page = 0) }
        load()
    }

    fun goTo(page: Int) {
        _state.update { it.copy(page = page) }
        load()
    }

    fun retry() = load()

    fun refresh() = load(pulled = true)

    /** Back from an application: its new status and "seen" show without a spinner. */
    fun onResumed() {
        if (!_state.value.loading) load(quiet = true)
    }

    private fun load(pulled: Boolean = false, quiet: Boolean = false) {
        job?.cancel()
        val s = _state.value
        _state.update { it.copy(loading = !pulled && !quiet, refreshing = pulled, failed = false) }
        job = viewModelScope.launch {
            try {
                val query = PanelApplicationRules.query(s.filter, s.sort, s.courseId, s.page, PAGE_SIZE)
                var page = applications.list(providerId, query, oneCourse)
                if (page.items.isEmpty() && s.page > 0) page = applications.list(providerId, query.copy(page = 0), oneCourse)
                _state.update { it.copy(items = page.items, page = page.page, totalPages = page.totalPages, loading = false, refreshing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, refreshing = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }

    /** The Kurs filter is an extra: when it fails the list still works, only without the choice. */
    private fun loadCourses() {
        viewModelScope.launch {
            try {
                val page = providers.coursePage(providerId, null, CourseSort.NAME_ASC, 0, COURSES_SIZE)
                _state.update {
                    it.copy(
                        courses = page.items.map { c -> CourseChoice(c.id, c.name) },
                        exportCourses = page.items.filter { c -> c.status != "DRAFT" }.map { c -> CourseChoice(c.id, c.name) },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // no course choice
            }
        }
    }

    companion object {
        const val PAGE_SIZE = 10
        const val COURSES_SIZE = 100
    }
}
