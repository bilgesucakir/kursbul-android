package com.kursbul.core.api

import com.kursbul.core.model.ImageRef
import com.kursbul.core.model.ProviderType
import com.kursbul.core.model.WorkingHours
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
public data class KeyPerson(val name: String = "", val title: String? = null, val phone: String? = null, val email: String? = null)

@Serializable
public data class Completeness(val complete: Boolean = true, val missing: List<String> = emptyList())

/** `GET /providers/{id}` (doc 15): the kurum's own details. The update is a full replace. */
@Serializable
public data class ProviderDetail(
    val id: String,
    val version: Int = 0,
    val monthlySummaryEmail: Boolean = true,
    val providerType: ProviderType = ProviderType.UNKNOWN,
    val name: String = "",
    val description: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val website: String? = null,
    val socialLinks: Map<String, String> = emptyMap(),
    val workingHours: WorkingHours? = null,
    val workingHoursText: String? = null,
    val ageMin: Int? = null,
    val ageMax: Int? = null,
    val activitiesText: String? = null,
    val activeAthleteCount: Int? = null,
    val worksWithDisabilities: Boolean? = null,
    val disabilityApproach: String? = null,
    val disabilityTypes: List<String> = emptyList(),
    val disabilityOtherText: String? = null,
    val staffExperienceText: String? = null,
    val disabilityNotes: String? = null,
    val keyPeople: List<KeyPerson> = emptyList(),
    val logo: ImageRef? = null,
    val myRole: String? = null,
    val completeness: Completeness = Completeness(),
)

/** A district an INDIVIDUAL kurum serves (doc 15 "Service areas"). */
@Serializable
public data class ServiceArea(val districtId: Int, val districtName: String = "", val cityId: Int? = null, val cityName: String? = null)

@Serializable
public data class ServiceAreasRequest(val districtIds: List<Int>)

@Serializable
public data class AcceptInvitationRequest(val token: String)

/** Kurum › Bilgiler (and later Konumlar, Ekip, Ayarlar) on the kurum side. Ids in the path, never /me. */
public interface ProviderAdmin {
    /** `POST /providers` with `ProviderForms.createRequest`; 409 ALREADY_PROVIDER_MEMBER when the account has a kurum. */
    public suspend fun create(body: JsonObject): ProviderDetail

    /** Joins the kurum of an e-mailed invitation code; the account's e-mail must be the invited one. */
    public suspend fun acceptInvitation(token: String): ProviderDetail
    public suspend fun get(providerId: String): ProviderDetail
    /** [body] is built by `ProviderForms.request` with every field, nulls included (a full replace). */
    public suspend fun update(providerId: String, body: JsonObject): ProviderDetail
    public suspend fun uploadLogo(providerId: String, file: FilePart): ImageRef
    public suspend fun deleteLogo(providerId: String)
    public suspend fun serviceAreas(providerId: String): List<ServiceArea>
    public suspend fun setServiceAreas(providerId: String, districtIds: List<Int>): List<ServiceArea>
}

public class ProviderAdminApi(private val api: ApiClient) : ProviderAdmin {
    private fun base(providerId: String, vararg more: String) = listOf("providers", providerId) + more

    override suspend fun create(body: JsonObject): ProviderDetail = api.post(listOf("providers"), body)
    override suspend fun acceptInvitation(token: String): ProviderDetail =
        api.post(listOf("provider-invitations", "accept"), AcceptInvitationRequest(token))
    override suspend fun get(providerId: String): ProviderDetail = api.get(base(providerId))
    override suspend fun update(providerId: String, body: JsonObject): ProviderDetail = api.put(base(providerId), body)
    override suspend fun uploadLogo(providerId: String, file: FilePart): ImageRef = api.putFile(base(providerId, "logo"), file)
    override suspend fun deleteLogo(providerId: String): Unit = api.delete(base(providerId, "logo"))
    override suspend fun serviceAreas(providerId: String): List<ServiceArea> = api.get(base(providerId, "service-areas"))
    override suspend fun setServiceAreas(providerId: String, districtIds: List<Int>): List<ServiceArea> =
        api.put(base(providerId, "service-areas"), ServiceAreasRequest(districtIds))
}
