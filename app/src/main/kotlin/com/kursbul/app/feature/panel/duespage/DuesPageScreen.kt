package com.kursbul.app.feature.panel.duespage

import androidx.annotation.StringRes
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
import com.kursbul.app.feature.panel.ToneTile
import com.kursbul.app.feature.panel.courses.FieldErrorText
import com.kursbul.app.feature.panel.excel.ExportSection
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.dues.day
import com.kursbul.app.feature.panel.dues.periodWords
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.search.PriceFormat
import com.kursbul.app.feature.search.priceUnits
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.readMore
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.withMore
import com.kursbul.core.api.DuesOverview
import com.kursbul.core.api.DuesStatusRow
import com.kursbul.core.api.DuesTotals
import com.kursbul.core.api.Providers
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.panel.DuesRules
import java.time.LocalDate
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
    val statusError: ErrorText? = null,
    val rows: List<DuesStatusRow> = emptyList(),
    val pages: Int = 0,
    /** The next rows, asked for when the end of the list comes on screen. */
    val more: MoreState = MoreState.IDLE,
    val from: String = DuesRules.today().withDayOfYear(1).toString(),
    val to: String = DuesRules.today().toString(),
    val totalsCourse: String? = null,
    val totalsLoading: Boolean = true,
    val totalsFailed: Boolean = false,
    val totalsError: ErrorText? = null,
    @StringRes val rangeError: Int? = null,
    val totals: DuesTotals? = null,
    val courses: List<PanelCourse>? = null,
)

/**
 * Kurum › Aidat (web DuesView): Ödeme durumu (each student and course: up to which day it is paid, and Gecikti when this period has
 * no record), the totals of the records by period and by course for a date range, and the paid courses (each opens its course,
 * where the Aidat tab records). Reads only, open on every plan.
 */
class DuesPageViewModel(private val providerId: String, private val api: DuesOverview, private val providers: Providers) : ViewModel() {
    private val _state = MutableStateFlow(DuesPageState())
    val state: StateFlow<DuesPageState> = _state.asStateFlow()
    private var statusJob: Job? = null

    init {
        loadStatus()
        loadTotals()
        viewModelScope.launch {
            // An archived course stays: its old records are still counted
            val c = runCatching { providers.courses(providerId).items.filter { !it.free && it.billingPeriod != null } }.getOrNull()
            _state.update { it.copy(courses = c.orEmpty()) }
        }
    }

    fun filter(f: PaidFilter) { _state.update { it.copy(filter = f) }; loadStatus() }
    fun statusCourse(id: String?) { _state.update { it.copy(statusCourse = id) }; loadStatus() }
    fun retryStatus() = loadStatus()

    /** The next rows under the ones on screen. */
    fun loadMore() {
        val s = _state.value
        if (statusJob?.isActive == true || s.page + 1 >= s.pages) return
        _state.update { it.copy(more = MoreState.LOADING) }
        statusJob = viewModelScope.readMore(
            read = { readStatus(s, s.page + 1) },
            failed = { _state.update { it.copy(more = MoreState.FAILED) } },
        ) { next ->
            _state.update { it.copy(rows = it.rows.withMore(shown(s.filter, next.items)) { row -> row.studentId to row.courseId }, page = s.page + 1, pages = next.totalPages, more = MoreState.IDLE) }
        }
    }

    private suspend fun readStatus(s: DuesPageState, page: Int) = api.status(providerId, s.statusCourse, s.filter == PaidFilter.OVERDUE, page)

    /** The API filters only the overdue ones; "Zamanında ödenenler" is the rest, filtered here (as the web). */
    private fun shown(filter: PaidFilter, rows: List<DuesStatusRow>) = if (filter == PaidFilter.PAID) rows.filter { it.overdue != true } else rows

    private fun loadStatus() {
        statusJob?.cancel()
        val s = _state.value
        _state.update { it.copy(statusLoading = true, statusFailed = false, page = 0, more = MoreState.IDLE) }
        statusJob = viewModelScope.launch {
            try {
                val res = readStatus(s, 0)
                _state.update { it.copy(statusLoading = false, rows = shown(s.filter, res.items), pages = res.totalPages) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(statusLoading = false, statusFailed = true, statusError = e.toPanelErrorText()) }
            }
        }
    }

    fun from(v: String) = _state.update { it.copy(from = v, rangeError = null) }
    fun to(v: String) = _state.update { it.copy(to = v, rangeError = null) }
    fun totalsCourse(id: String?) { _state.update { it.copy(totalsCourse = id) }; loadTotals() }

    fun loadTotals() {
        val s = _state.value
        val wrong = if (s.from.isEmpty() || s.to.isEmpty()) R.string.pdp_range_required else if (s.from > s.to) R.string.pdp_range_bad else null
        if (wrong != null) {
            _state.update { it.copy(rangeError = wrong) }
            return
        }
        _state.update { it.copy(totalsLoading = true, totalsFailed = false) }
        viewModelScope.launch {
            try {
                val t = api.totals(providerId, s.from, s.to, s.totalsCourse)
                _state.update { it.copy(totalsLoading = false, totals = t) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(totalsLoading = false, totalsFailed = true, totalsError = e.toPanelErrorText()) }
            }
        }
    }
}

@Composable
fun DuesPageScreen(providerId: String, onBack: () -> Unit, onOpenCourse: (String) -> Unit, onOpenStudent: (String) -> Unit) {
    val vm = appViewModel(key = "dues-page-$providerId") { c, _ -> DuesPageViewModel(providerId, c.duesOverview, c.providers) }
    val state by vm.state.collectAsStateWithLifecycle()
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_dues), onBack) }, quiet = true) {
        ExportSection(key = "dues-$providerId", name = stringResource(R.string.pxl_file_dues)) { c -> dues(providerId, null, c.from, c.to.ifEmpty { null }) }
        StatusCard(state, vm, onOpenCourse, onOpenStudent)
        TotalsCard(state, vm, onOpenCourse)
        CoursesCard(state.courses, onOpenCourse)
    }
}

@Composable
private fun StatusCard(state: DuesPageState, vm: DuesPageViewModel, onOpenCourse: (String) -> Unit, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    PanelGroupCard(title = stringResource(R.string.pdp_status_title), tone = PanelTone.ART) {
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
            state.statusFailed -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = state.statusError?.text().orEmpty(), onRetry = vm::retryStatus)
            state.rows.isEmpty() && state.page + 1 >= state.pages -> Text(
                stringResource(if (state.filter == PaidFilter.OVERDUE) R.string.pdp_status_empty_overdue else R.string.pdp_status_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) { state.rows.forEach { StatusRow(it, onOpenCourse, onOpenStudent) } }
                // The totals are under this card, so a button and not by itself
                LoadMore(hasMore = state.page + 1 < state.pages, loaded = state.page, state = state.more, onMore = vm::loadMore, auto = false)
            }
        }
    }
}

/** Name, course and up to which day it is paid; Gecikti or Ödendi as a pill (none for a one-time price). */
@Composable
private fun StatusRow(r: DuesStatusRow, onOpenCourse: (String) -> Unit, onOpenStudent: (String) -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s4),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Text(r.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.primaryText, modifier = Modifier.weight(1f).clickable(role = Role.Button) { onOpenStudent(r.studentId) }.padding(vertical = KursbulSpacing.s2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            when (r.overdue) {
                true -> QuietPill(text = stringResource(R.string.pdp_overdue), kind = PillKind.DANGER)
                false -> QuietPill(text = stringResource(R.string.pdp_paid), kind = PillKind.SUCCESS)
                null -> Unit
            }
        }
        Text(r.courseName, style = MaterialTheme.typography.bodyMedium, color = colors.primaryText, modifier = Modifier.clickable(role = Role.Button) { onOpenCourse(r.courseId) }.padding(vertical = KursbulSpacing.s2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (r.paidUntil != null) stringResource(R.string.pdp_paid_until, day(r.paidUntil)) else stringResource(R.string.pdp_no_record),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
    }
}

@Composable
private fun TotalsCard(state: DuesPageState, vm: DuesPageViewModel, onOpenCourse: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    PanelGroupCard(title = stringResource(R.string.pdp_totals_title), tone = PanelTone.EDUCATION) {
        DateField(label = stringResource(R.string.pdp_from), value = state.from, onChange = vm::from, invalid = state.rangeError != null)
        DateField(label = stringResource(R.string.pdp_to), value = state.to, onChange = vm::to, invalid = state.rangeError != null, min = runCatching { LocalDate.parse(state.from) }.getOrNull())
        state.rangeError?.let { FieldErrorText(stringResource(it)) }
        val courseOptions = listOf<Pair<String?, String>>(null to stringResource(R.string.pap_all_courses)) + state.courses.orEmpty().map { it.id to it.name }
        if (!state.courses.isNullOrEmpty()) PillDropdown(courseOptions, state.totalsCourse, vm::totalsCourse)
        PrimaryButton(text = stringResource(R.string.pdp_show), onClick = vm::loadTotals, enabled = !state.totalsLoading, icon = R.drawable.ic_filter)
        val t = state.totals
        when {
            state.totalsLoading -> LoadingBlock()
            state.totalsFailed -> ErrorState(title = stringResource(R.string.pdu_load_error), detail = state.totalsError?.text().orEmpty(), onRetry = vm::loadTotals)
            t == null || t.rows.isEmpty() -> Text(stringResource(R.string.pdp_totals_empty), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    ToneTile(stringResource(R.string.pdp_records), t.totalCount.toString(), PanelTone.EDUCATION, Modifier.weight(1f))
                    ToneTile(stringResource(R.string.pdp_total_row), PriceFormat.money(t.totalAmount, t.currency, locale), PanelTone.SPORTS, Modifier.weight(1f))
                }
                for (r in t.rows) Line(periodWords(r.billingPeriod, r.periodStart), r.count, PriceFormat.money(r.total, t.currency, locale))
                if (t.courses.isNotEmpty()) {
                    Text(stringResource(R.string.pdp_by_course), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                    for (c in t.courses) Line(c.courseName, c.count, PriceFormat.money(c.total, t.currency, locale), onClick = { onOpenCourse(c.courseId) })
                }
            }
        }
    }
}

/** One totals line: what, how many records, the sum. */
@Composable
private fun Line(label: String, count: Int, total: String, onClick: (() -> Unit)? = null) {
    val colors = KursbulTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = KursbulSpacing.s2) else Modifier)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (onClick != null) colors.primaryText else colors.ink, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.pdp_count, count), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        Text(total, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
    }
}

@Composable
private fun CoursesCard(courses: List<PanelCourse>?, onOpen: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val units = priceUnits()
    PanelGroupCard(title = stringResource(R.string.pdp_courses_title), tone = PanelTone.SPORTS, count = courses?.size?.takeIf { it > 0 }) {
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
