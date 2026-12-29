package com.kursbul.app.feature.panel.excel

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.panel.DuesRules
import com.kursbul.core.panel.ExcelRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** What is chosen in an export form; without dates (Malzeme) [from] and [to] are not used. */
data class ExportChoice(val from: String, val to: String, val courseId: String? = null)

data class ExportState(
    val open: Boolean = false,
    val choice: ExportChoice,
    val acknowledged: Boolean = false,
    @StringRes val rangeError: Int? = null,
    @StringRes val ackError: Int? = null,
    val busy: Boolean = false,
    val done: Boolean = false,
    @StringRes val failed: Int? = null,
)

@StringRes
internal fun excelErrorRes(e: Throwable, @StringRes rateLimited: Int = R.string.pxl_rate_limited): Int = when {
    e is ApiError && e.isRateLimited -> rateLimited
    e is ApiError -> when (e.code) {
        "EXPORT_RANGE_INVALID" -> R.string.pxl_range_too_long
        "EXPORT_TOO_LARGE" -> R.string.pxl_too_large
        "PLAN_FEATURE_NOT_INCLUDED" -> R.string.peq_plan_notice
        "EQUIPMENT_FILE_TYPE_INVALID" -> R.string.pxl_bad_type
        "EQUIPMENT_HEADINGS_INVALID" -> R.string.pxl_headings
        "EQUIPMENT_FILE_UNREADABLE" -> R.string.pxl_unreadable
        "EQUIPMENT_FILE_EMPTY", "FILE_REQUIRED" -> R.string.pxl_empty
        "EQUIPMENT_FILE_TOO_LARGE" -> R.string.pxl_too_big
        "EQUIPMENT_TOO_MANY_ROWS" -> R.string.pxl_too_many_rows
        "EQUIPMENT_NOTHING_TO_IMPORT" -> R.string.pxl_nothing
        else -> R.string.error_generic
    }
    e is ApiNetworkException || e is IOException -> R.string.error_network
    else -> R.string.error_generic
}

/** Excel'e aktar (web ExportForm): a date range of at most 366 days, the KVKK tick, then the file goes straight to the chosen place. [needsTick] false: a file without persons (İstatistikler). */
class ExportViewModel(
    private val dated: Boolean,
    private val needsTick: Boolean = true,
    private val fetch: suspend (ExportChoice) -> ByteArray,
) : ViewModel() {
    private val today = DuesRules.today()
    private val _state = MutableStateFlow(ExportState(choice = ExportChoice(today.withDayOfMonth(1).toString(), today.toString())))
    val state: StateFlow<ExportState> = _state.asStateFlow()

    fun toggle() = _state.update { it.copy(open = !it.open, done = false, failed = null) }
    fun choose(change: (ExportChoice) -> ExportChoice) = _state.update { it.copy(choice = change(it.choice), rangeError = null, done = false, failed = null) }
    fun acknowledge(on: Boolean) = _state.update { it.copy(acknowledged = on, ackError = null) }

    /** True when the form can be sent; else the problems are shown. */
    fun ready(): Boolean {
        val s = _state.value
        val range = if (!dated) null else when (ExcelRules.rangeProblem(s.choice.from, s.choice.to)) {
            ExcelRules.RangeProblem.FROM_REQUIRED -> R.string.pxl_from_required
            ExcelRules.RangeProblem.TO_BEFORE_FROM -> R.string.pxl_to_before_from
            ExcelRules.RangeProblem.TOO_LONG -> R.string.pxl_range_too_long
            null -> null
        }
        val ack = if (s.acknowledged || !needsTick) null else R.string.pxl_ack_required
        _state.update { it.copy(rangeError = range, ackError = ack, done = false, failed = null) }
        return range == null && ack == null && !s.busy
    }

    fun save(target: SaveTarget) {
        if (!ready()) {
            viewModelScope.launch { target.discard() }
            return
        }
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                target.write(fetch(_state.value.choice))
                _state.update { it.copy(busy = false, done = true) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                target.discard()
                _state.update { it.copy(busy = false, failed = excelErrorRes(e)) }
            }
        }
    }
}
