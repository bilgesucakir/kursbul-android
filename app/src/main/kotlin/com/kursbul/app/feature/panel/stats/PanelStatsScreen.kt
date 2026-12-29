package com.kursbul.app.feature.panel.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.panel.excel.StatsExport
import com.kursbul.app.ui.components.text
import com.kursbul.core.panel.DuesRules
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.FunnelStats
import com.kursbul.core.panel.StatsCards
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * İstatistikler (web StatsView, docs/mocks/istatistikler-mock.html phone layout, approved 2026-12-23): period chips and the course,
 * four number tiles in a 2×2 grid, then the cards stacked. Every card keeps its title and says "Yeterli veri yok" when there is
 * nothing to draw (owner 2026-12-24). Başlangıç: no funnel cards, no demand card (plan), as on the web.
 */
@Composable
fun PanelStatsScreen(providerId: String, funnelHidden: Boolean, demandHidden: Boolean, pdfHidden: Boolean, onBack: () -> Unit) {
    val vm = appViewModel(key = "panel-stats-$providerId") { c, _ -> PanelStatsViewModel(providerId, c.stats, c.providers, funnelHidden, demandHidden) }
    val state by vm.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val colors = KursbulTheme.colors

    PageFrame(
        header = { BackTitleRow(stringResource(R.string.panel_stats), onBack) },
        quiet = true,
        refreshing = state.refreshing,
        onRefresh = vm::refresh,
    ) {
        val period = StatsCards.query(state.days, DuesRules.today(), null)
        StatsExport(providerId, period.from, period.to, courseChosen = state.courseId != null, pdfHidden = pdfHidden, hasData = !state.noCourses)
        Filters(state, onPeriod = vm::period, onCourse = vm::course)
        if (allFailed(state)) {
            ErrorState(title = stringResource(R.string.st_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
            return@PageFrame
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalLoadError provides state.loadError) { StatsCardsColumn(state, locale, funnelHidden, demandHidden, vm::retry) }
    }
}

@Composable
private fun StatsCardsColumn(state: StatsState, locale: Locale, funnelHidden: Boolean, demandHidden: Boolean, onRetry: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
        Tiles(state, locale)

        val funnel = state.funnel.data
        val accepted = state.applications.data?.total?.acceptedEver
        if (!funnelHidden) {
            StatCard(stringResource(R.string.st_funnel_title), stringResource(R.string.st_funnel_sub), colors.typeEducation, state.funnel, empty = funnel == null || funnel.total.impressions == 0, onRetry = onRetry) {
                FunnelSteps(StatsCards.steps(funnel!!.total, accepted), locale)
            }
            val monthly = funnel?.granularity == "MONTH"
            val points = funnel?.series.orEmpty().map { it.bucketStart to it.numbers.applications }
            StatCard(
                stringResource(if (monthly) R.string.st_monthly_title else R.string.st_weekly_title),
                stringResource(if (monthly) R.string.st_monthly_sub else R.string.st_weekly_sub),
                colors.typeMusic,
                state.funnel,
                empty = points.sumOf { it.second } == 0,
                onRetry = onRetry,
            ) { WeeklyBars(points, monthly, locale) }
        }

        val rows = StatsCards.courseRows(if (funnelHidden) null else funnel?.courses, state.overview.data?.courses)
        StatCard(stringResource(R.string.st_courses_title), stringResource(R.string.st_courses_sub), colors.typeCrafts, state.overview, empty = rows.isEmpty(), onRetry = onRetry) {
            CourseList(rows, showViews = funnel != null, locale)
        }

        val apps = state.applications.data?.total
        val statusSlices = StatsCards.statusSlices(apps?.byStatus.orEmpty())
        StatCard(stringResource(R.string.st_status_title), stringResource(R.string.st_status_sub), colors.typeSports, state.applications, empty = statusSlices.isEmpty(), onRetry = onRetry) {
            Donut(statusSlices.map { DonutPiece(statusLabel(it.key), it.count, it.share, statusColor(it.key)) }, stringResource(R.string.st_status_unit), locale)
            apps?.acceptanceRate?.let {
                Text(stringResource(R.string.st_acceptance, StatsCards.percent(it, locale)), style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = KursbulSpacing.s3))
            }
        }

        WhoCard(state, locale, onRetry = onRetry)

        if (!demandHidden) {
            val d = state.demand.data
            val branches = StatsCards.countRows(d?.topBranches.orEmpty().map { it.name to it.searches })
            val districts = d?.districts.orEmpty().joinToString(", ") { it.name }
            StatCard(
                stringResource(R.string.st_demand_title),
                if (districts.isNotBlank()) stringResource(R.string.st_demand_sub, districts) else stringResource(R.string.st_demand_sub_any),
                colors.typeEducation,
                state.demand,
                empty = StatsCards.nothingToShow(branches),
                onRetry = onRetry,
            ) {
                BarList(branches.map { BarItem(it.range, it.value) }, colors.typeEducation, locale)
                val a = d?.accessibility
                val n = a?.searchesWithDisabilityFilter?.shown
                if (a != null && n != null && n > 0) {
                    val share = a.sharePercent?.let { StatsCards.percent(it / 100, locale) }.orEmpty()
                    Text(stringResource(R.string.st_accessibility, StatsCards.count(n, locale), share), style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = KursbulSpacing.s3))
                }
            }
        }
    }
}

/** Every part that every plan has failed: one message for the page instead of a retry in each card. */
private fun allFailed(s: StatsState): Boolean = listOf(s.overview, s.applications, s.who).all { it == Part.Failed }

// ---- filters

@Composable
private fun Filters(state: StatsState, onPeriod: (Int) -> Unit, onCourse: (String?) -> Unit) {
    val colors = KursbulTheme.colors
    var open by remember { mutableStateOf(false) }
    val chosen = state.courses.firstOrNull { it.id == state.courseId }?.name ?: stringResource(R.string.st_all_courses)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        items(StatsCards.PERIODS, key = { it }) { days ->
            val on = days == state.days
            Text(
                text = stringResource(periodLabel(days)),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (on) colors.onPrimary else colors.muted,
                modifier = Modifier
                    .background(if (on) colors.primary else colors.field, KursbulShapes.pill)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onPeriod(days) })
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
            )
        }
        item(key = "course") {
            Box {
                Text(
                    text = "$chosen ▾",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .background(colors.field, KursbulShapes.pill)
                        .clickable(role = Role.DropdownList, onClick = { open = true })
                        .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
                )
                DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.raised) {
                    CourseOption(stringResource(R.string.st_all_courses), state.courseId == null) { open = false; onCourse(null) }
                    state.courses.forEach { c -> CourseOption(c.name, c.id == state.courseId) { open = false; onCourse(c.id) } }
                }
            }
        }
    }
}

/** The chosen row is soft blue, as in the web's lists. */
@Composable
private fun CourseOption(name: String, on: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    DropdownMenuItem(
        modifier = if (on) Modifier.background(colors.primarySoft) else Modifier,
        text = { Text(name, color = if (on) colors.primaryText else colors.ink) },
        onClick = onClick,
    )
}

private fun periodLabel(days: Int): Int = when (days) {
    7 -> R.string.st_period_7
    90 -> R.string.st_period_90
    365 -> R.string.st_period_365
    else -> R.string.st_period_30
}

// ---- tiles

private data class Tile(val label: Int, val value: Int, val change: StatsCards.Change?)

@Composable
private fun Tiles(state: StatsState, locale: Locale) {
    val f: FunnelStats? = state.funnel.data
    val apps = state.applications.data?.total
    val tiles = buildList {
        if (f != null) {
            add(Tile(R.string.st_kpi_impressions, f.total.impressions, StatsCards.percentChange(f.total.impressions, f.previousTotal.impressions)))
            add(Tile(R.string.st_kpi_page_views, f.total.pageViews, StatsCards.percentChange(f.total.pageViews, f.previousTotal.pageViews)))
            add(Tile(R.string.st_kpi_applications, f.total.applications, StatsCards.countChange(f.total.applications, f.previousTotal.applications)))
        } else if (apps != null) {
            add(Tile(R.string.st_kpi_applications, apps.applications, null))
        }
        if (apps != null) add(Tile(R.string.st_kpi_accepted, apps.acceptedEver, null))
    }
    tiles.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            pair.forEach { TileCard(it, locale, Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun TileCard(t: Tile, locale: Locale, modifier: Modifier) {
    val colors = KursbulTheme.colors
    D3Card(modifier = modifier.fillMaxHeight()) {
        Text(stringResource(t.label), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        Text(StatsCards.count(t.value, locale), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black), color = colors.ink)
        t.change?.let {
            Text(stringResource(R.string.st_vs_previous, it.text), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = if (it.down) colors.error else colors.success)
        }
    }
}

// ---- the card

/** Why a part did not load, for the cards under it. */
private val LocalLoadError = androidx.compose.runtime.staticCompositionLocalOf<com.kursbul.app.ui.ErrorText?> { null }

/** A titled card: the section dot and title, the line under it, then the chart, or the state of its part. */
@Composable
private fun <T> StatCard(title: String, sub: String, accent: Color, part: Part<T>, empty: Boolean, onRetry: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = KursbulTheme.colors
    D3Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Box(Modifier.size(KursbulSpacing.s3).background(accent, KursbulShapes.pill))
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink, modifier = Modifier.semantics { heading() })
        }
        Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.muted, modifier = Modifier.padding(top = KursbulSpacing.s1, bottom = KursbulSpacing.s3))
        when {
            part == Part.Loading -> LoadingBlock()
            part == Part.Failed -> ErrorState(title = stringResource(R.string.st_load_error), detail = LocalLoadError.current?.text().orEmpty(), onRetry = onRetry)
            part == Part.Locked -> Note(stringResource(R.string.st_locked))
            empty -> Note(stringResource(R.string.st_not_enough))
            else -> content()
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)

// ---- Görüntülenme ve başvuru

@Composable
private fun FunnelSteps(steps: List<StatsCards.Step>, locale: Locale) {
    val colors = KursbulTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        steps.forEachIndexed { i, s ->
            if (i > 0) {
                Text(
                    text = s.rate?.let { stringResource(R.string.st_rate, StatsCards.percent(it, locale)) } ?: stringResource(R.string.st_no_rate),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.faint,
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(stepLabel(s.key)), style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                Text(StatsCards.count(s.count, locale), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            }
            Track(s.share, colors.typeEducation, height = 10.dp)
        }
    }
}

private fun stepLabel(k: StatsCards.StepKey): Int = when (k) {
    StatsCards.StepKey.IMPRESSIONS -> R.string.st_kpi_impressions
    StatsCards.StepKey.PAGE_VIEWS -> R.string.st_kpi_page_views
    StatsCards.StepKey.APPLICATIONS -> R.string.st_step_applied
    StatsCards.StepKey.ACCEPTED -> R.string.st_kpi_accepted
}

/** A rounded bar on a grey track, [share] 0 to 1 of the width. */
@Composable
private fun Track(share: Float, color: Color, height: Dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(height).background(KursbulTheme.colors.field, KursbulShapes.pill)) {
        if (share > 0f) Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(color, KursbulShapes.pill))
    }
}

// ---- Haftalık başvurular

private val BAR_AREA = 140.dp
private val BAR_SHAPE = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
private val SWATCH_SHAPE = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)

@Composable
private fun WeeklyBars(points: List<Pair<String, Int>>, monthly: Boolean, locale: Locale) {
    val colors = KursbulTheme.colors
    val max = maxOf(1, points.maxOf { it.second })
    val fmt = remember(locale, monthly) { DateTimeFormatter.ofPattern(if (monthly) "MMM" else "d MMM", locale) }
    // with many bars only every second date fits under them
    val every = if (points.size > 8) 2 else 1
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
        points.forEachIndexed { i, (start, n) ->
            val date = runCatching { LocalDate.parse(start.take(10)).format(fmt) }.getOrDefault(start)
            val a11y = pluralStringResource(R.plurals.st_bar_a11y, n, date, n)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = a11y }) {
                Text(n.toString(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                val h = if (n > 0) maxOf(4.dp, BAR_AREA * (n.toFloat() / max)) else 2.dp
                Box(
                    Modifier
                        .padding(top = KursbulSpacing.s1)
                        .width(28.dp)
                        .height(h)
                        .background(if (i == points.lastIndex) colors.typeMusic else colors.typeEducation, BAR_SHAPE),
                )
                Text(
                    text = if (i % every == (points.lastIndex % every)) date else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.faint,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = KursbulSpacing.s1),
                )
            }
        }
    }
}

// ---- Kurslara göre

@Composable
private fun CourseList(rows: List<StatsCards.CourseRow>, showViews: Boolean, locale: Locale) {
    val colors = KursbulTheme.colors
    var all by remember { mutableStateOf(false) }
    val shown = if (all) rows else rows.take(COURSES_FIRST)
    // the phone mock: name, "views · applications", one bar (views, or applications without the funnel)
    val max = maxOf(1, rows.maxOf { if (showViews) it.views ?: 0 else it.applications })
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
        shown.forEach { r ->
            val views = r.views
            val accepted = r.accepted?.let { StatsCards.count(it, locale) } ?: "–"
            Column(Modifier.fillMaxWidth()) {
                Text(r.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                Text(
                    text = if (showViews && views != null) {
                        stringResource(R.string.st_course_line, StatsCards.count(views, locale), StatsCards.count(r.applications, locale), accepted)
                    } else {
                        stringResource(R.string.st_course_line_plain, StatsCards.count(r.applications, locale), accepted)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    modifier = Modifier.padding(top = KursbulSpacing.s1, bottom = KursbulSpacing.s2),
                )
                val value = if (showViews) views ?: 0 else r.applications
                Track(if (value > 0) maxOf(0.02f, value.toFloat() / max) else 0f, if (showViews) colors.typeEducation else colors.typeMusic, height = 8.dp)
            }
        }
        if (rows.size > COURSES_FIRST) {
            SecondaryButton(
                text = if (all) stringResource(R.string.st_show_less) else stringResource(R.string.st_show_all, rows.size),
                onClick = { all = !all },
                fill = false,
            )
        }
    }
}

/** The phone shows the five most viewed courses first. */
private const val COURSES_FIRST = 5

// ---- donut

private data class DonutPiece(val label: String, val count: Int, val share: Double, val color: Color)

@Composable
private fun statusLabel(key: String): String = stringResource(
    when (key) {
        "SUBMITTED" -> R.string.st_status_SUBMITTED
        "IN_REVIEW" -> R.string.st_status_IN_REVIEW
        "TRYOUT_PENDING" -> R.string.st_status_TRYOUT_PENDING
        "ACCEPTED" -> R.string.st_status_ACCEPTED
        "REJECTED" -> R.string.st_status_REJECTED
        else -> R.string.st_status_OTHER
    },
)

/** The same colours as the web donut (STATUS_COLORS). */
@Composable
private fun statusColor(key: String): Color {
    val c = KursbulTheme.colors
    return when (key) {
        "SUBMITTED" -> c.typeEducation
        "IN_REVIEW" -> c.typeMusic
        "TRYOUT_PENDING" -> c.typeCrafts
        "ACCEPTED" -> c.typeSports
        "REJECTED" -> c.typeArt
        else -> c.faint
    }
}

/** A ring with the total in the middle and a legend naming every piece with its number and share, so nothing depends on colour. */
@Composable
private fun Donut(pieces: List<DonutPiece>, unit: String, locale: Locale, size: Dp = 132.dp) {
    val colors = KursbulTheme.colors
    val total = pieces.sumOf { it.count }
    val lines = pieces.map { stringResource(R.string.st_legend_line, it.label, StatsCards.count(it.count, locale), StatsCards.percent(it.share, locale)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size).clearAndSetSemantics { contentDescription = lines.joinToString(", ") }) {
            val track = colors.field
            Canvas(Modifier.size(size)) {
                val stroke = 20.dp.toPx()
                val inset = stroke / 2
                val arc = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                val gap = if (pieces.size > 1) 2f else 0f
                var start = -90f
                pieces.forEach { p ->
                    val sweep = (p.share * 360).toFloat()
                    drawArc(p.color, start + gap / 2, maxOf(0f, sweep - gap), false, Offset(inset, inset), arc, style = Stroke(stroke))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(StatsCards.count(total, locale), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = colors.ink)
                Text(unit, style = MaterialTheme.typography.labelSmall, color = colors.faint)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.weight(1f)) {
            pieces.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    // the swatch is the key to the ring, not decoration
                    Box(Modifier.size(10.dp).background(p.color, SWATCH_SHAPE))
                    Text(p.label, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.weight(1f))
                    Text(StatsCards.count(p.count, locale), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                    Text(StatsCards.percent(p.share, locale), style = MaterialTheme.typography.bodySmall, color = colors.faint)
                }
            }
        }
    }
}

// ---- Kimler başvuruyor (ages and gender together, as the phone mock)

@Composable
private fun WhoCard(state: StatsState, locale: Locale, onRetry: () -> Unit) {
    val colors = KursbulTheme.colors
    val who = state.who.data
    val ages = StatsCards.distributionRows(who?.ageDistribution)
    val grades = StatsCards.distributionRows(who?.gradeDistribution)
    val gender = StatsCards.genderSlices(who?.genderSplit)
    val agesShown = StatsCards.tellsSomething(ages) || StatsCards.tellsSomething(grades)
    StatCard(stringResource(R.string.st_who_title), stringResource(R.string.st_who_sub), colors.typeArt, state.who, empty = !agesShown && gender.isEmpty(), onRetry = onRetry) {
        SubTitle(stringResource(R.string.st_ages))
        if (!agesShown) Note(stringResource(R.string.st_not_enough))
        if (StatsCards.tellsSomething(ages)) {
            BarList(ages.map { BarItem(stringResource(R.string.st_age_range, it.range), it.value) }, colors.typeArt, locale)
        }
        if (StatsCards.tellsSomething(grades)) {
            SubTitle(stringResource(R.string.st_grades))
            BarList(grades.map { BarItem(stringResource(R.string.st_grade_range, it.range), it.value) }, colors.typeArt, locale)
        }
        if ((ages + grades).any { it.value == null }) {
            Text(stringResource(R.string.st_privacy), style = MaterialTheme.typography.bodySmall, color = colors.faint, modifier = Modifier.padding(top = KursbulSpacing.s2))
        }
        Spacer(Modifier.height(KursbulSpacing.s4))
        SubTitle(stringResource(R.string.st_gender))
        if (gender.isEmpty()) {
            Note(stringResource(R.string.st_not_enough))
        } else {
            val female = stringResource(R.string.st_female)
            val male = stringResource(R.string.st_male)
            Donut(
                gender.map { DonutPiece(if (it.key == "FEMALE") female else male, it.count, it.share, if (it.key == "FEMALE") colors.typeEducation else colors.typeCrafts) },
                stringResource(R.string.st_gender_unit),
                locale,
                size = 112.dp,
            )
        }
    }
}

@Composable
private fun SubTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
    color = KursbulTheme.colors.ink,
    modifier = Modifier.padding(bottom = KursbulSpacing.s2).semantics { heading() },
)

// ---- bar list

private data class BarItem(val label: String, val value: Int?)

/** Horizontal bars with their numbers; a hidden one says "Yeterli veri yok" in its place. */
@Composable
private fun BarList(items: List<BarItem>, color: Color, locale: Locale) {
    val colors = KursbulTheme.colors
    val max = maxOf(1, items.maxOf { it.value ?: 0 })
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        items.forEach { b ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(b.label, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                Text(
                    b.value?.let { StatsCards.count(it, locale) } ?: stringResource(R.string.st_not_enough),
                    style = if (b.value != null) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
                    color = if (b.value != null) colors.ink else colors.muted,
                )
            }
            if (b.value != null) Track(maxOf(0.02f, b.value.toFloat() / max), color, height = 8.dp)
        }
    }
}
