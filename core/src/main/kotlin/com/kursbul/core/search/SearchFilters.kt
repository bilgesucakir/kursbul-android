package com.kursbul.core.search

import com.kursbul.core.model.AccessibilityFeature
import com.kursbul.core.model.CourseDisabilityApproach
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.DisabilityType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.model.PeriodType
import com.kursbul.core.model.ProviderType

/** What the equipment filter asks for (API doc 18 `equipment`). */
public enum class EquipmentFilter { NONE_NEEDED, PROVIDED, RENTAL }

/** In person and / or online (`deliveryModes`). */
public enum class DeliveryMode { IN_PERSON, ONLINE }

/** The sorts the API knows (doc 18). `RELEVANCE` needs a text and `DISTANCE` a point, otherwise the API answers 400. */
public enum class SearchSort { DISTANCE, PRICE, PRICE_DESC, NEWEST, OLDEST, NAME_ASC, NAME_DESC, RELEVANCE }

public enum class Gender { MALE, FEMALE }

/**
 * The search filters of `GET /courses/search` (API doc 18), the same set the web search offers, minus the weekly session / hour counts, the date
 * range and the neighbourhood (not on the phone yet). The query keys are the API's own parameter names. No Android in here, so it is tested alone.
 *
 * Every set is written in the order of its enum, so the same choice always makes the same request.
 */
public data class SearchFilters(
    val q: String? = null,
    val types: Set<CourseType> = emptySet(),
    val branchIds: Set<Int> = emptySet(),
    val lessonFormat: Set<LessonFormat> = emptySet(),
    val age: Int? = null,
    val grade: Int? = null,
    val gender: Gender? = null,
    /** 1 = Monday ... 7 = Sunday. */
    val days: Set<Int> = emptySet(),
    /** `HH:mm`. */
    val startAfter: String? = null,
    val endBefore: String? = null,
    /** true: free only, false: paid only, null: both. */
    val free: Boolean? = null,
    val discounted: Boolean = false,
    val minPrice: Int? = null,
    val maxPrice: Int? = null,
    val periodTypes: Set<PeriodType> = emptySet(),
    /** Lessons per week (0 to 100) and hours per week (0 to 168). */
    val minSessionsPerWeek: Int? = null,
    val maxSessionsPerWeek: Int? = null,
    val minHoursPerWeek: Double? = null,
    val maxHoursPerWeek: Double? = null,
    /** The course runs inside this range, `yyyy-MM-dd`. */
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val para: Boolean = false,
    /** true / false, sports only. */
    val tryoutRequired: Boolean? = null,
    val freeTrial: Boolean = false,
    val acceptingApplications: Boolean = false,
    val providerTypes: Set<ProviderType> = emptySet(),
    val openToDisabilities: Boolean = false,
    val disabilityTypes: Set<DisabilityType> = emptySet(),
    val disabilityApproach: CourseDisabilityApproach? = null,
    val wheelchairAccessible: Boolean = false,
    val accessibilityFeatures: Set<AccessibilityFeature> = emptySet(),
    val equipment: Set<EquipmentFilter> = emptySet(),
    val noExtraFees: Boolean = false,
    val deliveryModes: Set<DeliveryMode> = emptySet(),
    val lat: Double? = null,
    val lng: Double? = null,
    val radiusKm: Double? = null,
    val cityId: Int? = null,
    val districtId: Int? = null,
    val neighborhoodId: Int? = null,
    val includeOnline: Boolean = false,
    val sort: SearchSort? = null,
) {
    /** Only online courses are asked for: the place does not apply. */
    public val onlineOnly: Boolean get() = deliveryModes.size == 1 && DeliveryMode.ONLINE in deliveryModes

    /** Drops what the API would refuse or what makes no sense together (doc 18), so a request that is sure to be a 400 is never sent. */
    public fun normalized(): SearchFilters {
        var f = copy(q = q?.trim()?.replace(Regex("\\s+"), " ")?.take(MAX_QUERY_LENGTH)?.ifEmpty { null })
        fun String?.validTime() = this != null && Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(this)
        if (!f.startAfter.validTime()) f = f.copy(startAfter = null)
        if (!f.endBefore.validTime()) f = f.copy(endBefore = null)
        f = f.copy(days = f.days.filter { it in 1..7 }.toSet())
        if (f.lat == null || f.lng == null) f = f.copy(lat = null, lng = null, radiusKm = null)
        if (f.onlineOnly) f = f.copy(lat = null, lng = null, radiusKm = null, cityId = null, districtId = null, includeOnline = false)
        if (f.deliveryModes.isNotEmpty()) f = f.copy(includeOnline = false)
        if (f.cityId == null) f = f.copy(districtId = null)
        if (f.districtId == null) f = f.copy(neighborhoodId = null)
        if (f.onlineOnly) f = f.copy(neighborhoodId = null)
        if (f.includeOnline && f.lat == null && f.cityId == null) f = f.copy(includeOnline = false)
        fun Int?.within(max: Int) = this?.takeIf { it in 0..max }
        fun Double?.within(max: Int) = this?.takeIf { it >= 0 && it <= max }
        f = f.copy(
            branchIds = f.branchIds.sorted().take(MAX_IDS).toSet(),
            minPrice = f.minPrice.within(MAX_PRICE),
            maxPrice = f.maxPrice.within(MAX_PRICE),
            minSessionsPerWeek = f.minSessionsPerWeek.within(MAX_SESSIONS),
            maxSessionsPerWeek = f.maxSessionsPerWeek.within(MAX_SESSIONS),
            minHoursPerWeek = f.minHoursPerWeek.within(MAX_HOURS),
            maxHoursPerWeek = f.maxHoursPerWeek.within(MAX_HOURS),
        )
        val lo = f.minPrice
        val hi = f.maxPrice
        if (lo != null && hi != null && hi < lo) f = f.copy(maxPrice = null)
        val s1 = f.minSessionsPerWeek
        val s2 = f.maxSessionsPerWeek
        if (s1 != null && s2 != null && s2 < s1) f = f.copy(maxSessionsPerWeek = null)
        val h1 = f.minHoursPerWeek
        val h2 = f.maxHoursPerWeek
        if (h1 != null && h2 != null && h2 < h1) f = f.copy(maxHoursPerWeek = null)
        fun String?.validDate() = this != null && runCatching { java.time.LocalDate.parse(this) }.isSuccess
        if (!f.dateFrom.validDate()) f = f.copy(dateFrom = null)
        if (!f.dateTo.validDate()) f = f.copy(dateTo = null)
        val d1 = f.dateFrom
        val d2 = f.dateTo
        if (d1 != null && d2 != null && d2 < d1) f = f.copy(dateTo = null)
        if (f.free == true) f = f.copy(minPrice = null, maxPrice = null, discounted = false)
        if (CourseType.SPORTS !in f.types) f = f.copy(gender = null, para = false, tryoutRequired = null)
        if (CourseType.EDUCATION !in f.types) f = f.copy(grade = null)
        if (f.age != null && f.grade != null) f = f.copy(grade = null)
        if (f.age != null && f.age !in 0..120) f = f.copy(age = null)
        if (f.grade != null && f.grade !in 1..13) f = f.copy(grade = null)
        if (f.sort == SearchSort.DISTANCE && f.lat == null) f = f.copy(sort = null)
        if (f.sort == SearchSort.RELEVANCE && f.q == null) f = f.copy(sort = null)
        return f
    }

    /** The query of `GET /courses/search` for page [page] (from 0): filters in a fixed order, nothing empty. */
    public fun toQuery(page: Int, size: Int): List<Pair<String, String>> {
        val f = normalized()
        val out = ArrayList<Pair<String, String>>()
        fun add(key: String, value: Any?) {
            if (value != null) out.add(key to value.toString())
        }
        fun <E : Enum<E>> addSet(key: String, values: Set<E>) {
            if (values.isNotEmpty()) out.add(key to values.sortedBy { it.ordinal }.joinToString(",") { it.name })
        }
        fun flag(key: String, on: Boolean) {
            if (on) out.add(key to "true")
        }
        add("q", f.q)
        addSet("types", f.types)
        if (f.branchIds.isNotEmpty()) add("branchIds", f.branchIds.sorted().joinToString(","))
        addSet("lessonFormat", f.lessonFormat)
        add("age", f.age)
        add("grade", f.grade)
        add("gender", f.gender?.name)
        if (f.days.isNotEmpty()) add("days", f.days.sorted().joinToString(","))
        add("startAfter", f.startAfter)
        add("endBefore", f.endBefore)
        add("free", f.free)
        flag("discounted", f.discounted)
        add("minPrice", f.minPrice)
        add("maxPrice", f.maxPrice)
        addSet("periodTypes", f.periodTypes)
        add("minSessionsPerWeek", f.minSessionsPerWeek)
        add("maxSessionsPerWeek", f.maxSessionsPerWeek)
        add("minHoursPerWeek", f.minHoursPerWeek)
        add("maxHoursPerWeek", f.maxHoursPerWeek)
        add("dateFrom", f.dateFrom)
        add("dateTo", f.dateTo)
        flag("para", f.para)
        add("tryoutRequired", f.tryoutRequired)
        flag("freeTrial", f.freeTrial)
        flag("acceptingApplications", f.acceptingApplications)
        addSet("providerTypes", f.providerTypes)
        flag("openToDisabilities", f.openToDisabilities)
        addSet("disabilityTypes", f.disabilityTypes)
        add("disabilityApproach", f.disabilityApproach?.name)
        flag("wheelchairAccessible", f.wheelchairAccessible)
        addSet("accessibilityFeatures", f.accessibilityFeatures)
        addSet("equipment", f.equipment)
        flag("noExtraFees", f.noExtraFees)
        addSet("deliveryModes", f.deliveryModes)
        add("lat", f.lat)
        add("lng", f.lng)
        add("radiusKm", f.radiusKm)
        add("cityId", f.cityId)
        add("districtId", f.districtId)
        add("neighborhoodId", f.neighborhoodId)
        flag("includeOnline", f.includeOnline)
        add("sort", f.sort?.name)
        // Nothing picked means every kind of course: with a place the API then has to be asked for the online ones too.
        val hasPlace = f.lat != null || f.cityId != null
        if (hasPlace && f.deliveryModes.isEmpty() && out.none { it.first == "includeOnline" }) out.add("includeOnline" to "true")
        out.add("page" to page.coerceAtLeast(0).toString())
        out.add("size" to size.coerceIn(1, MAX_PAGE_SIZE).toString())
        return out
    }

    /** How many filters are set, as the web counts them: the text, the sort and the place are not "filters". */
    public fun activeCount(): Int {
        val f = normalized()
        var n = 0
        if (f.types.isNotEmpty()) n++
        if (f.branchIds.isNotEmpty()) n++
        if (f.lessonFormat.isNotEmpty()) n++
        if (f.age != null) n++
        if (f.grade != null) n++
        if (f.gender != null) n++
        if (f.days.isNotEmpty()) n++
        if (f.startAfter != null) n++
        if (f.endBefore != null) n++
        if (f.free != null) n++
        if (f.discounted) n++
        if (f.minPrice != null) n++
        if (f.maxPrice != null) n++
        if (f.periodTypes.isNotEmpty()) n++
        if (f.minSessionsPerWeek != null) n++
        if (f.maxSessionsPerWeek != null) n++
        if (f.minHoursPerWeek != null) n++
        if (f.maxHoursPerWeek != null) n++
        if (f.dateFrom != null) n++
        if (f.dateTo != null) n++
        if (f.para) n++
        if (f.tryoutRequired != null) n++
        if (f.freeTrial) n++
        if (f.acceptingApplications) n++
        if (f.providerTypes.isNotEmpty()) n++
        if (f.openToDisabilities) n++
        if (f.disabilityTypes.isNotEmpty()) n++
        if (f.disabilityApproach != null) n++
        if (f.wheelchairAccessible) n++
        if (f.accessibilityFeatures.isNotEmpty()) n++
        if (f.equipment.isNotEmpty()) n++
        if (f.noExtraFees) n++
        if (f.deliveryModes.isNotEmpty()) n++
        return n
    }

    /** Any filter, place or sort set (what makes the funnel button filled); the text alone does not. */
    public fun hasAny(): Boolean = activeCount() > 0 || hasPlace || sort != null

    /** A city, a district or a point is set. */
    public val hasPlace: Boolean get() = cityId != null || lat != null

    /** The same filters without the text, the place and the sort (what "Temizle" in the sheet resets). */
    public fun withoutFilters(): SearchFilters = SearchFilters(q = q)

    public companion object {
        /** A position is kept to two decimals (about 1 km): a request or a shared address must not carry an exact one. */
        public fun roundCoord(n: Double): Double = Math.round(n * 100.0) / 100.0

        public const val MAX_QUERY_LENGTH: Int = 100
        public const val MAX_PAGE_SIZE: Int = 50

        /** The API's limits (doc 18), the same as on the web. */
        public const val MAX_PRICE: Int = 1_000_000
        public const val MAX_SESSIONS: Int = 100
        public const val MAX_HOURS: Int = 168
        public const val MAX_IDS: Int = 50
    }
}
