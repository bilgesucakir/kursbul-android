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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.asPage
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.ExcelButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SegmentedSwitch
import com.kursbul.app.ui.components.optional
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.EquipmentAdmin
import com.kursbul.core.api.EquipmentCreate
import com.kursbul.core.api.EquipmentItem
import com.kursbul.core.api.EquipmentSort
import com.kursbul.core.panel.DuesRules.Result
import com.kursbul.core.panel.EquipmentRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    EquipmentRules.QuantityProblem.TOO_SMALL -> R.string.peq_v_quantity_small
    EquipmentRules.QuantityProblem.TOO_LARGE -> R.string.peq_v_quantity_large
}

data class EquipmentListState(
    val search: String = "",
    val q: String = "",
    val sort: EquipmentSort = EquipmentSort.NAME_ASC,
    val page: Int = 0,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val items: List<EquipmentItem> = emptyList(),
    val pages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val loadError: ErrorText? = null,
    /** The item that already has the typed name: offered to increase instead (web EquipmentNewView). */
    val existing: EquipmentItem? = null,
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
) {
    /** No material at all: nothing to download. */
    val none: Boolean get() = !loading && !failed && q.isEmpty() && items.isEmpty()
}

/** Kurum › Malzeme (web EquipmentView): the items with Toplam / Öğrencilerde / Depoda, a name search, Malzeme ekle and Geciken iadeler. */
class EquipmentListViewModel(private val providerId: String, private val api: EquipmentAdmin) : ViewModel() {
    private val _state = MutableStateFlow(EquipmentListState())
    val state: StateFlow<EquipmentListState> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun refresh() = load()
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() { _state.update { it.copy(q = it.search.trim(), page = 0) }; load() }
    fun sort(s: EquipmentSort) { _state.update { it.copy(sort = s, page = 0) }; load() }
    fun clear() { _state.update { it.copy(search = "", q = "", page = 0) }; load() }

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.page + 1 >= s.pages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { api.list(providerId, s.q, s.page + 1, s.sort) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(items = it.items.withMore(next.items) { row -> row.id }, page = s.page + 1, pages = next.pages, more = MoreState.IDLE) }
        }
    }

    private fun load() {
        job?.cancel()
        val s = _state.value
        _state.update { it.copy(loading = it.items.isEmpty(), failed = false, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                // a scope of its own: a failed part lands in the catch below instead of ending the app
                coroutineScope {
                    val list = async { readPages(s.page + 1, { row -> row.id }) { n -> api.list(providerId, s.q, n, s.sort).asPage() } }
                    val late = async { runCatching { api.overdue(providerId, 0) }.getOrNull() }
                    val l = list.await()
                    val o = late.await()
                    _state.update { it.copy(loading = false, items = l.items, page = l.page, pages = l.totalPages, overdueTotal = o?.totalElements ?: 0) }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }

    fun openAdd(open: Boolean) = _state.update { it.copy(adding = open, name = "", quantity = "", note = "", nameError = null, quantityError = null, error = null, existing = null) }
    fun name(v: String) = _state.update { it.copy(name = v.take(EquipmentRules.NAME_MAX), nameError = null, existing = null) }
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
        _state.update { it.copy(saving = true, error = null, existing = null) }
        viewModelScope.launch {
            try {
                val item = api.create(providerId, EquipmentCreate(s.name.trim(), (q as Result.Ok).value, s.note.trim().ifEmpty { null }))
                _state.update { it.copy(saving = false, adding = false, createdId = item.id) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val same = if ((e as? ApiError)?.code == "EQUIPMENT_ALREADY_EXISTS") sameName(s.name) else null
                _state.update { it.copy(saving = false, existing = same, error = if (same == null) equipmentErrorRes(e) else null) }
            }
        }
    }

    private suspend fun sameName(name: String): EquipmentItem? {
        val key = name.trim().lowercase(TR)
        return runCatching { api.list(providerId, name.trim(), 0).items }.getOrNull()?.firstOrNull { it.name.trim().lowercase(TR) == key }
    }

    fun createdShown() = _state.update { it.copy(createdId = null) }
}

private val TR = java.util.Locale.forLanguageTag("tr")

/** [canWrite] is the EQUIPMENT plan feature; [refreshKey] goes up when an item page changed something. */
@Composable
fun EquipmentScreen(
    providerId: String,
    canWrite: Boolean,
    refreshKey: Int,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onAction: (String, ItemAction) -> Unit,
    onOverdue: () -> Unit,
    onImport: () -> Unit,
    onOpenStudent: (String) -> Unit,
    onTakeBack: (itemId: String, loanId: String) -> Unit,
) {
    val vm = appViewModel(key = "equipment-$providerId") { c, _ -> EquipmentListViewModel(providerId, c.equipmentAdmin) }
    val state by vm.state.collectAsStateWithLifecycle()
    var loans by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(refreshKey) { if (refreshKey > 0) vm.refresh() }
    LaunchedEffect(state.createdId) { state.createdId?.let { vm.createdShown(); vm.refresh(); onOpen(it) } }
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_equipment), onBack) }, quiet = true) {
        if (canWrite && !state.adding) ExcelButton(text = stringResource(R.string.pxl_import), onClick = onImport, icon = R.drawable.ic_upload)
        if (!canWrite) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.peq_plan_notice))
        else if (state.adding) AddCard(state, vm, onIncrease = { id -> vm.openAdd(false); onAction(id, ItemAction.INCREASE) })
        else PrimaryButton(text = stringResource(R.string.peq_add), onClick = { vm.openAdd(true) }, icon = R.drawable.ic_plus)
        // Two lists, one at a time: the switch stands above the filters (web EquipmentView)
        SegmentedSwitch(options = listOf(false to stringResource(R.string.peq_tab_items), true to stringResource(R.string.peq_tab_loans)), selected = loans, onSelect = { loans = it })
        if (loans) {
            EquipmentLoans(providerId, canWrite, refreshKey, onOpenStudent, onOpen, onTakeBack)
        } else {
            // Nothing in the list, nothing to filter (owner 2026-12-27)
            if (state.loading || state.items.isNotEmpty() || state.q.isNotEmpty()) ListTools(
                sorts = EquipmentSort.entries.map { it to stringResource(it.textRes()) },
                sort = state.sort,
                onSort = vm::sort,
                searchLabel = stringResource(R.string.peq_search),
                search = state.search,
                onType = vm::typing,
                onSearch = vm::search,
                narrowed = state.q.isNotEmpty(),
                onClear = vm::clear,
            ) {
                // In the row of Sırala, at the left (owner 2026-12-27)
                if (state.overdueTotal > 0) {
                    QuietPill(
                        text = stringResource(R.string.peq_overdue_count, state.overdueTotal.toInt()),
                        kind = PillKind.DANGER,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onOverdue),
                    )
                }
            }
            when {
                state.loading -> LoadingBlock()
                state.failed -> ErrorState(title = stringResource(R.string.peq_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::refresh)
                state.items.isEmpty() && state.q.isNotEmpty() -> EmptyState(title = stringResource(R.string.peq_empty_filter_title), text = stringResource(R.string.peq_empty_filter_text))
                state.items.isEmpty() -> EmptyState(title = stringResource(R.string.peq_empty_title), text = "")
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                        state.items.forEach { ItemRow(it, canWrite, onOpen = { onOpen(it.id) }, onAction = { a -> onAction(it.id, a) }) }
                    }
                    LoadMore(hasMore = state.page + 1 < state.pages, loaded = state.page, state = state.more, onMore = vm::loadMore)
                }
            }
        }
        ExportSection(key = "equipment-$providerId", name = stringResource(R.string.pxl_file_equipment), dated = false, folded = false, hasData = !state.none) { equipment(providerId) }
    }
}

@Composable
private fun AddCard(state: EquipmentListState, vm: EquipmentListViewModel, onIncrease: (String) -> Unit) {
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
            KursbulTextField(label = optional(stringResource(R.string.peq_note)), value = state.note, onValueChange = vm::note, singleLine = false)
            state.error?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
            state.existing?.let { x ->
                MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.peq_exists, x.name, x.totalQuantity)) {
                    SecondaryButton(text = stringResource(R.string.peq_increase), onClick = { onIncrease(x.id) }, icon = R.drawable.ic_plus, fill = false)
                }
            }
            PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::create, busy = state.saving, icon = R.drawable.ic_check)
            QuietButton(text = stringResource(R.string.pc_cancel), onClick = { vm.openAdd(false) }, enabled = !state.saving)
        }
    }
}

/** The name, the three numbers in their colours (out orange, in storage green, none left red) and the actions (web EquipmentView row). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ItemRow(i: EquipmentItem, canWrite: Boolean, onOpen: () -> Unit, onAction: (ItemAction) -> Unit) {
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            Count(stringResource(R.string.peq_total), i.totalQuantity, colors.ink)
            Count(stringResource(R.string.peq_out), i.outQuantity, if (i.outQuantity > 0) colors.warning else colors.muted)
            Count(stringResource(R.string.peq_available), i.availableQuantity, if (i.availableQuantity > 0) colors.success else colors.error)
        }
        if (canWrite) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                if (i.availableQuantity > 0) SecondaryButton(text = stringResource(R.string.peq_give), onClick = { onAction(ItemAction.GIVE) }, icon = R.drawable.ic_apply, fill = false, compact = true)
                // Who has it is on the item page, with Geri al on every row
                if (i.outQuantity > 0) SecondaryButton(text = stringResource(R.string.peq_take_back), onClick = onOpen, icon = R.drawable.ic_undo, fill = false, compact = true)
                SecondaryButton(text = stringResource(R.string.peq_increase), onClick = { onAction(ItemAction.INCREASE) }, icon = R.drawable.ic_plus, fill = false, compact = true)
            }
        }
    }
}

/** "Depoda 12": the label grey, the number in its colour. */
@Composable
private fun Count(label: String, n: Int, color: androidx.compose.ui.graphics.Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
        Text(n.toString(), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@StringRes
private fun EquipmentSort.textRes(): Int = when (this) {
    EquipmentSort.NAME_ASC -> R.string.sort_name_asc
    EquipmentSort.NAME_DESC -> R.string.sort_name_desc
    EquipmentSort.TOTAL_DESC -> R.string.peq_sort_total_desc
    EquipmentSort.TOTAL_ASC -> R.string.peq_sort_total_asc
}
