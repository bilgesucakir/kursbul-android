package com.kursbul.core.model

import com.kursbul.core.api.UnknownFallbackEnumSerializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import java.time.LocalDate

// The public read side of the API (docs 18, 16, 15): course cards, the public course page and the public kurum page.
// Every enum decodes an unknown value to UNKNOWN. Fields the app does not show yet (published dates) are ignored.

@Serializable(with = CourseTypeSerializer::class)
public enum class CourseType { SPORTS, ART, MUSIC, CRAFTS_HOBBIES, EDUCATION, UNKNOWN }

internal object CourseTypeSerializer :
    UnknownFallbackEnumSerializer<CourseType>("CourseType", CourseType.entries.toTypedArray(), CourseType.UNKNOWN)

@Serializable(with = LessonFormatSerializer::class)
public enum class LessonFormat { ONE_TO_ONE, GROUP, UNKNOWN }

internal object LessonFormatSerializer :
    UnknownFallbackEnumSerializer<LessonFormat>("LessonFormat", LessonFormat.entries.toTypedArray(), LessonFormat.UNKNOWN)

@Serializable(with = LocationModeSerializer::class)
public enum class LocationMode { VENUE, CLIENT_HOME, OUTDOORS, ONLINE, TO_BE_AGREED, UNKNOWN }

internal object LocationModeSerializer :
    UnknownFallbackEnumSerializer<LocationMode>("LocationMode", LocationMode.entries.toTypedArray(), LocationMode.UNKNOWN)

@Serializable(with = CourseGenderSerializer::class)
public enum class CourseGender { ALL, MALE, FEMALE, UNKNOWN }

internal object CourseGenderSerializer :
    UnknownFallbackEnumSerializer<CourseGender>("CourseGender", CourseGender.entries.toTypedArray(), CourseGender.UNKNOWN)

/** How the price is charged (the web `billingPeriod`). */
@Serializable(with = BillingPeriodSerializer::class)
public enum class BillingPeriod { ONE_TIME, MONTHLY, PER_TERM, YEARLY, PER_SESSION, UNKNOWN }

internal object BillingPeriodSerializer :
    UnknownFallbackEnumSerializer<BillingPeriod>("BillingPeriod", BillingPeriod.entries.toTypedArray(), BillingPeriod.UNKNOWN)

@Serializable(with = DiscountTypeSerializer::class)
public enum class DiscountType { PERCENT, AMOUNT, UNKNOWN }

internal object DiscountTypeSerializer :
    UnknownFallbackEnumSerializer<DiscountType>("DiscountType", DiscountType.entries.toTypedArray(), DiscountType.UNKNOWN)

@Serializable(with = PeriodTypeSerializer::class)
public enum class PeriodType { ALL_YEAR, SEASONAL, FIXED_DURATION, UNKNOWN }

internal object PeriodTypeSerializer :
    UnknownFallbackEnumSerializer<PeriodType>("PeriodType", PeriodType.entries.toTypedArray(), PeriodType.UNKNOWN)

@Serializable(with = CourseLevelSerializer::class)
public enum class CourseLevel { BEGINNER, INTERMEDIATE, ADVANCED, UNKNOWN }

internal object CourseLevelSerializer :
    UnknownFallbackEnumSerializer<CourseLevel>("CourseLevel", CourseLevel.entries.toTypedArray(), CourseLevel.UNKNOWN)

@Serializable(with = ProviderTypeSerializer::class)
public enum class ProviderType { CLUB, SCHOOL, MUNICIPALITY, INDIVIDUAL, UNKNOWN }

internal object ProviderTypeSerializer :
    UnknownFallbackEnumSerializer<ProviderType>("ProviderType", ProviderType.entries.toTypedArray(), ProviderType.UNKNOWN)

/** The course side: STANDARD, INCLUSIVE or DISABILITY_SPECIFIC. */
@Serializable(with = CourseDisabilityApproachSerializer::class)
public enum class CourseDisabilityApproach { STANDARD, INCLUSIVE, DISABILITY_SPECIFIC, UNKNOWN }

internal object CourseDisabilityApproachSerializer :
    UnknownFallbackEnumSerializer<CourseDisabilityApproach>(
        "CourseDisabilityApproach",
        CourseDisabilityApproach.entries.toTypedArray(),
        CourseDisabilityApproach.UNKNOWN,
    )

/** The kurum side: INCLUSIVE, DISABILITY_SPECIFIC or BOTH. */
@Serializable(with = ProviderDisabilityApproachSerializer::class)
public enum class ProviderDisabilityApproach { INCLUSIVE, DISABILITY_SPECIFIC, BOTH, UNKNOWN }

internal object ProviderDisabilityApproachSerializer :
    UnknownFallbackEnumSerializer<ProviderDisabilityApproach>(
        "ProviderDisabilityApproach",
        ProviderDisabilityApproach.entries.toTypedArray(),
        ProviderDisabilityApproach.UNKNOWN,
    )

@Serializable(with = DisabilityTypeSerializer::class)
public enum class DisabilityType { PHYSICAL, VISUAL, HEARING, INTELLECTUAL, AUTISM_SPECTRUM, OTHER, UNKNOWN }

internal object DisabilityTypeSerializer :
    UnknownFallbackEnumSerializer<DisabilityType>("DisabilityType", DisabilityType.entries.toTypedArray(), DisabilityType.UNKNOWN)

@Serializable(with = AccessibilityFeatureSerializer::class)
public enum class AccessibilityFeature {
    STEP_FREE_ACCESS,
    LIFT_OR_SINGLE_FLOOR,
    ACCESSIBLE_TOILET,
    ACCESSIBLE_CHANGING_ROOM,
    ACCESSIBLE_PARKING,
    UNKNOWN,
}

internal object AccessibilityFeatureSerializer :
    UnknownFallbackEnumSerializer<AccessibilityFeature>(
        "AccessibilityFeature",
        AccessibilityFeature.entries.toTypedArray(),
        AccessibilityFeature.UNKNOWN,
    )

/** One page of a list answer: `{items, page, size, totalElements, totalPages}` (page counted from 0). */
@Serializable
public data class Page<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
) {
    /** Another page exists after this one. */
    val hasMore: Boolean get() = page + 1 < totalPages
}

/** A branch or sub-branch: the name in both languages. */
@Serializable
public data class NamedRef(val id: Int? = null, val slug: String? = null, val nameTr: String? = null, val nameEn: String? = null)

/** The kurum of a course card. */
@Serializable
public data class CourseProviderRef(val id: String, val name: String, val type: ProviderType = ProviderType.UNKNOWN)

/** One lesson of the weekly programme. `dayOfWeek` 1 = Monday ... 7 = Sunday; times are `HH:mm:ss` (show `HH:mm`). */
@Serializable
public data class ScheduleSlot(val dayOfWeek: Int, val startTime: String = "", val endTime: String = "")

/** The venue's own label, address and point, only when the kurum chose to show it (otherwise null). The point is what the maps draw. */
@Serializable
public data class ExactVenue(
    val label: String? = null,
    val addressLine: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    /** The point of the venue, or null when the API sent none. */
    val point: GeoPoint? get() = if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null
}

/** A place on the earth. */
public data class GeoPoint(val lat: Double, val lng: Double)

@Serializable(with = TransitModeSerializer::class)
public enum class TransitMode { METRO, BUS, TRAM, FERRY, TRAIN, OTHER, UNKNOWN }

internal object TransitModeSerializer :
    UnknownFallbackEnumSerializer<TransitMode>("TransitMode", TransitMode.entries.toTypedArray(), TransitMode.UNKNOWN)

@Serializable(with = WheelchairSerializer::class)
public enum class Wheelchair { YES, NO, UNKNOWN }

internal object WheelchairSerializer :
    UnknownFallbackEnumSerializer<Wheelchair>("Wheelchair", Wheelchair.entries.toTypedArray(), Wheelchair.UNKNOWN)

/** A public transport stop near the venue (API doc 18 `PublicTransitStop`); `distanceM` is metres, null when unknown. */
@Serializable
public data class PublicTransitStop(
    val stopName: String = "",
    val mode: TransitMode = TransitMode.OTHER,
    val lineRefs: List<String> = emptyList(),
    val distanceM: Int? = null,
    val wheelchair: Wheelchair = Wheelchair.UNKNOWN,
)

@Serializable
public data class CourseBadges(
    val tryoutRequired: Boolean = false,
    val freeTrial: Boolean = false,
    val para: Boolean = false,
    val inclusive: Boolean = false,
    val disabilityApproach: CourseDisabilityApproach = CourseDisabilityApproach.STANDARD,
    val wheelchairAccessible: Boolean = false,
    val healthWarning: Boolean = false,
)

/**
 * A course card of the search list, the saved list and the kurum page (API doc 18 "Result card").
 * Money fields are plain numbers in TRY (`priceAmount` 1800.00 arrives as 1800.0).
 */
@Serializable
public data class CourseCard(
    val id: String,
    val name: String = "",
    val type: CourseType = CourseType.UNKNOWN,
    val lessonFormat: LessonFormat = LessonFormat.UNKNOWN,
    val provider: CourseProviderRef,
    val branch: NamedRef? = null,
    val customBranchName: String? = null,
    val subBranches: List<NamedRef> = emptyList(),
    val locationMode: LocationMode = LocationMode.UNKNOWN,
    val online: Boolean = false,
    val cityName: String? = null,
    val districtName: String? = null,
    val neighborhoodName: String? = null,
    val exactVenue: ExactVenue? = null,
    val distanceKm: Double? = null,
    val ageMin: Int? = null,
    val ageMax: Int? = null,
    val gradeMin: Int? = null,
    val gradeMax: Int? = null,
    val allGradeLevels: Boolean = false,
    val gender: CourseGender? = null,
    val schedule: List<ScheduleSlot> = emptyList(),
    val sessionsPerWeek: Int = 0,
    val hoursPerWeek: Double? = null,
    val free: Boolean = false,
    val priceAmount: Double? = null,
    val currency: String? = null,
    val billingPeriod: BillingPeriod? = null,
    val monthlyPrice: Double? = null,
    val hasActiveDiscount: Boolean = false,
    val discountType: DiscountType? = null,
    val discountValue: Double? = null,
    val discountedPriceAmount: Double? = null,
    @Serializable(with = LocalDateSerializer::class) val discountEndsAt: LocalDate? = null,
    val periodType: PeriodType = PeriodType.UNKNOWN,
    @Serializable(with = LocalDateSerializer::class) val startDate: LocalDate? = null,
    @Serializable(with = LocalDateSerializer::class) val endDate: LocalDate? = null,
    val capacity: Int? = null,
    val acceptingApplications: Boolean = false,
    val level: CourseLevel? = null,
    val badges: CourseBadges = CourseBadges(),
    val thumbnailUrl: String? = null,
)

/** The three file sizes of one picture (API doc 25): absolute URLs, 320 / 800 / 1600 px wide. */
@Serializable
public data class ImageUrls(val small: String = "", val medium: String = "", val large: String = "")

/** A picture (a kurum logo or a course photo). */
@Serializable
public data class ImageRef(val id: String = "", val width: Int = 0, val height: Int = 0, val urls: ImageUrls = ImageUrls())

/** The kurum's own phone and email, public on purpose (doc 18). */
@Serializable
public data class ProviderContact(val phone: String? = null, val email: String? = null)

/** The fields of the public course page that are not on the card. */
@Serializable
public data class PublicCourseDetails(
    val providerContact: ProviderContact? = null,
    val description: String? = null,
    val adaptationsText: String? = null,
    val companionAllowed: Boolean? = null,
    val disabilityTypes: List<DisabilityType> = emptyList(),
    val disabilityOtherText: String? = null,
    val healthWarnings: String? = null,
    val healthReportRequired: Boolean = false,
    val equipmentNeeded: Boolean = false,
    val equipmentProvided: Boolean? = null,
    val equipmentBuy: Boolean? = null,
    val equipmentRent: Boolean? = null,
    val equipmentDescription: String? = null,
    val equipmentCostNote: String? = null,
    val hasOtherFees: Boolean = false,
    val otherFees: List<String> = emptyList(),
    val priceNotes: String? = null,
    val instructorCount: Int? = null,
    val instructorNames: String? = null,
    val venueAccessibility: Map<AccessibilityFeature, Boolean> = emptyMap(),
    val otherAccessibilityText: String? = null,
    val photos: List<ImageRef> = emptyList(),
    val transitStops: List<PublicTransitStop> = emptyList(),
)

/**
 * `GET /courses/{courseId}/public`. The API sends the card fields **flat** at the top level (Java `@JsonUnwrapped`), not under a `card`
 * key: [PublicCourseSerializer] decodes the same JSON object twice, once as the card and once as the details.
 */
@Serializable(with = PublicCourseSerializer::class)
public data class PublicCourse(val card: CourseCard, val details: PublicCourseDetails)

internal object PublicCourseSerializer : KSerializer<PublicCourse> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("PublicCourse")

    override fun deserialize(decoder: Decoder): PublicCourse {
        val input = decoder as? JsonDecoder ?: throw SerializationException("PublicCourse is JSON only")
        val element = input.decodeJsonElement()
        return PublicCourse(
            card = input.json.decodeFromJsonElement(CourseCard.serializer(), element),
            details = input.json.decodeFromJsonElement(PublicCourseDetails.serializer(), element),
        )
    }

    override fun serialize(encoder: Encoder, value: PublicCourse) {
        throw SerializationException("PublicCourse is never sent")
    }
}

/** A place: city, district, neighbourhood names. */
@Serializable
public data class PublicPlace(
    val cityId: Int? = null,
    val cityName: String? = null,
    val districtId: Int? = null,
    val districtName: String? = null,
    val neighborhoodName: String? = null,
)

@Serializable
public data class WorkingDay(val day: String = "", val open: Boolean = false, val opensAt: String? = null, val closesAt: String? = null)

/** Seven days, Monday to Sunday, or null on the provider when the kurum set none. */
@Serializable
public data class WorkingHours(val days: List<WorkingDay> = emptyList(), val publicHolidaysClosed: Boolean = false)

@Serializable
public data class PublicVenue(
    val place: PublicPlace? = null,
    val exact: ExactVenue? = null,
    val primary: Boolean = false,
    /** Nearby stops, only when the kurum shows the exact address. */
    val transitStops: List<PublicTransitStop>? = null,
)

/** `GET /providers/{providerId}/public`: the kurum page with its published courses as cards (newest first, at most 50). */
@Serializable
public data class PublicProvider(
    val id: String,
    val name: String = "",
    val providerType: ProviderType = ProviderType.UNKNOWN,
    val description: String? = null,
    val contact: ProviderContact? = null,
    val website: String? = null,
    /** Platform key ("instagram", "facebook", "x", "youtube", "tiktok", "linkedin", "other") to the address the kurum typed; the API sends null when there is none. */
    val socialLinks: Map<String, String>? = null,
    val workingHours: WorkingHours? = null,
    val workingHoursText: String? = null,
    val logo: ImageRef? = null,
    val ageMin: Int? = null,
    val ageMax: Int? = null,
    val activitiesText: String? = null,
    val activeAthleteCount: Int? = null,
    val worksWithDisabilities: Boolean? = null,
    val disabilityApproach: ProviderDisabilityApproach? = null,
    val disabilityTypes: List<DisabilityType> = emptyList(),
    val staffExperienceText: String? = null,
    val disabilityNotes: String? = null,
    val disabilityOtherText: String? = null,
    val venues: List<PublicVenue> = emptyList(),
    val serviceAreas: List<PublicPlace> = emptyList(),
    val publishedCourseCount: Long = 0,
    val courses: List<CourseCard> = emptyList(),
)

// ---- The map (API doc 18 "Courses on a map") ----

/** One course in a pin of the map. */
@Serializable
public data class MapCourse(
    val id: String,
    val name: String = "",
    val providerName: String = "",
    val type: CourseType = CourseType.UNKNOWN,
    val free: Boolean = false,
    val monthlyPrice: Double? = null,
)

/** A venue with courses: `courseCount` is the true number, `courses` holds the first 10. */
@Serializable
public data class MapPin(
    val lat: Double,
    val lng: Double,
    val courseCount: Int = 0,
    val courses: List<MapCourse> = emptyList(),
)

/** `GET /courses/map`: pins of a small area. `truncated`: more courses exist than were read. */
@Serializable
public data class CourseMapResult(
    val pins: List<MapPin> = emptyList(),
    val pinCount: Int = 0,
    val courseCount: Int = 0,
    val truncated: Boolean = false,
)

/** One bubble of `GET /courses/map/clusters`: where it is, how many courses, and the box of the courses it holds. */
@Serializable
public data class MapCluster(
    val lat: Double,
    val lng: Double,
    val courseCount: Int = 0,
    val venueCount: Int = 0,
    val minLat: Double = lat,
    val minLng: Double = lng,
    val maxLat: Double = lat,
    val maxLng: Double = lng,
)

@Serializable
public data class CourseClusterResult(
    val clusters: List<MapCluster> = emptyList(),
    val clusterCount: Int = 0,
    val courseCount: Int = 0,
    val venueCount: Int = 0,
    val truncated: Boolean = false,
)
