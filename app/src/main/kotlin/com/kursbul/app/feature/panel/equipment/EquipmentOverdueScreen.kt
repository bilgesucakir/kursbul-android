package com.kursbul.app.feature.panel.equipment

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.asPage
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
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
import com.kursbul.core.api.EquipmentLoan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EquipmentOverdueState(
    val loading: Boolean = true,
    val error: ErrorText? = null,
    val loans: List<EquipmentLoan> = emptyList(),
    val page: Int = 0,
    val pages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
)

/** Malzeme › Geciken iadeler (web EquipmentOverdueView): every loan past its expected day; the list grows as the person scrolls. */
class EquipmentOverdueViewModel(private val providerId: String, private val api: EquipmentAdmin) : ViewModel() {
    private val _state = MutableStateFlow(EquipmentOverdueState())
    val state: StateFlow<EquipmentOverdueState> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun refresh() = load()

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (job?.isActive == true || s.page + 1 >= s.pages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        job = viewModelScope.readMore(
            read = { api.overdue(providerId, s.page + 1) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(loans = it.loans.withMore(next.items) { row -> row.id }, page = s.page + 1, pages = next.pages, more = MoreState.IDLE) }
        }
    }

    private fun load() {
        job?.cancel()
        _state.update { it.copy(loading = it.loans.isEmpty(), error = null, more = MoreState.IDLE) }
        job = viewModelScope.launch {
            try {
                val page = readPages(_state.value.page + 1, { row -> row.id }) { n -> api.overdue(providerId, n).asPage() }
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
fun EquipmentOverdueScreen(
    providerId: String,
    canWrite: Boolean,
    refreshKey: Int,
    onBack: () -> Unit,
    onOpenStudent: (String) -> Unit,
    onOpenItem: (String) -> Unit,
    onTakeBack: (itemId: String, loanId: String) -> Unit,
) {
    val vm = appViewModel(key = "equipment-overdue-$providerId") { c, _ -> EquipmentOverdueViewModel(providerId, c.equipmentAdmin) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(refreshKey) { if (refreshKey > 0) vm.refresh() }
    PageFrame(header = { BackTitleRow(stringResource(R.string.peq_overdue_title), onBack) }, quiet = true) {
        val error = state.error
        when {
            state.loading -> LoadingBlock()
            error != null -> ErrorState(title = stringResource(R.string.peq_load_error), detail = error.text(), onRetry = vm::refresh)
            state.loans.isEmpty() -> EmptyState(title = stringResource(R.string.peq_overdue_none), text = "")
            else -> {
                for (l in state.loans) LoanRow(l, canWrite, onOpenStudent, onOpenItem, onTakeBack)
                LoadMore(hasMore = state.page + 1 < state.pages, loaded = state.page, state = state.more, onMore = vm::loadMore)
            }
        }
    }
}

@Composable
private fun LoanRow(l: EquipmentLoan, canWrite: Boolean, onOpenStudent: (String) -> Unit, onOpenItem: (String) -> Unit, onTakeBack: (String, String) -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.surface, KursbulShapes.card).padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Text(
            l.name.ifBlank { stringResource(R.string.pstu_unnamed) },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.primaryText,
            modifier = Modifier.clickable(role = Role.Button) { onOpenStudent(l.studentId) },
        )
        Text(
            stringResource(R.string.peq_overdue_line, l.itemName, l.outstandingQuantity),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.primaryText,
            modifier = Modifier.clickable(role = Role.Button) { onOpenItem(l.itemId) },
        )
        l.expectedBackOn?.let { Text(stringResource(R.string.peq_expected, day(it)), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
        QuietPill(stringResource(R.string.peq_overdue), PillKind.DANGER)
        if (canWrite && l.returnable) SecondaryButton(text = stringResource(R.string.peq_take_back), onClick = { onTakeBack(l.itemId, l.id) }, icon = R.drawable.ic_undo, fill = false)
    }
}
