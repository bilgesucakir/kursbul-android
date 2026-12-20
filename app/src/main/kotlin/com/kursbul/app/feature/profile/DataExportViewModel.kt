package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

data class DataExportState(
    val busy: Boolean = false,
    val done: Boolean = false,
    val failed: ErrorText? = null,
)

/**
 * Verilerim > Verilerimi indir (the web AccountDataView, API doc 17 "Data export"). The person first picks where the file goes (the system
 * save dialog, so the file is not handed to another app), then the JSON is read and written there. The app keeps no copy. A failed read
 * removes the empty file again ([write] / [discard] come from the screen, which knows the Android file).
 */
class DataExportViewModel(
    private val accountId: String,
    private val backend: ProfileBackend,
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {
    private val _state = MutableStateFlow(DataExportState())
    val state: StateFlow<DataExportState> = _state.asStateFlow()

    /** The file name the API gives too: `kursbul-verilerim-YYYY-MM-DD.json`, the date in Istanbul. */
    fun fileName(): String = "kursbul-verilerim-${LocalDate.now(clock.withZone(ISTANBUL))}.json"

    /** "Verilerimi indir" was pressed: the save dialog opens (nothing is read yet). */
    fun starting() = _state.update { it.copy(done = false, failed = null) }

    fun download(write: suspend (String) -> Unit, discard: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, done = false, failed = null) }
        viewModelScope.launch {
            try {
                write(backend.exportData(accountId))
                _state.update { it.copy(busy = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                discardQuietly(discard)
                _state.update { it.copy(busy = false, failed = e.toErrorText()) }
            } catch (e: IOException) {
                discardQuietly(discard)
                _state.update { it.copy(busy = false, failed = ErrorText.Plain(R.string.data_write_failed)) }
            }
        }
    }

    /** Removes the empty file after a failure; a failure to remove it is not worth a second message. */
    private suspend fun discardQuietly(discard: suspend () -> Unit) {
        try {
            discard()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // the empty file stays; the person sees the error about the download itself
        }
    }

    private companion object {
        val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")
    }
}
