package com.kursbul.app.feature.panel.equipment

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.ExcelButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.EquipmentAdmin
import com.kursbul.core.api.EquipmentCreate
import com.kursbul.core.api.EquipmentItem
import com.kursbul.core.api.EquipmentLoan
import com.kursbul.core.panel.DuesRules.Result
import com.kursbul.core.panel.EquipmentRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The equipment pages' API error texts (web `errors`, API doc 34); anything else is the general one. */
@StringRes
internal fun equipmentErrorRes(e: Throwable): Int = when ((e as? ApiError)?.code) {
    "PLAN_FEATURE_NOT_INCLUDED" -> R.string.pstu_err_plan
    "EQUIPMENT_NAME_INVALID" -> R.string.peq_err_name
    "EQUIPMENT_NOTE_INVALID" -> R.string.peq_err_note
    "EQUIPMENT_TOTAL_TOO_LARGE" -> R.string.peq_err_total
    "EQUIPMENT_DATE_INVALID" -> R.string.peq_err_date
    "EQUIPMENT_DUPLICATE_STUDENT" -> R.string.peq_err_duplicate_student
    "EQUIPMENT_COURSE_HAS_NO_STUDENTS" -> R.string.peq_err_course_empty
    "EQUIPMENT_TOO_MANY_STUDENTS" -> R.string.peq_err_too_many
    "EQUIPMENT_DELTA_INVALID" -> R.string.peq_err_delta
    "EQUIPMENT_NOT_FOUND" -> R.string.peq_not_found_title
    "EQUIPMENT_LOAN_NOT_FOUND" -> R.string.peq_err_loan_gone
    "EQUIPMENT_ALREADY_EXISTS" -> R.string.peq_err_exists
    "EQUIPMENT_NOT_AVAILABLE" -> R.string.peq_err_not_available
    "EQUIPMENT_BELOW_OUT" -> R.string.peq_err_below_out
    "EQUIPMENT_HAS_LOANS" -> R.string.peq_has_loans
    "EQUIPMENT_LOAN_NOT_RETURNABLE" -> R.string.peq_err_not_returnable
    "EQUIPMENT_LOAN_ALREADY_RETURNED" -> R.string.peq_err_already_returned
    "EQUIPMENT_RETURN_TOO_MANY" -> R.string.peq_err_return_too_many
    "STALE_VERSION" -> R.string.peq_stale
    "TOO_MANY_REQUESTS" -> R.string.error_rate_limit
    else -> R.string.pset_error
}

@StringRes
internal fun EquipmentRules.QuantityProblem.textRes(): Int = when (this) {
    EquipmentRules.QuantityProblem.REQUIRED -> R.string.peq_v_quantity_required
    EquipmentRules.QuantityProblem.INVALID -> R.string.peq_v_quantity_invalid
    EquipmentRules.QuantityProblem.RANGE -> R.string.peq_v_quantity_range
}

data class EquipmentListState(
    val search: String = "",
    val q: String = "",
    val page: Int = 0,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val items: List<EquipmentItem> = emptyList(),
    val pages: Int = 0,
    val overdue: List<EquipmentLoan> = emptyList(),
    val overdueTotal: Long = 0,
    val adding: Boolean = false,
    val name: String = "",
    val quantity: String = "",
    val note: String = "",
    @StringRes val nameError: Int? = null,
    @StringRes val quantityError: Int? = null,
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
    val createdId: String? = null,
)

/** Kurum › Malzeme (web EquipmentView): the items with Toplam / Öğrencilerde / Depoda, a name search, Malzeme ekle and Geciken iadeler. */
class EquipmentListViewModel(private val providerId: String, private val api: EquipmentAdmin) : ViewModel() {
    private val _state = MutableStateFlow(EquipmentListState())
    val state: StateFlow<EquipmentListState> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun refresh() = load()
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() { _state.update { it.copy(q = it.search.trim(), page = 0) }; load() }
    fun clear() { _state.update { it.copy(search = "", q = "", page = 0) }; load() }
    fun goTo(p: Int) { _state.update { it.copy(page = p) }; load() }

    private fun load() {
        job?.cancel()
        val s = _state.value
        _state.update { it.copy(loading = it.items.isEmpty(), failed = false) }
        job = viewModelScope.launch {
            try {
                val list = async { api.list(providerId, s.q, s.page) }
                val late = async { runCatching { api.overdue(providerId, 0) }.getOrNull() }
                val l = list.await()
                val o = late.await()
                _state.update { it.copy(loading = false, items = l.items, pages = l.pages, overdue = o?.items.orEmpty(), overdueTotal = o?.totalElements ?: 0) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun openAdd(open: Boolean) = _state.update { it.copy(adding = open, name = "", quantity = "", note = "", nameError = null, quantityError = null, error = null) }
    fun name(v: String) = _state.update { it.copy(name = v.take(EquipmentRules.NAME_MAX), nameError = null) }
    fun quantity(v: String) = _state.update { it.copy(quantity = v.take(12), quantityError = null) }
    fun note(v: String) = _state.update { it.copy(note = v.take(EquipmentRules.NOTE_MAX)) }

    fun create() {
        val s = _state.value
        if (s.saving) return
        val nameErr = if (s.name.isBlank()) R.string.peq_v_name_required else null
        val q = EquipmentRules.quantity(s.quantity)
        val qErr = (q as? Result.Bad)?.problem?.textRes()
        if (nameErr != null || qErr != null) {
            _state.update { it.copy(nameError = nameErr, quantityError = qErr) }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val item = api.create(providerId, EquipmentCreate(s.name.trim(), (q as Result.Ok).value, s.note.trim().ifEmpty { null }))
                _state.update { it.copy(saving = false, adding = false, createdId = item.id) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = equipmentErrorRes(e)) }
            }
        }
    }

    fun createdShown() = _state.update { it.copy(createdId = null) }
}

/** [canWrite] is the EQUIPMENT plan feature; [refreshKey] goes up when an item page changed something. */
@Composable
fun EquipmentScreen(providerId: String, canWrite: Boolean, refreshKey: Int, onBack: () -> Unit, onOpen: (String) -> Unit, onImport: () -> Unit) {
    val vm = appViewModel(key = "equipment-$providerId") { c, _ -> EquipmentListViewModel(providerId, c.equipmentAdmin) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LaunchedEffect(refreshKey) { if (refreshKey > 0) vm.refresh() }
    LaunchedEffect(state.createdId) { state.createdId?.let { vm.createdShown(); vm.refresh(); onOpen(it) } }
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_equipment), onBack) }, quiet = true) {
        if (canWrite && !state.adding) ExcelButton(text = stringResource(R.string.pxl_import), onClick = onImport, icon = R.drawable.ic_upload)
        if (!canWrite) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.peq_plan_notice))
        else if (state.adding) AddCard(state, vm)
        else PrimaryButton(text = stringResource(R.string.peq_add), onClick = { vm.openAdd(true) }, icon = R.drawable.ic_plus)
        KursbulTextField(label = stringResource(R.string.peq_search), value = state.search, onValueChange = vm::typing, imeAction = ImeAction.Search, onImeAction = vm::search)
        if (state.q.isNotEmpty()) QuietButton(text = stringResource(R.string.pstu_clear), onClick = vm::clear, icon = R.drawable.ic_x_circle)
        when {
            state.loading -> LoadingBlock()
            state.failed -> ErrorState(title = stringResource(R.string.peq_load_error), detail = "", onRetry = vm::refresh)
            state.items.isEmpty() && state.q.isNotEmpty() -> EmptyState(title = stringResource(R.string.peq_empty_filter_title), text = stringResource(R.string.peq_empty_filter_text))
            state.items.isEmpty() -> EmptyState(title = stringResource(R.string.peq_empty_title), text = stringResource(R.string.peq_empty_text))
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                    state.items.forEach { ItemRow(it, onOpen = { onOpen(it.id) }) }
                }
                if (state.pages > 1) PagerNav(current = state.page + 1, total = state.pages, onPage = { vm.goTo(it - 1) })
            }
        }
        if (state.overdue.isNotEmpty()) {
            PanelGroupCard(title = stringResource(R.string.peq_overdue_title), tone = PanelTone.ART, count = state.overdueTotal.toInt()) {
                for (l in state.overdue) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.field, KursbulShapes.card)
                            .clickable(role = Role.Button, onClick = { onOpen(l.itemId) })
                            .padding(KursbulSpacing.s4),
                    ) {
                        Text(l.name.ifBlank { stringResource(R.string.pstu_unnamed) }, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                        Text(stringResource(R.string.peq_overdue_line, l.itemName, l.outstandingQuantity), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                        l.expectedBackOn?.let { Text(stringResource(R.string.peq_expected, day(it)), style = MaterialTheme.typography.bodyMedium, color = colors.error) }
                    }
                }
            }
        }
        ExportSection(key = "equipment-$providerId", name = stringResource(R.string.pxl_file_equipment), dated = false, folded = false) { equipment(providerId) }
    }
}

@Composable
private fun AddCard(state: EquipmentListState, vm: EquipmentListViewModel) {
    D3Card {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
            Text(stringResource(R.string.peq_add), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
            KursbulTextField(label = stringResource(R.string.peq_name), value = state.name, onValueChange = vm::name, error = state.nameError?.let { stringResource(it) })
            KursbulTextField(
                label = stringResource(R.string.peq_quantity),
                value = state.quantity,
                onValueChange = vm::quantity,
                error = state.quantityError?.let { stringResource(it) },
                keyboardType = KeyboardType.Number,
            )
            KursbulTextField(label = stringResource(R.string.peq_note), value = state.note, onValueChange = vm::note, hint = stringResource(R.string.peq_note_hint), singleLine = false)
            state.error?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
            PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::create, busy = state.saving)
            QuietButton(text = stringResource(R.string.pc_cancel), onClick = { vm.openAdd(false) }, enabled = !state.saving)
        }
    }
}

/** The name, then Toplam · Öğrencilerde · Depoda; "Depoda yok" when none is left in storage. */
@Composable
private fun ItemRow(i: EquipmentItem, onOpen: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, KursbulShapes.card)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(KursbulSpacing.s4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(i.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Text(stringResource(R.string.peq_numbers, i.totalQuantity, i.outQuantity, i.availableQuantity), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        if (i.availableQuantity == 0) Text(stringResource(R.string.peq_none_in_storage), style = MaterialTheme.typography.bodySmall, color = colors.error)
    }
}
