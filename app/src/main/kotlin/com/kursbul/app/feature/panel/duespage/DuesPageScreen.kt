package com.kursbul.app.feature.panel.duespage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.panel.dues.periodWords
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.search.PriceFormat
import com.kursbul.app.feature.search.priceUnits
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.DuesOverview
import com.kursbul.core.api.DuesStatusRow
import com.kursbul.core.api.DuesTotals
import com.kursbul.core.api.Providers
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.panel.DuesRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PaidFilter { ALL, PAID, OVERDUE }

data class DuesPageState(
    val filter: PaidFilter = PaidFilter.ALL,
    val statusCourse: String? = null,
    val page: Int = 0,
    val statusLoading: Boolean = true,
    val statusFailed: Boolean = false,
    val rows: List<DuesStatusRow> = emptyList(),
    val pages: Int = 0,
    val from: String = DuesRules.today().withDayOfYear(1).toString(),
    val to: String = DuesRules.today().toString(),
    val totalsCourse: String? = null,
    val totalsLoading: Boolean = true,
    val totalsFailed: Boolean = false,
    val rangeBad: Boolean = false,
    val totals: DuesTotals? = null,
    val courses: List<PanelCourse>? = null,
)

/**
 * Kurum › Aidat (web DuesView): Ödeme durumu (each student and course: up to which day it is paid, and Gecikti when this period has
 * no record), the totals of the records by period and by course for a date range, and the paid courses (each opens its course,
 * where the Aidat tab records). Reads only, open on every plan. The Excel file stays on the web.
 */
class DuesPageViewModel(private val providerId: String, private val api: DuesOverview, private val providers: Providers) : ViewModel() {
    private val _state = MutableStateFlow(DuesPageState())
    val state: StateFlow<DuesPageState> = _state.asStateFlow()
    private var statusJob: Job? = null

    init {
        loadStatus()
        loadTotals()
        viewModelScope.launch {
            val c = runCatching { providers.courses(providerId).items.filter { it.status != "ARCHIVED" && !it.free && it.billingPeriod != null } }.getOrNull()
            _state.update { it.copy(courses = c.orEmpty()) }
        }
    }

    fun filter(f: PaidFilter) { _state.update { it.copy(filter = f, page = 0) }; loadStatus() }
    fun statusCourse(id: String?) { _state.update { it.copy(statusCourse = id, page = 0) }; loadStatus() }
    fun goTo(p: Int) { _state.update { it.copy(page = p) }; loadStatus() }
    fun retryStatus() = loadStatus()

    private fun loadStatus() {
        statusJob?.cancel()
        val s = _state.value
        _state.update { it.copy(statusLoading = true, statusFailed = false) }
        statusJob = viewModelScope.launch {
            try {
                val res = api.status(providerId, s.statusCourse, s.filter == PaidFilter.OVERDUE, s.page)
                // The API filters only the overdue ones; "Zamanında ödenenler" is the rest, filtered here (as the web).
                val rows = if (s.filter == PaidFilter.PAID) res.items.filter { it.overdue != true } else res.items
                _state.update { it.copy(statusLoading = false, rows = rows, pages = res.totalPages) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { it.copy(statusLoading = false, statusFailed = true) }
            }
        }
    }

    fun from(v: String) = _state.update { it.copy(from = v, rangeBad = false) }
    fun to(v: String) = _state.update { it.copy(to = v, rangeBad = false) }
    fun totalsCourse(id: String?) { _state.update { it.copy(totalsCourse = id) }; loadTotals() }

    fun loadTotals() {
        val s = _state.value
        if (s.from.isEmpty() || s.to.isEmpty() || s.from > s.to) {
            _state.update { it.copy(rangeBad = true) }
            return
        }
        _state.update { it.copy(totalsLoading = true, totalsFailed = false) }
        viewModelScope.launch {
            try {
                val t = api.totals(providerId, s.from, s.to, s.totalsCourse)
                _state.update { it.copy(totalsLoading = false, totals = t) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { it.copy(totalsLoading = false, totalsFailed = true) }
            }
        }
    }
}

@Composable
fun DuesPageScreen(providerId: String, onBack: () -> Unit, onOpenCourse: (String) -> Unit) {
    val vm = appViewModel(key = "dues-page-$providerId") { c, _ -> DuesPageViewModel(providerId, c.duesOverview, c.providers) }
    val state by vm.state.collectAsStateWithLifecycle()
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_dues), onBack) }, quiet = true) {
        ExportSection(key = "dues-$providerId", name = stringResource(R.string.pxl_file_dues)) { c -> dues(providerId, null, c.from, c.to.ifEmpty { null }) }
        StatusCard(state, vm)
        TotalsCard(state, vm)
        CoursesCard(state.courses, onOpenCourse)
    }
}

@Composable
private fun StatusCard(state: DuesPageState, vm: DuesPageViewModel) {
    val colors = KursbulTheme.colors
    PanelGroupCard(title = stringResource(R.string.pdp_status_title), tone = PanelTone.SPORTS) {
        val filters = listOf(
            PaidFilter.ALL to stringResource(R.string.pdp_filter_all),
            PaidFilter.PAID to stringResource(R.string.pdp_filter_paid),
            PaidFilter.OVERDUE to stringResource(R.string.pdp_filter_overdue),
        )
        val courseOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + state.courses.orEmpty().map { it.id to it.name }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            item(key = "f") { PillDropdown(filters, state.filter, vm::filter) }
            if (!state.courses.isNullOrEmpty()) item(key = "c") { PillDropdown(courseOptions, state.statusCourse, vm::statusCourse) }
        }
        when {
            state.statusLoading -> LoadingBlock()
            state.statusFailed -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = "", onRetry = vm::retryStatus)
            state.rows.isEmpty() -> Text(
                stringResource(if (state.filter == PaidFilter.OVERDUE) R.string.pdp_status_empty_overdue else R.string.pdp_status_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) { state.rows.forEach { StatusRow(it) } }
                if (state.pages > 1) PagerNav(current = state.page + 1, total = state.pages, onPage = { vm.goTo(it - 1) })
            }
        }
    }
}

/** Name, course and up to which day it is paid; Gecikti or Ödendi as a pill (none for a one-time price). */
@Composable
private fun StatusRow(r: DuesStatusRow) {
    val colors = KursbulTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Text(r.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            when (r.overdue) {
                true -> StatusPill(text = stringResource(R.string.pdp_overdue), kind = PillKind.DANGER)
                false -> StatusPill(text = stringResource(R.string.pdp_paid), kind = PillKind.SUCCESS)
                null -> Unit
            }
        }
        Text(r.courseName, style = MaterialTheme.typography.bodyMedium, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (r.paidUntil != null) stringResource(R.string.pdp_paid_until, day(r.paidUntil)) else stringResource(R.string.pdp_no_record),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
    }
}

@Composable
private fun TotalsCard(state: DuesPageState, vm: DuesPageViewModel) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    PanelGroupCard(title = stringResource(R.string.pdp_totals_title), tone = PanelTone.ART) {
        DateField(label = stringResource(R.string.pdp_from), value = state.from, onChange = vm::from, invalid = state.rangeBad)
        DateField(label = stringResource(R.string.pdp_to), value = state.to, onChange = vm::to, invalid = state.rangeBad)
        if (state.rangeBad) Text(stringResource(R.string.pdp_range_bad), style = MaterialTheme.typography.bodyMedium, color = colors.error)
        val courseOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + state.courses.orEmpty().map { it.id to it.name }
        if (!state.courses.isNullOrEmpty()) PillDropdown(courseOptions, state.totalsCourse, vm::totalsCourse)
        SecondaryButton(text = stringResource(R.string.pdp_show), onClick = vm::loadTotals, enabled = !state.totalsLoading)
        val t = state.totals
        when {
            state.totalsLoading -> LoadingBlock()
            state.totalsFailed -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = "", onRetry = vm::loadTotals)
            t == null || t.rows.isEmpty() -> Text(stringResource(R.string.pdp_totals_empty), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            else -> {
                for (r in t.rows) Line(periodWords(r.billingPeriod, r.periodStart), r.count, PriceFormat.money(r.total, t.currency, locale))
                Line(stringResource(R.string.pdp_total_row), t.totalCount, PriceFormat.money(t.totalAmount, t.currency, locale), bold = true)
                if (t.courses.isNotEmpty()) {
                    Text(stringResource(R.string.pdp_by_course), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                    for (c in t.courses) Line(c.courseName, c.count, PriceFormat.money(c.total, t.currency, locale))
                }
            }
        }
    }
}

/** One totals line: what, how many records, the sum. */
@Composable
private fun Line(label: String, count: Int, total: String, bold: Boolean = false) {
    val colors = KursbulTheme.colors
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = weight), color = colors.ink, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.pdp_count, count), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        Text(total, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
    }
}

@Composable
private fun CoursesCard(courses: List<PanelCourse>?, onOpen: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val units = priceUnits()
    PanelGroupCard(title = stringResource(R.string.pdp_courses_title), tone = PanelTone.MUSIC, count = courses?.size?.takeIf { it > 0 }) {
        when {
            courses == null -> LoadingBlock()
            courses.isEmpty() -> Text(stringResource(R.string.pdp_courses_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            else -> for (c in courses) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.field, KursbulShapes.card)
                        .clickable(role = Role.Button, onClick = { onOpen(c.id) })
                        .padding(KursbulSpacing.s4),
                ) {
                    Text(c.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.primaryText)
                    c.priceAmount?.let { Text(PriceFormat.withPeriod(it, c.currency, c.billingPeriod, locale, units), style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
                }
            }
        }
    }
}
