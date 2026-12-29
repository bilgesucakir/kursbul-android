package com.kursbul.app.feature.panel.excel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.AppContainer
import com.kursbul.app.feature.auth.appViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Whether there is anything to download, for a page whose own list cannot tell. Only a sure "nothing" is false: a failed read leaves the button on. */
class HasDataViewModel(private val ask: suspend () -> Boolean) : ViewModel() {
    private val _state = MutableStateFlow(true)
    val state: StateFlow<Boolean> = _state.asStateFlow()
    private var job: Job? = null

    fun check() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = try {
                ask()
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                true
            }
        }
    }
}

/** Asked when the page comes on screen, and again when [refresh] changes. */
@Composable
fun rememberHasData(key: String, refresh: Any? = null, ask: suspend AppContainer.() -> Boolean): Boolean {
    val vm = appViewModel(key = "has-data-$key") { c, _ -> HasDataViewModel { c.ask() } }
    val has by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.check() }
    LaunchedEffect(refresh) { if (refresh != null) vm.check() }
    return has
}

/** Any payment at all, cancelled ones too, of the kurum or of one course: what the Aidat file is made of. */
suspend fun AppContainer.anyPayment(providerId: String, courseId: String?): Boolean =
    duesOverview.records(providerId, courseId, "", "", "", com.kursbul.core.api.DuesRecordSort.PAID_ON_DESC, 0, 1).totalElements > 0
