package com.kursbul.core.panel

/**
 * What each paid plan includes (API doc 27; web `panel/planFeatures.ts`). The membership answer lists only the caller's own
 * plan, so the Başlangıç / Profesyonel comparison is this static list. Change it together with doc 27 and the web.
 */
public object PlanFeatures {
    public sealed interface Value {
        public data class Has(val yes: Boolean) : Value
        /** [limit] null is unlimited. */
        public data class Limit(val limit: Int?) : Value
        public data object OnlyOwner : Value
    }

    public data class Row(val key: String, val starter: Value, val pro: Value)

    public val ALL: List<Row> = listOf(
        Row("MAX_MANAGERS", Value.OnlyOwner, Value.Limit(10)),
        Row("MAX_COURSES", Value.Limit(10), Value.Limit(null)),
        Row("MAX_LOCATIONS", Value.Limit(2), Value.Limit(null)),
        Row("STATS_FUNNEL", Value.Has(false), Value.Has(true)),
        Row("STATS_DEMAND_INSIGHTS", Value.Has(false), Value.Has(true)),
        Row("REPORT_PDF", Value.Has(false), Value.Has(true)),
        Row("EXPORT_EXCEL", Value.Has(true), Value.Has(true)),
        Row("COURSE_SPACE_EVENTS", Value.Has(false), Value.Has(true)),
        Row("STUDENT_MANAGEMENT", Value.Has(false), Value.Has(true)),
        Row("ATTENDANCE", Value.Has(false), Value.Has(true)),
        Row("DUES", Value.Has(false), Value.Has(true)),
        Row("EQUIPMENT", Value.Has(false), Value.Has(true)),
    )

    /** The three limits the Üyelik page lists, in order. */
    public val LIMIT_KEYS: List<String> = listOf("MAX_MANAGERS", "MAX_COURSES", "MAX_LOCATIONS")
}
