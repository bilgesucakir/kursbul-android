package com.kursbul.app.feature.panel.excel

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ExcelFiles
import com.kursbul.core.api.FilePart
import com.kursbul.core.api.ImportCheck
import com.kursbul.core.api.ImportResult
import com.kursbul.core.panel.ExcelRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportState(
    val busy: Boolean = false,
    val templateBusy: Boolean = false,
    val templateSaved: Boolean = false,
    @StringRes val error: Int? = null,
    val check: ImportCheck? = null,
    /** The lines switched to Atla. */
    val skipped: Set<Int> = emptySet(),
    /** The stock moved while the person looked: the rows below are read again. */
    val stockChanged: Boolean = false,
    val result: ImportResult? = null,
)

/** Malzeme › Excel'den yükle (web EquipmentImportView): the API checks the file first; nothing is saved before Evet. */
class ImportViewModel(private val providerId: String, private val api: ExcelFiles) : ViewModel() {
    private val _state = MutableStateFlow(ImportState())
    val state: StateFlow<ImportState> = _state.asStateFlow()
    private var part: FilePart? = null

    fun template(target: SaveTarget, lang: String) {
        if (_state.value.templateBusy) return
        _state.update { it.copy(templateBusy = true, templateSaved = false, error = null) }
        viewModelScope.launch {
            try {
                target.write(api.template(providerId, lang))
                _state.update { it.copy(templateBusy = false, templateSaved = true) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                target.discard()
                _state.update { it.copy(templateBusy = false, error = excelErrorRes(e)) }
            }
        }
    }

    fun picked(lang: String, read: suspend () -> PickedFile) {
        if (_state.value.busy) return
        _state.value = ImportState(busy = true)
        viewModelScope.launch {
            val file = try {
                read()
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.value = ImportState(error = R.string.pxl_unreadable)
                return@launch
            }
            val mime = ExcelRules.mimeType(file.name)
            if (mime == null || file.bytes.size > ExcelRules.MAX_BYTES) {
                _state.value = ImportState(error = if (mime == null) R.string.pxl_bad_type else R.string.pxl_too_big)
                return@launch
            }
            val p = FilePart(file.bytes, mime, file.name)
            part = p
            check(p, lang, stockChanged = false)
        }
    }

    private suspend fun check(p: FilePart, lang: String, stockChanged: Boolean) {
        val keep = if (stockChanged) _state.value.skipped else emptySet()
        try {
            val c = api.check(providerId, p, lang)
            _state.value = ImportState(check = c, stockChanged = stockChanged, skipped = keep + c.rows.filter { it.status != "ERROR" && it.skipped }.map { it.line })
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            _state.value = ImportState(error = excelErrorRes(e, R.string.pxl_check_rate))
        }
    }

    fun skip(line: Int, on: Boolean) = _state.update { it.copy(skipped = if (on) it.skipped + line else it.skipped - line) }

    fun confirm(lang: String) {
        val s = _state.value
        val c = s.check ?: return
        if (s.busy || !ExcelRules.plan(c, s.skipped).canConfirm) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val r = api.confirm(providerId, ExcelRules.confirm(c, s.skipped), lang)
                _state.value = ImportState(result = r)
            } catch (x: CancellationException) {
                throw x
            } catch (e: Exception) {
                val p = part
                if ((e as? ApiError)?.code == "EQUIPMENT_STOCK_CHANGED" && p != null) check(p, lang, stockChanged = true)
                else _state.update { it.copy(busy = false, error = excelErrorRes(e)) }
            }
        }
    }

    fun restart() {
        part = null
        _state.value = ImportState()
    }
}
