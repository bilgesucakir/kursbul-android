package com.kursbul.core.panel

import com.kursbul.core.model.Membership

/** The panel pages a plan can hide (web `PAGES_OF_FEATURE`), plus Ekip, which Başlangıç does not have (one manager). */
public enum class PanelFeature(public val key: String) {
    STUDENT_MANAGEMENT("STUDENT_MANAGEMENT"),
    ATTENDANCE("ATTENDANCE"),
    DUES("DUES"),
    EQUIPMENT("EQUIPMENT"),
    STATS_FUNNEL("STATS_FUNNEL"),
    STATS_DEMAND_INSIGHTS("STATS_DEMAND_INSIGHTS"),
    REPORT_PDF("REPORT_PDF"),
    COURSE_SPACE_EVENTS("COURSE_SPACE_EVENTS"),
}

/**
 * What the plan shows (web `planAccess.ts`, API doc 27):
 * - Başlangıç (`planCode` STARTER): hidden by the comparison table, also before launch when the API does not enforce;
 * - any other plan while the rules are enforced: hidden when the API says the entitlement is off (a kurum with no membership);
 * - unknown (not loaded, or failed): nothing hidden; the API's 403 PLAN_FEATURE_NOT_INCLUDED stays the last word.
 */
public object PlanAccess {
    /** The features Başlangıç does not have (web `planFeatures.ts`, `starter: false`). */
    private val STARTER_OFF: Set<PanelFeature> = setOf(
        PanelFeature.STUDENT_MANAGEMENT, PanelFeature.ATTENDANCE, PanelFeature.DUES, PanelFeature.EQUIPMENT,
        PanelFeature.STATS_FUNNEL, PanelFeature.STATS_DEMAND_INSIGHTS, PanelFeature.REPORT_PDF, PanelFeature.COURSE_SPACE_EVENTS,
    )

    /** Başlangıç numbers (web planFeatures, MAX_COURSES / MAX_LOCATIONS). */
    public const val STARTER_MAX_COURSES: Int = 10
    public const val STARTER_MAX_LOCATIONS: Int = 2

    public fun isStarter(m: Membership?): Boolean = m?.planCode == "STARTER"

    public fun hides(m: Membership?, feature: PanelFeature): Boolean {
        if (m == null) return false
        if (isStarter(m)) return feature in STARTER_OFF
        if (!m.enforce) return false
        return m.entitlements.none { it.key == feature.key && it.enabled }
    }

    /**
     * The number a limit allows ("MAX_COURSES", "MAX_LOCATIONS"), or null when there is none to show (web `planLimit`): Başlangıç and no
     * membership use the Başlangıç numbers, also before launch; other plans use the API number once the rules are enforced.
     */
    public fun limit(m: Membership?, key: String): Int? {
        if (m == null) return null
        if (isStarter(m) || m.state == "NONE") {
            return when (key) {
                "MAX_COURSES" -> STARTER_MAX_COURSES
                "MAX_LOCATIONS" -> STARTER_MAX_LOCATIONS
                else -> null
            }
        }
        if (!m.enforce) return null
        return m.entitlements.firstOrNull { it.key == key }?.limit
    }

    /** Ekip: Başlangıç has one manager only, so the page is left out (web `teamHidden`). */
    public fun hidesTeam(m: Membership?): Boolean = isStarter(m)
}
