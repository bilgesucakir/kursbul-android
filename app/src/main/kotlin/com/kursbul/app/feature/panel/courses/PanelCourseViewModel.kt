package com.kursbul.app.feature.panel.courses

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.PANEL_ERROR_TEXTS
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.model.PanelLocation
import com.kursbul.core.api.Providers
import com.kursbul.core.model.ProviderCourse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The actions of the course header and its menu (web CourseShellView). */
enum class CourseAction { PUBLISH, OPEN_APPS, CLOSE_APPS, UNPUBLISH, ARCHIVE, DUPLICATE, DELETE }

/** A line under the header after an action: done (green) or refused (red), in words. */
data class CourseNotice(@StringRes val text: Int, val ok: Boolean, val arg: Int? = null, val reload: Boolean = false)

data class CourseState(
    val course: ProviderCourse? = null,
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    /** The location of the course as its form names it, and what waits on the Başvurular and Üyeler tabs. */
    val place: PanelLocation? = null,
    val newApplications: Int = 0,
    val pendingJoins: Int = 0,
    val busy: Boolean = false,
    val notice: CourseNotice? = null,
    /** Set after Kopyala (open the copy) or Sil (leave the page). */
    val openCopy: String? = null,
    val deleted: Boolean = false,
)

class PanelCourseViewModel(
    private val providerId: String,
    private val courseId: String,
    private val providers: Providers,
    /** Başlangıç course limit for the PLAN_LIMIT_REACHED text, null when the plan has none. */
    private val courseLimit: Int?,
) : ViewModel() {
    private val _state = MutableStateFlow(CourseState())
    val state: StateFlow<CourseState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _state.update { it.copy(loading = it.course == null, failed = false) }
        viewModelScope.launch {
            try {
                val c = providers.course(providerId, courseId)
                _state.update { it.copy(course = c, loading = false, notFound = false) }
                loadExtras(c)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.update { it.copy(loading = false, notFound = e.status == 404 || e.code == "COURSE_NOT_FOUND", failed = e.status != 404, loadError = e.toPanelErrorText()) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }

    /** The tab numbers and the location name are extras: without them the page is still whole. */
    private suspend fun loadExtras(c: ProviderCourse) {
        extra { providers.courses(providerId).items.firstOrNull { it.id == courseId } }?.let { row ->
            _state.update { it.copy(newApplications = row.newApplicationCount, pendingJoins = row.pendingJoinCount) }
        }
        val place = c.locationId?.let { id -> extra { providers.locations(providerId).firstOrNull { it.id == id } } }
        _state.update { it.copy(place = place) }
    }

    private suspend fun <T> extra(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** "Son hâlini yükle" after someone else changed the course. */
    fun reload() {
        _state.update { it.copy(notice = null) }
        load()
    }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    private var resumedOnce = false

    /** Back from the form (or the app): the course is read again; the first resume is the opening load. */
    fun onResumed() {
        if (!resumedOnce) {
            resumedOnce = true
            return
        }
        load()
    }

    /** A line handed over by the page that sent the person here ("created", "saved", "duplicated"). */
    fun showIncoming(kind: String) {
        val text = when (kind) {
            INCOMING_CREATED -> R.string.pcf_created
            INCOMING_SAVED -> R.string.pcf_saved
            INCOMING_DUPLICATED -> R.string.pc_duplicated
            else -> return
        }
        _state.update { it.copy(notice = CourseNotice(text, ok = true)) }
    }

    companion object {
        const val INCOMING_CREATED = "created"
        const val INCOMING_SAVED = "saved"
        const val INCOMING_DUPLICATED = "duplicated"
    }

    fun run(action: CourseAction) {
        val course = _state.value.course ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            try {
                when (action) {
                    CourseAction.PUBLISH -> providers.publish(providerId, courseId)
                    CourseAction.UNPUBLISH -> providers.unpublish(providerId, courseId)
                    CourseAction.ARCHIVE -> providers.archive(providerId, courseId)
                    CourseAction.OPEN_APPS -> providers.setAccepting(providerId, courseId, true, course.version)
                    CourseAction.CLOSE_APPS -> providers.setAccepting(providerId, courseId, false, course.version)
                    CourseAction.DUPLICATE -> {
                        val copy = providers.duplicate(providerId, courseId)
                        _state.update { it.copy(busy = false, openCopy = copy.id) }
                        return@launch
                    }
                    CourseAction.DELETE -> {
                        providers.deleteCourse(providerId, courseId)
                        _state.update { it.copy(busy = false, deleted = true) }
                        return@launch
                    }
                }
                val fresh = providers.course(providerId, courseId)
                _state.update { it.copy(course = fresh, busy = false, notice = CourseNotice(done(action), ok = true)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, notice = refused(e)) }
            }
        }
    }

    private fun done(action: CourseAction): Int = when (action) {
        CourseAction.PUBLISH -> R.string.pc_published
        CourseAction.UNPUBLISH -> R.string.pc_unpublished
        CourseAction.ARCHIVE -> R.string.pc_archived
        CourseAction.OPEN_APPS -> R.string.pc_apps_opened
        CourseAction.CLOSE_APPS -> R.string.pc_apps_closed_done
        CourseAction.DUPLICATE -> R.string.pc_duplicated
        CourseAction.DELETE -> R.string.pc_deleted
    }

    private fun refused(e: Exception): CourseNotice {
        val code = (e as? ApiError)?.code
        return when (code) {
            "PROVIDER_INCOMPLETE" -> CourseNotice(R.string.pc_err_provider_incomplete, ok = false)
            "COURSE_ON_ADMIN_HOLD" -> CourseNotice(R.string.pc_err_hold, ok = false)
            "INVALID_COURSE_STATE" -> CourseNotice(R.string.pc_err_state, ok = false)
            "COURSE_ARCHIVED" -> CourseNotice(R.string.pc_archived_note, ok = false)
            "COURSE_HAS_APPLICATIONS" -> CourseNotice(R.string.pc_err_has_apps, ok = false)
            "MEMBERSHIP_REQUIRED" -> CourseNotice(R.string.pc_err_membership, ok = false)
            "STALE_VERSION" -> CourseNotice(R.string.pcf_stale, ok = false, reload = true)
            "PLAN_LIMIT_REACHED" ->
                if (courseLimit != null) CourseNotice(R.string.pc_err_plan_starter, ok = false, arg = courseLimit) else CourseNotice(R.string.pc_err_plan, ok = false)
            else -> CourseNotice(PANEL_ERROR_TEXTS[code] ?: R.string.pc_err_generic, ok = false)
        }
    }

    /** The screen opened the copy or left after a delete. */
    fun handled() = _state.update { it.copy(openCopy = null, deleted = false) }
}
