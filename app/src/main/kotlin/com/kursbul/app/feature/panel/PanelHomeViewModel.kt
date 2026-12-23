package com.kursbul.app.feature.panel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.core.api.Providers
import com.kursbul.core.panel.Overview
import com.kursbul.core.panel.OverviewLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The three Genel bakış groups (web OverviewView `GROUPS`). */
enum class OverviewGroup { WAITING, COURSES, PROVIDER }

/** One source of lines (web `Source`): null lines while loading; [failed] when its call failed. */
data class OverviewSource(val group: OverviewGroup, val lines: List<OverviewLine>? = null, val failed: Boolean = false)

/**
 * Genel bakış (web OverviewView, docs/tabs/panel-overview.md): what is waiting, in words, one button per line. The API has no overview
 * call, so each source comes from the list it belongs to and loads on its own; a failed one only says so in its group.
 */
class PanelHomeViewModel(private val providerId: String, private val providers: Providers) : ViewModel() {
    private enum class Name(val group: OverviewGroup) {
        APPLICATIONS(OverviewGroup.WAITING), TRYOUTS(OverviewGroup.WAITING), MESSAGES(OverviewGroup.WAITING),
        COURSES(OverviewGroup.COURSES), LOCATIONS(OverviewGroup.PROVIDER), MEMBERSHIP(OverviewGroup.PROVIDER),
    }

    private val _sources = MutableStateFlow(Name.entries.associateWith { OverviewSource(it.group) })
    private val _state = MutableStateFlow<List<OverviewSource>>(emptyList())
    val state: StateFlow<List<OverviewSource>> = _state.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init {
        load()
    }

    fun refresh() {
        _refreshing.value = true
        load()
    }

    private fun load() {
        Name.entries.forEach { name -> viewModelScope.launch { loadOne(name) } }
    }

    private suspend fun loadOne(name: Name) {
        val result = try {
            OverviewSource(name.group, lines(name))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            OverviewSource(name.group, emptyList(), failed = true)
        }
        _sources.update { it + (name to result) }
        _state.value = _sources.value.values.toList()
        if (_sources.value.values.none { it.lines == null }) _refreshing.value = false
    }

    private suspend fun lines(name: Name): List<OverviewLine> = when (name) {
        Name.APPLICATIONS -> Overview.applications(providers.applications(providerId, unseen = true).totalElements)
        Name.TRYOUTS -> Overview.tryouts(providers.applications(providerId, status = "TRYOUT_PENDING").totalElements)
        Name.MESSAGES -> providers.conversations(providerId, Overview.THREAD_PAGE).let { page -> Overview.messages(page.items.map { it.unreadCount }, page.totalElements) }
        Name.COURSES -> Overview.courses(providers.courses(providerId).items)
        Name.LOCATIONS -> Overview.locations(providers.locations(providerId))
        Name.MEMBERSHIP -> Overview.membership(providers.membership(providerId))
    }
}
