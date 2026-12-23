package com.kursbul.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What a page that loads one thing shows. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data class Ready<T>(val value: T) : LoadState<T>

    /** 404: not public or never existed (the course page and the kurum page answer both the same). */
    data object NotFound : LoadState<Nothing>

    data class Failed(val error: ErrorText) : LoadState<Nothing>
}

/** Loads one value (a public course or kurum) when created, and again on [retry]. Survives rotation. */
class LoadViewModel<T>(private val fetch: suspend () -> T) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<T>>(LoadState.Loading)
    val state: StateFlow<LoadState<T>> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)

    /** True while a pulled reload runs; the page stays on screen meanwhile. */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private var job: Job? = null

    init {
        load()
    }

    fun retry() = load()

    /** Pull to refresh: loads again while the page stays; a failure shows the error page as a first load would. */
    fun refresh() = load(pulled = true)

    private fun load(pulled: Boolean = false) {
        job?.cancel()
        if (pulled) _refreshing.value = true else _state.value = LoadState.Loading
        job = viewModelScope.launch {
            try {
                _state.value = LoadState.Ready(fetch())
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.value = if (e.status == 404) LoadState.NotFound else LoadState.Failed(e.toErrorText())
            } catch (e: ApiException) {
                _state.value = LoadState.Failed(e.toErrorText())
            } finally {
                _refreshing.value = false
            }
        }
    }
}
