package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.account.MAX_INTERESTS
import com.kursbul.core.account.sameSelection
import com.kursbul.core.account.toggleInterest
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.Branch
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.model.CourseType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The five course types in the order of the search pills. */
val INTEREST_TYPES: List<CourseType> = listOf(CourseType.SPORTS, CourseType.ART, CourseType.MUSIC, CourseType.CRAFTS_HOBBIES, CourseType.EDUCATION)

data class InterestsState(
    /** Null until both the branches and the saved interests are read. Branches per type, in [INTEREST_TYPES] order. */
    val groups: Map<CourseType, List<Branch>>? = null,
    val selected: List<Int> = emptyList(),
    val saved: List<Int> = emptyList(),
    val loadError: ErrorText? = null,
    val pickerOpen: Boolean = false,
    val query: String = "",
    /** Groups opened with "+ Daha fazla". */
    val opened: Set<CourseType> = emptySet(),
    /** A 21st tick was refused. */
    val limitHit: Boolean = false,
    val busy: Boolean = false,
    val savedNotice: Boolean = false,
    val failed: ErrorText? = null,
) {
    val changed: Boolean get() = !sameSelection(selected, saved)
    val max: Int get() = MAX_INTERESTS

    /** Every branch by id, to name the chosen ones. */
    val byId: Map<Int, Branch> get() = groups?.values?.flatten()?.associateBy { it.id }.orEmpty()
}

/**
 * İlgi alanları (the web AccountInterestsView, API doc 17 "Branch interests"), USER accounts only. The chosen branches are shown first as one
 * line (or "Henüz ilgi alanı seçmediniz."), with "İlgi alanları ekle". The picker (search, "3 / 20 seçildi", one group per course type) opens from
 * that button and "Bitti" closes it. Sub-branches are not selectable. One Kaydet sends the whole set (an empty set clears it); it stays off
 * while nothing changed, so an unchanged set never calls the API. The branches come from the public reference lists ([catalog]).
 */
class InterestsViewModel(
    private val accountId: String,
    private val backend: ProfileBackend,
    private val catalog: ReferenceCatalog,
) : ViewModel() {
    private val _state = MutableStateFlow(InterestsState())
    val state: StateFlow<InterestsState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loadError = null) }
        viewModelScope.launch {
            try {
                val (groups, chosen) = coroutineScope {
                    val branches = INTEREST_TYPES.map { type -> async { type to catalog.branches(type) } }
                    val interests = async { backend.branchInterests(accountId) }
                    branches.awaitAll().toMap() to interests.await().map { it.id }
                }
                _state.update { it.copy(groups = groups, selected = chosen, saved = chosen) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loadError = e.toErrorText()) }
            }
        }
    }

    fun openPicker() = _state.update { it.copy(pickerOpen = true, savedNotice = false) }

    fun closePicker() = _state.update { it.copy(pickerOpen = false, query = "", limitHit = false, opened = emptySet()) }

    fun openGroup(type: CourseType) = _state.update { it.copy(opened = it.opened + type) }

    fun onQuery(value: String) = _state.update { it.copy(query = value.take(MAX_QUERY)) }

    fun toggle(branchId: Int, on: Boolean) {
        if (_state.value.busy) return
        _state.update {
            val result = toggleInterest(it.selected, branchId, on)
            it.copy(selected = result.ids, limitHit = result.blocked, savedNotice = false, failed = null)
        }
    }

    fun save() {
        val s = _state.value
        if (s.busy || !s.changed) return
        _state.update { it.copy(busy = true, savedNotice = false, failed = null) }
        viewModelScope.launch {
            try {
                val now = backend.setBranchInterests(accountId, s.selected).map { it.id }
                _state.update { it.copy(busy = false, selected = now, saved = now, savedNotice = true, pickerOpen = false, query = "", limitHit = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, failed = e.toErrorText()) }
            }
        }
    }

    private companion object {
        const val MAX_QUERY = 60
    }
}
