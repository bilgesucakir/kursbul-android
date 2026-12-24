package com.kursbul.core.panel

import com.kursbul.core.api.StatsQuery
import com.kursbul.core.model.CourseFunnel
import com.kursbul.core.model.Distribution
import com.kursbul.core.model.FunnelNumbers
import com.kursbul.core.model.GenderSplit
import com.kursbul.core.model.OverviewCourse
import com.kursbul.core.model.PrivateCount
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The numbers behind the İstatistikler cards, as the web `src/stats/cards.ts` and `period.ts` (mock of 2026-12-23,
 * docs/mocks/istatistikler-mock.html). Pure functions; the screen draws them and says "Yeterli veri yok" when one has nothing.
 */
public object StatsCards {
    /** The four chips of the mock: 7 gün, 30 gün, 90 gün, 1 yıl. */
    public val PERIODS: List<Int> = listOf(7, 30, 90, 365)
    public const val DEFAULT_PERIOD: Int = 30

    /** The last [days] days up to and including [today]; the year is summed by month, the rest by week. */
    public fun query(days: Int, today: LocalDate, courseId: String?): StatsQuery =
        StatsQuery(from = today.minusDays((days - 1).toLong()).toString(), to = today.toString(), courseId = courseId)

    public fun granularity(days: Int): String = if (days >= 180) "MONTH" else "WEEK"

    // ---- change from the period before

    /** "+%18", "−%3", "%0" or "+4", "−1", "0"; [down] paints it red. */
    public data class Change(val text: String, val down: Boolean)

    private const val MINUS = '\u2212'

    /** Percent change, rounded; null when the period before had nothing (a rise from 0 has no percent). */
    public fun percentChange(now: Int, before: Int): Change? {
        if (before <= 0) return null
        val p = ((now - before).toDouble() / before * 100).roundToInt()
        return when {
            p == 0 -> Change("%0", false)
            p > 0 -> Change("+%$p", false)
            else -> Change("$MINUS%${-p}", true)
        }
    }

    /** Plain difference, for counts that stay small (applications). */
    public fun countChange(now: Int, before: Int): Change {
        val d = now - before
        return when {
            d == 0 -> Change("0", false)
            d > 0 -> Change("+$d", false)
            else -> Change("$MINUS${-d}", true)
        }
    }

    // ---- Görüntülenme ve başvuru

    public enum class StepKey { IMPRESSIONS, PAGE_VIEWS, APPLICATIONS, ACCEPTED }

    /** [share] 0 to 1 against the first step; [rate] the share of the step before that came this far (null on the first or after 0). */
    public data class Step(val key: StepKey, val count: Int, val share: Float, val rate: Double?)

    public fun steps(f: FunnelNumbers, accepted: Int?): List<Step> {
        val list = buildList {
            add(StepKey.IMPRESSIONS to f.impressions)
            add(StepKey.PAGE_VIEWS to f.pageViews)
            add(StepKey.APPLICATIONS to f.applications)
            if (accepted != null) add(StepKey.ACCEPTED to accepted)
        }
        val first = list.first().second
        return list.mapIndexed { i, (key, count) ->
            val before = if (i > 0) list[i - 1].second else 0
            val share = if (first > 0) (count.toFloat() / first).coerceIn(0f, 1f) else 0f
            Step(key, count, if (count > 0) maxOf(share, 0.02f) else 0f, if (i == 0 || before == 0) null else count.toDouble() / before)
        }
    }

    // ---- donuts

    public data class Slice(val key: String, val count: Int, val share: Double)

    /** Zero counts are left out; shares add up to 1. */
    public fun slices(items: List<Pair<String, Int>>): List<Slice> {
        val shown = items.filter { it.second > 0 }
        val total = shown.sumOf { it.second }
        return shown.map { (k, n) -> Slice(k, n, if (total > 0) n.toDouble() / total else 0.0) }
    }

    /** The five statuses with their own slice, in the web's order; the rest is "OTHER". */
    public val MAIN_STATUSES: List<String> = listOf("SUBMITTED", "IN_REVIEW", "TRYOUT_PENDING", "ACCEPTED", "REJECTED")

    public fun statusSlices(byStatus: Map<String, Int>): List<Slice> {
        val other = byStatus.filterKeys { it !in MAIN_STATUSES }.values.sum()
        return slices(MAIN_STATUSES.map { it to (byStatus[it] ?: 0) } + ("OTHER" to other))
    }

    /** Kadın then Erkek, only when neither side is hidden. */
    public fun genderSlices(g: GenderSplit?): List<Slice> {
        val m = g?.male?.shown ?: return emptyList()
        val f = g.female.shown ?: return emptyList()
        return slices(listOf("FEMALE" to f, "MALE" to m))
    }

    // ---- bar lists

    /** One bar; [value] null when the API hid it. [range] "6–9", "12" or "18+". */
    public data class BarRow(val key: String, val range: String, val value: Int?)

    public fun range(from: Int, to: Int?): String = when {
        to == null -> "$from+"
        to == from -> "$from"
        else -> "$from\u2013$to"
    }

    public fun distributionRows(d: Distribution?): List<BarRow> =
        d?.buckets.orEmpty().map { BarRow("${it.from}-${it.to ?: ""}", range(it.from, it.to), if (it.hidden) null else it.count) }

    /** Worth a chart: more than one group and at least one shown number. A single merged group ("0+") says nothing. */
    public fun tellsSomething(rows: List<BarRow>): Boolean = rows.size > 1 && rows.any { (it.value ?: 0) > 0 }

    public fun countRows(items: List<Pair<String, PrivateCount>>): List<BarRow> = items.map { (label, c) -> BarRow(label, label, c.shown) }

    public fun nothingToShow(rows: List<BarRow>): Boolean = rows.none { (it.value ?: 0) > 0 }

    // ---- Kurslara göre

    /** [views] null when the funnel is not part of the plan; [rate] applications per page open. */
    public data class CourseRow(val courseId: String, val name: String, val views: Int?, val applications: Int, val rate: Double?, val accepted: Int?)

    /** One row per course that had something in the period, most viewed (then most applied) first. */
    public fun courseRows(funnel: List<CourseFunnel>?, overview: List<OverviewCourse>?): List<CourseRow> {
        val byId = LinkedHashMap<String, CourseRow>()
        overview?.forEach { byId[it.courseId] = CourseRow(it.courseId, it.name, null, it.applications, null, it.acceptedViaApp) }
        funnel?.forEach { c ->
            val row = byId[c.courseId] ?: CourseRow(c.courseId, c.name, null, c.current.applications, null, null)
            byId[c.courseId] = row.copy(views = c.current.pageViews, applications = if (overview == null) c.current.applications else row.applications)
        }
        return byId.values
            .map { it.copy(rate = it.views?.takeIf { v -> v > 0 }?.let { v -> it.applications.toDouble() / v }) }
            .filter { (it.views ?: 0) > 0 || it.applications > 0 }
            .sortedWith(compareByDescending<CourseRow> { it.views ?: 0 }.thenByDescending { it.applications }.thenBy { it.name })
    }

    /** A share as a percent with one decimal at most, in [locale] ("%8,4" in Turkish, "8.4%" in English), as the web formatPercent. */
    public fun percent(share: Double, locale: java.util.Locale): String =
        java.text.NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 }.format(share)

    /** A whole number with the thousands separator of [locale] ("1.240"). */
    public fun count(n: Int, locale: java.util.Locale): String = java.text.NumberFormat.getIntegerInstance(locale).format(n)
}
