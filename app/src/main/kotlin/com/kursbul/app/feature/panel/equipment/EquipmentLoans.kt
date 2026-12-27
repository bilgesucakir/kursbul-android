package com.kursbul.app.feature.panel.equipment

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.asPage
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.readPages
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.EquipmentAdmin
import com.kursbul.core.api.EquipmentItem
import com.kursbul.core.api.EquipmentLoan
import com.kursbul.core.api.EquipmentLoanFilter
import com.kursbul.core.api.EquipmentLoanSort
import com.kursbul.core.api.EquipmentLoanStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EquipmentLoansState(
    val filter: EquipmentLoanFilter = EquipmentLoanFilter(),
    val search: String = "",
    /** The choices of the item filter; without them the search still finds an item. */
    val items: List<EquipmentItem> = emptyList(),
    val loading: Boolean = true,
    val error: ErrorText? = null,
    val loans: List<EquipmentLoan> = emptyList(),
    val page: Int = 0,
    val pages: Int = 0,
    val more: MoreState = MoreState.IDLE,
)

/** Malzeme › Verilenler (web EquipmentLoansTab): who holds what in the whole kurum, with filters that work at once. */
class EquipmentLoansViewModel(private val providerId: String, private val api: EquipmentAdmin) : ViewModel() {
    private val _state = MutableStateFlow(EquipmentLoansState())
    val state: StateFlow<EquipmentLoansState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch {
            try {
                val items = api.choices(providerId)
                _state.update { it.copy(items = items) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                // an extra: the list works without the item filter
            }
        }
    }

    fun refresh() = load()
    fun typing(v: String) = _state.update { it.copy(search = v.take(100)) }
    fun search() = show { it.copy(q = _state.value.search.trim()) }
    fun item(id: String?) = show { it.copy(itemId = id) }
    fun status(s: EquipmentLoanStatus) = show { it.copy(status = s) }
    fun sort(s: EquipmentLoanSort) = show { it.copy(sort = s) }
    fun clear() {
        _state.update { it.copy(search = "") }
        show { EquipmentLoanFilter(sort = it.sort) }
    }

    /** Another choice starts at the top of the list. */
    private fun show(change: (EquipmentLoanFilter) -> EquipmentLoanFilter) {
        _state.update { it.copy(filter = change(it.filter), loans = emptyList(), page = 0, pages = 0) }
        load()
    }

    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.page + 1 >= s.pages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { api.allLoans(providerId, s.filter, s.page + 1) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(loans = it.loans.withMore(next.items) { row -> row.id }, page = s.page + 1, pages = next.pages, more = MoreState.IDLE) }
        }
    }

    private fun load() {
        job?.cancel()
        val s = _state.value
        _state.update { it.copy(loading = it.loans.isEmpty(), error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val page = readPages(s.page + 1, { row -> row.id }) { n -> api.allLoans(providerId, s.filter, n).asPage() }
                _state.update { it.copy(loading = false, loans = page.items, page = page.page, pages = page.totalPages) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toPanelErrorText()) }
            }
        }
    }
}

@Composable
internal fun EquipmentLoans(
    providerId: String,
    canWrite: Boolean,
    refreshKey: Int,
    onOpenStudent: (String) -> Unit,
    onOpenItem: (String) -> Unit,
    onTakeBack: (itemId: String, loanId: String) -> Unit,
) {
    val vm = appViewModel(key = "equipment-loans-$providerId") { c, _ -> EquipmentLoansViewModel(providerId, c.equipmentAdmin) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(refreshKey) { if (refreshKey > 0) vm.refresh() }
    val items = listOf<Pair<String?, String>>(null to stringResource(R.string.peq_all_items)) + state.items.map { it.id to it.name }
    val statuses = EquipmentLoanStatus.entries.map { it to stringResource(it.textRes()) }
    val sorts = EquipmentLoanSort.entries.map { it to stringResource(it.textRes()) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        item(key = "item") { PillDropdown(options = items, selected = state.filter.itemId, onSelect = vm::item) }
        item(key = "status") { PillDropdown(options = statuses, selected = state.filter.status, onSelect = vm::status) }
        item(key = "sort") { PillDropdown(options = sorts, selected = state.filter.sort, onSelect = vm::sort) }
    }
    KursbulTextField(label = stringResource(R.string.peq_loans_search), value = state.search, onValueChange = vm::typing, imeAction = ImeAction.Search, onImeAction = vm::search)
    if (state.filter.narrowed) QuietButton(text = stringResource(R.string.pstu_clear), onClick = vm::clear, icon = R.drawable.ic_x_circle)
    val error = state.error
    when {
        state.loading -> LoadingBlock()
        error != null -> ErrorState(title = stringResource(R.string.peq_load_error), detail = error.text(), onRetry = vm::refresh)
        state.loans.isEmpty() -> EmptyState(title = stringResource(if (state.filter.narrowed) R.string.peq_loans_empty_filter else R.string.peq_loans_empty), text = "")
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
                for (l in state.loans) LoanCard(l, canWrite, onOpenStudent, onOpenItem, onTakeBack)
            }
            LoadMore(hasMore = state.page + 1 < state.pages, loaded = state.page, state = state.more, onMore = vm::loadMore)
        }
    }
}

@Composable
private fun LoanCard(l: EquipmentLoan, canWrite: Boolean, onOpenStudent: (String) -> Unit, onOpenItem: (String) -> Unit, onTakeBack: (String, String) -> Unit) {
    val colors = KursbulTheme.colors
    val open = l.status == "OPEN"
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.surface, KursbulShapes.card).padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Text(
            l.itemName,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.primaryText,
            modifier = Modifier.clickable(role = Role.Button) { onOpenItem(l.itemId) },
        )
        Text(
            l.name.ifBlank { stringResource(R.string.pstu_unnamed) },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.primaryText,
            modifier = Modifier.clickable(role = Role.Button) { onOpenStudent(l.studentId) },
        )
        val count = if (open && l.outstandingQuantity != l.quantity) stringResource(R.string.peq_loans_of_given, l.outstandingQuantity, l.quantity)
        else stringResource(R.string.peq_loans_count, l.quantity)
        Text(count, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        Text(stringResource(R.string.peq_given_line, day(l.givenOn)), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        l.expectedBackOn?.let { Text(stringResource(R.string.peq_expected, day(it)), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
        when {
            l.overdue -> QuietPill(stringResource(R.string.peq_overdue), PillKind.DANGER)
            open -> QuietPill(stringResource(R.string.peq_loan_open), PillKind.WARNING)
            l.status == "RETURNED" -> QuietPill(stringResource(R.string.peq_loan_returned), PillKind.SUCCESS)
            else -> QuietPill(stringResource(R.string.peq_not_returnable), PillKind.NEUTRAL)
        }
        if (canWrite && open) SecondaryButton(text = stringResource(R.string.peq_take_back), onClick = { onTakeBack(l.itemId, l.id) }, icon = R.drawable.ic_undo, fill = false)
    }
}

@StringRes
private fun EquipmentLoanStatus.textRes(): Int = when (this) {
    EquipmentLoanStatus.OPEN -> R.string.peq_loans_open
    EquipmentLoanStatus.LATE -> R.string.peq_loans_late
    EquipmentLoanStatus.CLOSED -> R.string.peq_loans_closed
    EquipmentLoanStatus.ALL -> R.string.peq_loans_all
}

@StringRes
private fun EquipmentLoanSort.textRes(): Int = when (this) {
    EquipmentLoanSort.GIVEN_DESC -> R.string.peq_sort_given_desc
    EquipmentLoanSort.GIVEN_ASC -> R.string.peq_sort_given_asc
    EquipmentLoanSort.EXPECTED_ASC -> R.string.peq_sort_expected_asc
    EquipmentLoanSort.EXPECTED_DESC -> R.string.peq_sort_expected_desc
    EquipmentLoanSort.ITEM_ASC -> R.string.peq_sort_item_asc
    EquipmentLoanSort.ITEM_DESC -> R.string.peq_sort_item_desc
    EquipmentLoanSort.STUDENT_ASC -> R.string.peq_sort_student_asc
    EquipmentLoanSort.STUDENT_DESC -> R.string.peq_sort_student_desc
    EquipmentLoanSort.QUANTITY_DESC -> R.string.peq_sort_quantity_desc
    EquipmentLoanSort.QUANTITY_ASC -> R.string.peq_sort_quantity_asc
}
