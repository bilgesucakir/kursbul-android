package com.kursbul.app.feature.mycourses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Applications
import com.kursbul.core.api.MyCourses
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseAttendance
import com.kursbul.core.model.CourseDues
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.MyCourse
import com.kursbul.core.model.ScheduleSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The parts in the order of the web tabs; Program first and the default. */
enum class SpaceView { PROGRAM, ATTENDANCE, DUES, ANNOUNCEMENTS, EVENTS }

/** A part that loads on its own: waiting, there, or failed. */
sealed interface Part<out T> {
    data object Loading : Part<Nothing>
    data class Ready<T>(val value: T) : Part<T>
    data class Failed(val error: ErrorText) : Part<Nothing>
}

/** What the Program week is drawn from: the public course (lessons and dates) and the course's events (upcoming and past, best effort). */
data class ProgramData(
    val slots: List<ScheduleSlot>,
    val startDate: java.time.LocalDate?,
    val endDate: java.time.LocalDate?,
    val events: List<CourseEvent>,
)

data class CourseSpaceUiState(
    /** The account's rows of this course (two children = two rows); null while the head loads. */
    val rows: List<MyCourse>? = null,
    val headError: ErrorText? = null,
    /** The account is not (or no longer) in this course. */
    val notFound: Boolean = false,
    val view: SpaceView = SpaceView.PROGRAM,
    val pastEvents: Boolean = false,
    val announcements: Part<List<Announcement>> = Part.Loading,
    val events: Part<List<CourseEvent>> = Part.Loading,
    val attendance: Part<CourseAttendance> = Part.Loading,
    val dues: Part<CourseDues> = Part.Loading,
    /** The Program week: the public course and the events placed on it. */
    val schedule: Part<ProgramData> = Part.Loading,
    /** The Monday of the week shown on Program (web ?week=), and today, in Istanbul. */
    val monday: java.time.LocalDate = com.kursbul.core.space.Week.mondayOf(com.kursbul.core.space.Week.today()),
    val today: java.time.LocalDate = com.kursbul.core.space.Week.today(),
    /** Another page of announcements / events exists ("Daha fazla göster", as the web); one is on its way. */
    val announcementsMore: Boolean = false,
    val eventsMore: Boolean = false,
    val more: MoreState = MoreState.IDLE,
    val refreshing: Boolean = false,
    /** Kurstan ayrıl: the dialog is open; the row chosen when there are several. */
    val leaving: Boolean = false,
    val leaveFor: String? = null,
    val busy: Boolean = false,
    val leaveError: ErrorText? = null,
    /** Left the course: the page goes back to Kurslarım. */
    val left: Boolean = false,
    /** The kurum of the public course page, for when the row has no kurum id (web: rows[0].providerId || pub.provider.id). */
    val courseProviderId: String? = null,
    /** The public course card: its ages (or grades) and level for the line under the type pill (web `audience`). */
    val courseCard: com.kursbul.core.model.CourseCard? = null,
) {
    val head: MyCourse? get() = rows?.firstOrNull()

    /** The kurum page the band links to; null = the name is plain text. */
    val providerId: String? get() = head?.providerId?.takeIf { it.isNotBlank() } ?: courseProviderId

    /** Rows that came by an application can be left here; a row the kurum entered itself (ENROLMENT) is left through the kurum (web). */
    val leavable: List<MyCourse> get() = rows.orEmpty().filter { it.source != "ENROLMENT" && it.applicationId != null }

    val hasEnrolment: Boolean get() = rows.orEmpty().any { it.source == "ENROLMENT" }
}

/**
 * The kurs alanı of one course (web MyCourseSpaceView, API doc 20): the head from Kurslarım's own list, then each part when it is first shown
 * (Duyurular, Etkinlikler yaklaşan / geçmiş, Program, Yoklama, Aidat). Announcements and events on screen are marked read once each (a failed
 * mark is harmless). Kurstan ayrıl leaves through the application.
 */
class CourseSpaceViewModel(
    private val accountId: String,
    private val courseId: String,
    private val api: MyCourses,
    private val catalog: PublicCatalog,
    private val applications: Applications,
    /** The tab to open on (a new-event notification opens Etkinlikler, as the web ?view=events). */
    initialView: SpaceView = SpaceView.PROGRAM,
) : ViewModel() {
    private val _state = MutableStateFlow(CourseSpaceUiState(view = initialView))
    val state: StateFlow<CourseSpaceUiState> = _state.asStateFlow()
    private val marked = mutableSetOf<String>()
    private val jobs = mutableMapOf<SpaceView, Job>()
    private var announcementsPage = 0
    private var eventsPage = 0

    init {
        loadHead(pulled = false)
    }

    private fun loadProviderId() {
        viewModelScope.launch {
            try {
                val card = catalog.course(courseId).card
                _state.update { it.copy(courseProviderId = card.provider.id, courseCard = card) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // the name stays plain text
            }
        }
    }

    fun retry() = loadHead(pulled = false)

    fun refresh() = loadHead(pulled = true)

    private fun loadHead(pulled: Boolean) {
        _state.update { if (pulled) it.copy(refreshing = true) else it.copy(headError = null, notFound = false) }
        viewModelScope.launch {
            try {
                val rows = api.courses(accountId).items.filter { it.courseId == courseId }
                if (rows.isEmpty()) {
                    _state.update { it.copy(rows = emptyList(), notFound = true, refreshing = false) }
                    return@launch
                }
                _state.update {
                    it.copy(
                        rows = rows, refreshing = false, headError = null,
                        announcements = Part.Loading, events = Part.Loading, attendance = Part.Loading, dues = Part.Loading, schedule = Part.Loading,
                    )
                }
                loadPart(_state.value.view)
                // Program (the default tab) reads the public course and its kurum; another tab first needs the kurum id on its own
                if (_state.value.courseCard == null && _state.value.view != SpaceView.PROGRAM) loadProviderId()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(headError = if (it.rows == null) e.toErrorText() else null, refreshing = false) }
            }
        }
    }

    fun show(view: SpaceView) {
        _state.update { it.copy(view = view) }
        val s = _state.value
        val needs = when (view) {
            SpaceView.ANNOUNCEMENTS -> s.announcements !is Part.Ready
            SpaceView.EVENTS -> s.events !is Part.Ready
            SpaceView.PROGRAM -> s.schedule !is Part.Ready
            SpaceView.ATTENDANCE -> s.attendance !is Part.Ready
            SpaceView.DUES -> s.dues !is Part.Ready
        }
        if (needs) loadPart(view)
    }

    /** Program: the week before or after ([weeks] = -1 / 1), or back to this week (0). */
    fun goWeek(weeks: Long) {
        _state.update { it.copy(monday = if (weeks == 0L) com.kursbul.core.space.Week.mondayOf(it.today) else it.monday.plusWeeks(weeks)) }
    }

    fun showPast(past: Boolean) {
        if (_state.value.pastEvents == past) return
        _state.update { it.copy(pastEvents = past, events = Part.Loading) }
        loadPart(SpaceView.EVENTS)
    }

    fun retryPart() = loadPart(_state.value.view)

    private fun loadPart(view: SpaceView) {
        if (_state.value.rows.isNullOrEmpty()) return
        jobs[view]?.cancel()
        jobs[view] = viewModelScope.launch {
            try {
                when (view) {
                    SpaceView.ANNOUNCEMENTS -> {
                        _state.update { it.copy(announcements = Part.Loading) }
                        val page = api.announcements(accountId, courseId)
                        announcementsPage = 0
                        val list = page.items
                        _state.update { it.copy(announcements = Part.Ready(list), announcementsMore = page.hasMore) }
                        markRead(list.map { it.id }, announcement = true)
                    }
                    SpaceView.EVENTS -> {
                        _state.update { it.copy(events = Part.Loading) }
                        val page = api.events(accountId, courseId, _state.value.pastEvents)
                        eventsPage = 0
                        val list = page.items
                        _state.update { it.copy(events = Part.Ready(list), eventsMore = page.hasMore) }
                        markRead(list.map { it.id }, announcement = false)
                    }
                    SpaceView.PROGRAM -> {
                        _state.update { it.copy(schedule = Part.Loading) }
                        val card = catalog.course(courseId).card
                        val slots = card.schedule.filter { it.dayOfWeek in 1..7 }
                        // the events on the week and the attendance marks are a bonus: without them the week still shows the lessons
                        val events = runCatching {
                            val up = api.events(accountId, courseId, past = false, page = 0, size = WEEK_EVENTS)
                            val old = api.events(accountId, courseId, past = true, page = 0, size = WEEK_EVENTS)
                            (up.items + old.items).distinctBy { it.id }
                        }.getOrElse { if (it is CancellationException) throw it else emptyList() }
                        _state.update {
                            it.copy(schedule = Part.Ready(ProgramData(slots, card.startDate, card.endDate, events)), courseProviderId = card.provider.id, courseCard = card)
                        }
                        if (_state.value.attendance !is Part.Ready) {
                            runCatching { api.attendance(accountId, courseId) }
                                .onSuccess { a -> _state.update { it.copy(attendance = Part.Ready(a)) } }
                                .onFailure { if (it is CancellationException) throw it }
                        }
                    }
                    SpaceView.ATTENDANCE -> {
                        _state.update { it.copy(attendance = Part.Loading) }
                        val a = api.attendance(accountId, courseId)
                        _state.update { it.copy(attendance = Part.Ready(a)) }
                    }
                    SpaceView.DUES -> {
                        _state.update { it.copy(dues = Part.Loading) }
                        val d = api.dues(accountId, courseId)
                        _state.update { it.copy(dues = Part.Ready(d)) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val failed = Part.Failed(e.toErrorText())
                _state.update {
                    when (view) {
                        SpaceView.ANNOUNCEMENTS -> it.copy(announcements = failed)
                        SpaceView.EVENTS -> it.copy(events = failed)
                        SpaceView.PROGRAM -> it.copy(schedule = failed)
                        SpaceView.ATTENDANCE -> it.copy(attendance = failed)
                        SpaceView.DUES -> it.copy(dues = failed)
                    }
                }
            }
        }
    }

    /** "Daha fazla göster": the next page of the list on screen, added under it. */
    fun loadMore() {
        val s = _state.value
        if (s.more == MoreState.LOADING) return
        val view = s.view
        if (view != SpaceView.ANNOUNCEMENTS && view != SpaceView.EVENTS) return
        _state.update { it.copy(more = MoreState.LOADING) }
        viewModelScope.launch {
            try {
                if (view == SpaceView.ANNOUNCEMENTS) {
                    val now = (s.announcements as? Part.Ready)?.value ?: return@launch
                    val page = api.announcements(accountId, courseId, page = announcementsPage + 1)
                    announcementsPage++
                    _state.update { it.copy(announcements = Part.Ready(now + page.items.filter { n -> now.none { it.id == n.id } }), announcementsMore = page.hasMore) }
                    markRead(page.items.map { it.id }, announcement = true)
                } else {
                    val now = (s.events as? Part.Ready)?.value ?: return@launch
                    val page = api.events(accountId, courseId, s.pastEvents, page = eventsPage + 1)
                    eventsPage++
                    _state.update { it.copy(events = Part.Ready(now + page.items.filter { n -> now.none { it.id == n.id } }), eventsMore = page.hasMore) }
                    markRead(page.items.map { it.id }, announcement = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(more = MoreState.FAILED) }
            } finally {
                _state.update { if (it.more == MoreState.LOADING) it.copy(more = MoreState.IDLE) else it }
            }
        }
    }

    private fun markRead(ids: List<String>, announcement: Boolean) {
        for (id in ids) {
            val key = (if (announcement) "a:" else "e:") + id
            if (!marked.add(key)) continue
            viewModelScope.launch {
                try {
                    if (announcement) api.markAnnouncementRead(accountId, courseId, id) else api.markEventRead(accountId, courseId, id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiException) {
                    // a missed mark is harmless; nothing to tell the person
                }
            }
        }
    }

    fun askLeave() = _state.update { it.copy(leaving = true, leaveFor = it.leavable.singleOrNull()?.applicationId, leaveError = null) }

    fun chooseLeave(applicationId: String) = _state.update { it.copy(leaveFor = applicationId) }

    fun dismissLeave() = _state.update { if (it.busy) it else it.copy(leaving = false) }

    fun leave() {
        val id = _state.value.leaveFor ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, leaveError = null) }
        viewModelScope.launch {
            try {
                applications.leave(accountId, id)
                _state.update { it.copy(busy = false, leaving = false, left = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, leaveError = e.toErrorText()) }
            }
        }
    }

    private companion object {
        /** Events read for the week, upcoming and past (web: size 100 each). */
        const val WEEK_EVENTS = 100
    }
}
