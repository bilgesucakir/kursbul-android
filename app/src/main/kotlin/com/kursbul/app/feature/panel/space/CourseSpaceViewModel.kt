package com.kursbul.app.feature.panel.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.core.api.SpaceStaff
import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.panel.SpaceForms
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SpaceView { ANNOUNCEMENTS, EVENTS }

/** Tümü (default: the upcoming ones, then the past ones), Yaklaşan or Geçmiş (web, owner 2026-12-24). */
enum class EventWhen { ALL, UPCOMING, PAST }

/** The open form: a new one (`id` null) or one item being edited in place. */
data class SpaceForm(val view: SpaceView, val id: String?)

/** The item the "silinsin mi?" question is about. */
data class SpaceDelete(val view: SpaceView, val id: String, val title: String)

/** Who has seen an announcement: Tümü, Herkes gördü, Görmeyen var (owner 2026-12-28). */
enum class SeenFilter { ALL, EVERYONE, MISSING }

enum class SpaceNotice { ANNOUNCEMENT_SAVED, ANNOUNCEMENT_DELETED, EVENT_SAVED, EVENT_DELETED }

data class CourseSpaceState(
    val view: SpaceView = SpaceView.ANNOUNCEMENTS,
    val whenFilter: EventWhen = EventWhen.ALL,
    val seen: SeenFilter = SeenFilter.ALL,
    /** The course has an announcement, also when the filter lets none through. */
    val hasAnnouncements: Boolean = false,
    val announcements: List<Announcement> = emptyList(),
    val events: List<CourseEvent> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 1,
    val loading: Boolean = true,
    val more: MoreState = MoreState.IDLE,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    val form: SpaceForm? = null,
    val announcementForm: SpaceForms.AnnouncementValues = SpaceForms.AnnouncementValues(),
    val announcementErrors: Set<SpaceForms.AnnouncementField> = emptySet(),
    val eventForm: SpaceForms.EventValues = SpaceForms.EventValues(),
    val eventErrors: Map<SpaceForms.EventField, SpaceForms.EventProblem> = emptyMap(),
    val busy: Boolean = false,
    val notice: SpaceNotice? = null,
    /** Why the last action did not work; shown in the open form, or above the list. */
    val error: ErrorText? = null,
    /** The item waiting for "Sil" in the dialog. */
    val deleting: SpaceDelete? = null,
) {
    val hasMore: Boolean get() = page + 1 < totalPages
}

/**
 * Course › Kurs alanı on the kurum side (web CourseSpaceTab): Duyurular and Etkinlikler, each a list with add, edit in place and
 * delete. [eventsShown] is false on Başlangıç (COURSE_SPACE_EVENTS): the tab is Duyurular only. [canWrite] is false for an
 * archived course.
 */
class CourseSpaceViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: SpaceStaff,
    val eventsShown: Boolean,
    val canWrite: Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(CourseSpaceState())
    val state: StateFlow<CourseSpaceState> = _state.asStateFlow()
    private var job: Job? = null

    /** Every announcement the seen filter lets through; the pages are cut from it here. */
    private var matches: List<Announcement> = emptyList()

    init { load() }

    fun show(view: SpaceView) {
        if (view == SpaceView.EVENTS && !eventsShown) return
        _state.update { it.copy(view = view, form = null, notice = null, error = null) }
        load()
    }

    fun showWhen(w: EventWhen) {
        _state.update { it.copy(whenFilter = w, form = null, notice = null, error = null) }
        load()
    }

    fun showSeen(seen: SeenFilter) {
        _state.update { it.copy(seen = seen, form = null, notice = null, error = null) }
        load()
    }

    fun retry() = load()
    fun onResumed() { if (!_state.value.loading && _state.value.form == null) load(quiet = true) }

    /** The API cannot filter by who has seen it: every page is read and filtered here. One without a member yet belongs to neither answer. */
    private suspend fun fetchSeen(seen: SeenFilter, page: Int): Triple<List<Announcement>, List<CourseEvent>, Pair<Int, Int>> {
        if (page == 0) {
            val all = mutableListOf<Announcement>()
            var p = 0
            do {
                val got = api.announcements(providerId, courseId, p, READ_ALL)
                all += got.items
                p++
            } while (p < got.totalPages)
            matches = all.filter { a ->
                val audience = a.audienceCount ?: 0
                val read = a.readCount
                audience > 0 && read != null && (read >= audience) == (seen == SeenFilter.EVERYONE)
            }
            _state.update { it.copy(hasAnnouncements = all.isNotEmpty()) }
        }
        return Triple(matches.drop(page * SpaceStaff.SIZE).take(SpaceStaff.SIZE), emptyList(), page to (matches.size + SpaceStaff.SIZE - 1) / SpaceStaff.SIZE)
    }

    private suspend fun fetch(s: CourseSpaceState, page: Int): Triple<List<Announcement>, List<CourseEvent>, Pair<Int, Int>> {
        val w = s.whenFilter
        if (s.view == SpaceView.ANNOUNCEMENTS) {
            if (s.seen != SeenFilter.ALL) return fetchSeen(s.seen, page)
            val p = api.announcements(providerId, courseId, page)
            return Triple(p.items, emptyList(), p.page to p.totalPages)
        }
        if (w != EventWhen.ALL) {
            val p = api.events(providerId, courseId, past = w == EventWhen.PAST, page = page)
            return Triple(emptyList(), p.items, p.page to p.totalPages)
        }
        // Tümü: every upcoming one at once (a course has few), then the past ones a page at a time
        val older = api.events(providerId, courseId, past = true, page = page)
        val soon = if (page == 0) api.events(providerId, courseId, past = false, page = 0, size = UPCOMING_ALL).items else emptyList()
        return Triple(emptyList(), soon + older.items, older.page to older.totalPages)
    }

    private fun load(quiet: Boolean = false) {
        job?.cancel()
        val s = _state.value
        if (!quiet) _state.update { it.copy(loading = true, failed = false) }
        job = viewModelScope.launch {
            try {
                val (a, e, pages) = fetch(s, 0)
                val some = if (s.view == SpaceView.ANNOUNCEMENTS && s.seen == SeenFilter.ALL) a.isNotEmpty() else _state.value.hasAnnouncements
                _state.update { it.copy(hasAnnouncements = some, announcements = a, events = e, page = pages.first, totalPages = pages.second, loading = false, failed = false) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = !quiet || it.failed, loadError = e.toPanelErrorText()) }
            }
        }
    }

    fun more() {
        val s = _state.value
        if (s.more == MoreState.LOADING || !s.hasMore) return
        _state.update { it.copy(more = MoreState.LOADING) }
        viewModelScope.launch {
            try {
                val (a, e, pages) = fetch(s, s.page + 1)
                _state.update { it.copy(announcements = it.announcements + a, events = it.events + e, page = pages.first, totalPages = pages.second, more = MoreState.IDLE) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(more = MoreState.FAILED) }
            }
        }
    }

    // ---- forms ----

    fun newItem() {
        val v = _state.value.view
        _state.update {
            it.copy(
                form = SpaceForm(v, null), notice = null, error = null,
                announcementForm = SpaceForms.AnnouncementValues(), announcementErrors = emptySet(),
                eventForm = SpaceForms.EventValues(), eventErrors = emptyMap(),
            )
        }
    }

    fun editAnnouncement(a: Announcement) = _state.update {
        it.copy(form = SpaceForm(SpaceView.ANNOUNCEMENTS, a.id), notice = null, error = null, announcementErrors = emptySet(),
            announcementForm = SpaceForms.AnnouncementValues(a.title, a.body, a.pinned))
    }

    fun editEvent(e: CourseEvent) {
        val start = e.startsAt?.let(SpaceForms::fromInstant)
        val end = e.endsAt?.let(SpaceForms::fromInstant)
        _state.update {
            it.copy(
                form = SpaceForm(SpaceView.EVENTS, e.id), notice = null, error = null, eventErrors = emptyMap(),
                eventForm = SpaceForms.EventValues(
                    title = e.title, startDate = start?.first.orEmpty(), startTime = start?.second.orEmpty(),
                    endDate = end?.first.orEmpty(), endTime = end?.second.orEmpty(),
                    place = e.place.orEmpty(), description = e.description.orEmpty(), link = e.linkUrl.orEmpty(),
                ),
            )
        }
    }

    fun closeForm() = _state.update { it.copy(form = null, error = null) }
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearError() = _state.update { it.copy(error = null) }
    fun editAnnouncementForm(f: SpaceForms.AnnouncementValues) = _state.update { it.copy(announcementForm = f, announcementErrors = emptySet()) }
    fun editEventForm(f: SpaceForms.EventValues) = _state.update { it.copy(eventForm = f, eventErrors = emptyMap()) }

    fun saveAnnouncement() {
        val s = _state.value
        val form = s.form ?: return
        val errors = SpaceForms.check(s.announcementForm)
        if (errors.isNotEmpty()) { _state.update { it.copy(announcementErrors = errors) }; return }
        write(SpaceNotice.ANNOUNCEMENT_SAVED) {
            val body = SpaceForms.request(s.announcementForm)
            if (form.id == null) api.createAnnouncement(providerId, courseId, body) else api.updateAnnouncement(providerId, courseId, form.id, body)
        }
    }

    fun saveEvent() {
        val s = _state.value
        val form = s.form ?: return
        val errors = SpaceForms.check(s.eventForm)
        if (errors.isNotEmpty()) { _state.update { it.copy(eventErrors = errors) }; return }
        write(SpaceNotice.EVENT_SAVED) {
            val body = SpaceForms.request(s.eventForm)
            if (form.id == null) api.createEvent(providerId, courseId, body) else api.updateEvent(providerId, courseId, form.id, body)
        }
    }

    fun askDelete(view: SpaceView, id: String, title: String) = _state.update { it.copy(deleting = SpaceDelete(view, id, title)) }
    fun cancelDelete() = _state.update { it.copy(deleting = null) }

    fun confirmDelete() {
        val (view, id) = _state.value.deleting ?: return
        write(if (view == SpaceView.EVENTS) SpaceNotice.EVENT_DELETED else SpaceNotice.ANNOUNCEMENT_DELETED) {
            if (view == SpaceView.EVENTS) api.deleteEvent(providerId, courseId, id) else api.deleteAnnouncement(providerId, courseId, id)
        }
    }

    private fun write(done: SpaceNotice, call: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null, error = null) }
        viewModelScope.launch {
            try {
                call()
                _state.update { it.copy(busy = false, form = null, deleting = null, notice = done) }
                load(quiet = true)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, deleting = null, error = e.toPanelErrorText()) }
            }
        }
    }

    private companion object {
        const val UPCOMING_ALL = 100
        const val READ_ALL = 100
    }
}
