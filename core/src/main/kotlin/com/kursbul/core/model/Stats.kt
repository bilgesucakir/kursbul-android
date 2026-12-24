package com.kursbul.core.model

import kotlinx.serialization.Serializable

/*
 * Kurum statistics (API doc 22, `GET /providers/{id}/stats/...`, web `src/api/stats.ts`). Counts that describe people come as
 * [PrivateCount] / [PrivateBucket]: a hidden one has `suppressed = true` and no count (fewer than 5 people, doc 10).
 * Only the fields the İstatistikler screen reads are here; the JSON reader ignores the rest.
 */

@Serializable
public data class StatsPeriod(val from: String = "", val to: String = "")

@Serializable
public data class PrivateCount(val count: Int? = null, val suppressed: Boolean = false) {
    /** The number when the API did not hide it. */
    val shown: Int? get() = if (suppressed) null else count
}

/** An ordered range (age band, grade): [to] is null for the open end ("18+"). */
@Serializable
public data class PrivateBucket(val from: Int = 0, val to: Int? = null, val count: Int? = null, val suppressed: Boolean = false) {
    val hidden: Boolean get() = suppressed || count == null
}

@Serializable
public data class FunnelNumbers(
    val impressions: Int = 0,
    val pageViews: Int = 0,
    val contactTaps: Int = 0,
    val applyStarts: Int = 0,
    val applications: Int = 0,
)

@Serializable
public data class FunnelSeriesPoint(val bucketStart: String = "", val numbers: FunnelNumbers = FunnelNumbers())

@Serializable
public data class CourseFunnel(val courseId: String, val name: String = "", val current: FunnelNumbers = FunnelNumbers(), val previous: FunnelNumbers = FunnelNumbers())

/** `funnel`: needs STATS_FUNNEL (403 PLAN_FEATURE_NOT_INCLUDED once plans are enforced). */
@Serializable
public data class FunnelStats(
    val period: StatsPeriod = StatsPeriod(),
    val granularity: String = "WEEK",
    val courses: List<CourseFunnel> = emptyList(),
    val total: FunnelNumbers = FunnelNumbers(),
    val previousTotal: FunnelNumbers = FunnelNumbers(),
    val series: List<FunnelSeriesPoint> = emptyList(),
)

@Serializable
public data class OverviewCourse(val courseId: String, val name: String = "", val type: String? = null, val applications: Int = 0, val acceptedViaApp: Int = 0)

/** `overview`: one row per course, not gated by the plan. */
@Serializable
public data class OverviewStats(val period: StatsPeriod = StatsPeriod(), val courses: List<OverviewCourse> = emptyList())

@Serializable
public data class ApplicationStatsSummary(
    val applications: Int = 0,
    /** Current status of the period's applications, keyed by the ApplicationStatus name. */
    val byStatus: Map<String, Int> = emptyMap(),
    val acceptedEver: Int = 0,
    val rejected: Int = 0,
    /** 0 to 1, null when nothing was decided yet. */
    val acceptanceRate: Double? = null,
)

@Serializable
public data class ApplicationStats(val period: StatsPeriod = StatsPeriod(), val total: ApplicationStatsSummary = ApplicationStatsSummary())

@Serializable
public data class Distribution(val total: PrivateCount = PrivateCount(), val buckets: List<PrivateBucket> = emptyList())

@Serializable
public data class GenderSplit(val total: PrivateCount = PrivateCount(), val male: PrivateCount = PrivateCount(), val female: PrivateCount = PrivateCount())

/** `who-applies`: [gradeDistribution] is null when no course is Eğitim. */
@Serializable
public data class WhoApplies(
    val period: StatsPeriod = StatsPeriod(),
    val ageDistribution: Distribution? = null,
    val gradeDistribution: Distribution? = null,
    val genderSplit: GenderSplit? = null,
)

@Serializable
public data class DemandDistrict(val id: Long = 0, val name: String = "", val cityName: String = "")

@Serializable
public data class DemandBranch(val branchId: Long = 0, val name: String = "", val searches: PrivateCount = PrivateCount())

@Serializable
public data class DemandAccessibility(val searchesWithDisabilityFilter: PrivateCount = PrivateCount(), val sharePercent: Double? = null)

/** `demand`: needs STATS_DEMAND_INSIGHTS; has no course filter. */
@Serializable
public data class DemandStats(
    val period: StatsPeriod = StatsPeriod(),
    val districts: List<DemandDistrict> = emptyList(),
    val topBranches: List<DemandBranch> = emptyList(),
    val accessibility: DemandAccessibility = DemandAccessibility(),
)
