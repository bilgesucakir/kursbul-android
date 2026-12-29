package com.kursbul.app.feature.panel.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.Providers
import com.kursbul.core.api.Stats
import com.kursbul.core.model.ApplicationStats
import com.kursbul.core.model.DemandStats
import com.kursbul.core.model.FunnelStats
import com.kursbul.core.model.OverviewStats
import com.kursbul.core.model.WhoApplies
import com.kursbul.core.panel.StatsCards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** One part of the screen: each loads on its own, so one failing never hides the others (web useSection). */
sealed interface Part<out T> {
    data object Loading : Part<Nothing>

    /** Not in the plan: left out by [PanelStatsViewModel] when the membership says so, or 403 PLAN_FEATURE_NOT_INCLUDED. */
    data object Locked : Part<Nothing>

    data object Failed : Part<Nothing>

    data class Ready<T>(val data: T) : Part<T>
}

val <T> Part<T>.data: T? get() = (this as? Part.Ready<T>)?.data

data class StatsCourse(val id: String, val name: String)

data class StatsState(
    val days: Int = StatsCards.DEFAULT_PERIOD,
    val courseId: String? = null,
    val courses: List<StatsCourse> = emptyList(),
    /** Nothing was ever published: no numbers, nothing to download. */
    val noCourses: Boolean = false,
    val funnel: Part<FunnelStats> = Part.Loading,
    val overview: Part<OverviewStats> = Part.Loading,
    val applications: Part<ApplicationStats> = Part.Loading,
    val who: Part<WhoApplies> = Part.Loading,
    val demand: Part<DemandStats> = Part.Loading,
    val refreshing: Boolean = false,
    /** Why the last part that failed did not load. */
    val loadError: ErrorText? = null,
)

/**
 * İstatistikler (web StatsView): the period and course, and the five stats parts of API doc 22. [funnelHidden] and [demandHidden]
 * come from the plan (Başlangıç has neither): those parts are not asked for at all.
 */
class PanelStatsViewModel(
    private val providerId: String,
    private val stats: Stats,
    private val providers: Providers,
    private val funnelHidden: Boolean,
    private val demandHidden: Boolean,
    private val today: () -> LocalDate = { LocalDate.now(ZoneId.of("Europe/Istanbul")) },
) : ViewModel() {
    private val _state = MutableStateFlow(StatsState())
    val state: StateFlow<StatsState> = _state.asStateFlow()
    private val jobs = mutableListOf<Job>()

    init {
        loadCourses()
        load()
    }

    fun period(days: Int) {
        if (days == _state.value.days) return
        _state.update { it.copy(days = days) }
        load()
    }

    fun course(id: String?) {
        if (id == _state.value.courseId) return
        _state.update { it.copy(courseId = id) }
        load()
    }

    fun retry() = load()

    fun refresh() = load(pulled = true)

    /** Drafts have no numbers, so they are not offered (web). */
    private fun loadCourses() {
        viewModelScope.launch {
            val list = guard { providers.courses(providerId).items } ?: return@launch
            val courses = list.filter { it.status != "DRAFT" }.map { StatsCourse(it.id, it.name) }.sortedBy { it.name }
            _state.update { it.copy(courses = courses, noCourses = courses.isEmpty()) }
        }
    }

    private fun load(pulled: Boolean = false) {
        jobs.forEach { it.cancel() }
        jobs.clear()
        val s = _state.value
        val q = StatsCards.query(s.days, today(), s.courseId)
        val granularity = StatsCards.granularity(s.days)
        _state.update {
            it.copy(
                refreshing = pulled,
                funnel = if (funnelHidden) Part.Locked else if (pulled) it.funnel else Part.Loading,
                overview = if (pulled) it.overview else Part.Loading,
                applications = if (pulled) it.applications else Part.Loading,
                who = if (pulled) it.who else Part.Loading,
                demand = if (demandHidden) Part.Locked else if (pulled) it.demand else Part.Loading,
            )
        }
        if (!funnelHidden) part({ stats.funnel(providerId, q, granularity) }) { p -> copy(funnel = p) }
        part({ stats.overview(providerId, q) }) { p -> copy(overview = p) }
        part({ stats.applications(providerId, q) }) { p -> copy(applications = p) }
        part({ stats.whoApplies(providerId, q) }) { p -> copy(who = p) }
        if (!demandHidden) part({ stats.demand(providerId, q.copy(courseId = null)) }) { p -> copy(demand = p) }
    }

    private fun <T> part(call: suspend () -> T, set: StatsState.(Part<T>) -> StatsState) {
        jobs += viewModelScope.launch {
            val result: Part<T> = try {
                Part.Ready(call())
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (e.status == 403 && e.code == "PLAN_FEATURE_NOT_INCLUDED") Part.Locked else failed(e)
            } catch (e: Exception) {
                failed(e)
            }
            _state.update { it.set(result).copy(refreshing = false) }
        }
    }

    private fun failed(e: Exception): Part<Nothing> {
        _state.update { it.copy(loadError = e.toPanelErrorText()) }
        return Part.Failed
    }

    private suspend fun <T> guard(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
