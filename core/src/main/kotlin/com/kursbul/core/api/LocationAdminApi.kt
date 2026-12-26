package com.kursbul.core.api

import kotlinx.serialization.Serializable

/** A saved stop near a venue (doc 15). */
@Serializable
public data class AdminTransitStop(
    val id: String,
    val stopName: String = "",
    val mode: String = "OTHER",
    val lineRefs: List<String> = emptyList(),
    val distanceM: Int? = null,
    val wheelchair: String = "UNKNOWN",
)

/** `GET /providers/{id}/locations` row with everything the form needs (doc 15 `LocationResponse`). */
@Serializable
public data class AdminLocation(
    val id: String,
    val version: Int = 0,
    val label: String? = null,
    val addressLine: String? = null,
    val showExactAddress: Boolean = false,
    val districtId: Int = 0,
    val districtName: String = "",
    val cityId: Int = 0,
    val cityName: String = "",
    val neighborhoodId: Int? = null,
    val neighborhoodName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val hasCoordinates: Boolean = false,
    val primary: Boolean = false,
    val accessibility: Map<String, Boolean> = emptyMap(),
    val otherAccessibilityText: String? = null,
    val transitStops: List<AdminTransitStop> = emptyList(),
)

@Serializable
public data class LocationRequest(
    val version: Int? = null,
    val label: String?,
    val addressLine: String?,
    val districtId: Int,
    val neighborhoodId: Int,
    val latitude: Double?,
    val longitude: Double?,
    val showExactAddress: Boolean,
    val primary: Boolean,
    val accessibility: Map<String, Boolean>,
    val otherAccessibilityText: String?,
)

@Serializable
public data class GeocodeCandidate(val lat: Double, val lng: Double, val label: String = "", val precision: String = "")

@Serializable
public data class GeocodeResult(val candidates: List<GeocodeCandidate> = emptyList(), val attribution: String = "")

@Serializable
internal data class GeocodeRequest(val addressLine: String, val neighborhoodId: Int)

/** A stop the person ticked among the suggestions; it comes from the map, so the lines and the wheelchair access are unknown. */
@Serializable
public data class TransitStopRequest(
    val stopName: String,
    val mode: String,
    val distanceM: Int,
    val lineRefs: List<String>,
    val wheelchair: String,
    val source: String,
) {
    public constructor(s: com.kursbul.core.panel.NearbyStop) : this(s.name, s.mode, s.distanceM, emptyList(), "UNKNOWN", "OSM")
}

/** Kurum › Konumlar. Ids in the path. */
public interface LocationAdmin {
    public suspend fun list(providerId: String): List<AdminLocation>
    public suspend fun create(providerId: String, body: LocationRequest): AdminLocation
    public suspend fun update(providerId: String, locationId: String, body: LocationRequest): AdminLocation
    /** 409 LOCATION_IN_USE while a course that is not archived uses it. */
    public suspend fun delete(providerId: String, locationId: String)
    /** Suggestions only; 502/503 mean "place the pin by hand". */
    public suspend fun geocode(providerId: String, addressLine: String, neighborhoodId: Int): GeocodeResult
    public suspend fun addStop(providerId: String, locationId: String, body: TransitStopRequest): AdminTransitStop
    public suspend fun deleteStop(providerId: String, locationId: String, stopId: String)
}

public class LocationAdminApi(private val api: ApiClient) : LocationAdmin {
    private fun base(providerId: String, vararg more: String) = listOf("providers", providerId, "locations") + more

    override suspend fun list(providerId: String): List<AdminLocation> = api.get(base(providerId))
    override suspend fun create(providerId: String, body: LocationRequest): AdminLocation = api.post(base(providerId), body)
    override suspend fun update(providerId: String, locationId: String, body: LocationRequest): AdminLocation = api.put(base(providerId, locationId), body)
    override suspend fun delete(providerId: String, locationId: String): Unit = api.delete(base(providerId, locationId))
    override suspend fun geocode(providerId: String, addressLine: String, neighborhoodId: Int): GeocodeResult =
        api.post(base(providerId, "geocode"), GeocodeRequest(addressLine, neighborhoodId))
    override suspend fun addStop(providerId: String, locationId: String, body: TransitStopRequest): AdminTransitStop =
        api.post(base(providerId, locationId, "transit-stops"), body)
    override suspend fun deleteStop(providerId: String, locationId: String, stopId: String): Unit =
        api.delete(base(providerId, locationId, "transit-stops", stopId))
}
