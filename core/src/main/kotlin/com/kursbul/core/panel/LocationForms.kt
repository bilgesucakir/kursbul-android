package com.kursbul.core.panel

import com.kursbul.core.api.AdminLocation
import com.kursbul.core.api.LocationRequest

/** The location form (web `locationForm.ts`). Coordinates are never typed: they come from "Haritada bul" or a tap on the map. */
public object LocationForms {
    public val FEATURES: List<String> = listOf("STEP_FREE_ACCESS", "LIFT_OR_SINGLE_FLOOR", "ACCESSIBLE_TOILET", "ACCESSIBLE_CHANGING_ROOM", "ACCESSIBLE_PARKING")
    public const val LABEL_MAX: Int = 100
    public const val ADDRESS_MAX: Int = 300
    public const val OTHER_MAX: Int = 500

    public data class Form(
        val label: String = "",
        val addressLine: String = "",
        val cityId: Int? = null,
        val districtId: Int? = null,
        val neighborhoodId: Int? = null,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val showExactAddress: Boolean = false,
        val primary: Boolean = false,
        /** Each question: true, false or null (not answered, cannot be saved). */
        val accessibility: Map<String, Boolean?> = FEATURES.associateWith { null },
        val otherAccessibilityText: String = "",
    ) {
        val hasPin: Boolean get() = latitude != null && longitude != null
    }

    public fun fromLocation(l: AdminLocation): Form = Form(
        label = l.label.orEmpty(),
        addressLine = l.addressLine.orEmpty(),
        cityId = l.cityId,
        districtId = l.districtId,
        neighborhoodId = l.neighborhoodId,
        // Without a real pin the API holds the district centre: that is not a pin.
        latitude = if (l.hasCoordinates) l.latitude else null,
        longitude = if (l.hasCoordinates) l.longitude else null,
        showExactAddress = l.showExactAddress,
        primary = l.primary,
        accessibility = FEATURES.associateWith { l.accessibility[it] },
        otherAccessibilityText = l.otherAccessibilityText.orEmpty(),
    )

    /** Sets or clears the pin; without a pin the exact address cannot be shown. */
    public fun withPin(f: Form, lat: Double?, lng: Double?): Form =
        if (lat == null || lng == null) f.copy(latitude = null, longitude = null, showExactAddress = false) else f.copy(latitude = lat, longitude = lng)

    /** Keys: label, addressLine, districtId, neighborhoodId, showExactAddress, accessibility, otherAccessibilityText. */
    public fun validate(f: Form): Map<String, FormProblem> {
        val e = LinkedHashMap<String, FormProblem>()
        if (f.label.trim().length > LABEL_MAX) e["label"] = FormProblem(FormProblem.Code.MAX_LENGTH, LABEL_MAX)
        if (f.addressLine.trim().length > ADDRESS_MAX) e["addressLine"] = FormProblem(FormProblem.Code.MAX_LENGTH, ADDRESS_MAX)
        if (f.districtId == null) e["districtId"] = FormProblem(FormProblem.Code.DISTRICT_REQUIRED)
        if (f.neighborhoodId == null) e["neighborhoodId"] = FormProblem(FormProblem.Code.NEIGHBORHOOD_REQUIRED)
        if (f.showExactAddress) {
            if (f.addressLine.isBlank()) e["addressLine"] = FormProblem(FormProblem.Code.ADDRESS_FOR_EXACT)
            if (!f.hasPin) e["showExactAddress"] = FormProblem(FormProblem.Code.PIN_FOR_EXACT)
        }
        if (FEATURES.any { f.accessibility[it] == null }) e["accessibility"] = FormProblem(FormProblem.Code.ACCESSIBILITY_INCOMPLETE)
        if (f.otherAccessibilityText.trim().length > OTHER_MAX) e["otherAccessibilityText"] = FormProblem(FormProblem.Code.MAX_LENGTH, OTHER_MAX)
        return e
    }

    /** Only after [validate] found nothing. */
    public fun request(f: Form, version: Int?): LocationRequest = LocationRequest(
        version = version,
        label = f.label.trim().ifEmpty { null },
        addressLine = f.addressLine.trim().ifEmpty { null },
        districtId = f.districtId ?: 0,
        neighborhoodId = f.neighborhoodId ?: 0,
        latitude = if (f.hasPin) f.latitude else null,
        longitude = if (f.hasPin) f.longitude else null,
        showExactAddress = f.showExactAddress && f.hasPin,
        primary = f.primary,
        accessibility = FEATURES.associateWith { f.accessibility[it] == true },
        otherAccessibilityText = f.otherAccessibilityText.trim().ifEmpty { null },
    )

    /** The field an API error code belongs to (web `fieldForErrorCode`). */
    public fun fieldForCode(code: String?): String? = when (code) {
        "COORDINATES_REQUIRED" -> "showExactAddress"
        "ADDRESS_REQUIRED" -> "addressLine"
        "ACCESSIBILITY_INCOMPLETE" -> "accessibility"
        "UNKNOWN_DISTRICT" -> "districtId"
        "UNKNOWN_NEIGHBORHOOD" -> "neighborhoodId"
        "COORDINATES_OUTSIDE_DISTRICT", "LOCATION_OUTSIDE_TURKEY", "COORDINATES_INCOMPLETE" -> "pin"
        else -> null
    }

    /** "Caferağa, Kadıköy". */
    public fun placeLine(l: AdminLocation): String = listOfNotNull(l.neighborhoodName?.takeIf { it.isNotBlank() }, l.districtName.takeIf { it.isNotBlank() }).joinToString(", ")
}
