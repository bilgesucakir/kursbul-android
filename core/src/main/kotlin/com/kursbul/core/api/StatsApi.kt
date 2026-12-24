package com.kursbul.core.api

import com.kursbul.core.model.ApplicationStats
import com.kursbul.core.model.DemandStats
import com.kursbul.core.model.FunnelStats
import com.kursbul.core.model.OverviewStats
import com.kursbul.core.model.WhoApplies

/** The period and course of the İstatistikler screen; dates are "yyyy-MM-dd". [courseId] null is every course. */
public data class StatsQuery(val from: String, val to: String, val courseId: String? = null)

/** Kurum statistics (API doc 22, web `statsApi`). OWNER and STAFF of the kurum only. */
public interface Stats {
    public suspend fun overview(providerId: String, q: StatsQuery): OverviewStats

    /** [granularity] WEEK or MONTH. */
    public suspend fun funnel(providerId: String, q: StatsQuery, granularity: String): FunnelStats

    public suspend fun applications(providerId: String, q: StatsQuery): ApplicationStats

    public suspend fun whoApplies(providerId: String, q: StatsQuery): WhoApplies

    /** No course filter in the API. */
    public suspend fun demand(providerId: String, q: StatsQuery): DemandStats
}

public class StatsApi(private val api: ApiClient) : Stats {
    private fun path(providerId: String, part: String) = listOf("providers", providerId, "stats", part)

    private fun params(q: StatsQuery, withCourse: Boolean = true, vararg extra: Pair<String, String>): List<Pair<String, String>> = buildList {
        add("from" to q.from)
        add("to" to q.to)
        if (withCourse) q.courseId?.let { add("courseId" to it) }
        addAll(extra)
    }

    override suspend fun overview(providerId: String, q: StatsQuery): OverviewStats = api.get(path(providerId, "overview"), params(q))

    override suspend fun funnel(providerId: String, q: StatsQuery, granularity: String): FunnelStats =
        api.get(path(providerId, "funnel"), params(q, true, "granularity" to granularity))

    override suspend fun applications(providerId: String, q: StatsQuery): ApplicationStats = api.get(path(providerId, "applications"), params(q))

    override suspend fun whoApplies(providerId: String, q: StatsQuery): WhoApplies = api.get(path(providerId, "who-applies"), params(q))

    override suspend fun demand(providerId: String, q: StatsQuery): DemandStats = api.get(path(providerId, "demand"), params(q, withCourse = false))
}
