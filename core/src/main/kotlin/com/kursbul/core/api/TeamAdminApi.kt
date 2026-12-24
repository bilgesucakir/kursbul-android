package com.kursbul.core.api

import com.kursbul.core.model.InstantSerializer
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
public data class TeamMember(
    val accountId: String,
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val role: String = "STAFF",
    @Serializable(with = InstantSerializer::class) val joinedAt: Instant? = null,
) {
    val fullName: String get() = "$firstName $lastName".trim()
}

@Serializable
public data class TeamInvitation(
    val id: String,
    val email: String = "",
    val role: String = "STAFF",
    @Serializable(with = InstantSerializer::class) val expiresAt: Instant? = null,
)

@Serializable
internal data class RoleRequest(val role: String)

@Serializable
internal data class InviteRequest(val email: String, val role: String)

/** `password` for an account with one, else the mailed `code` (doc 15 re-authentication). */
@Serializable
public data class DeleteProviderRequest(val password: String? = null, val code: String? = null)

/** Kurum › Ekip (owner only: 403 OWNER_ONLY for staff) and Kurum › Ayarlar (deleting the kurum). Ids in the path. */
public interface TeamAdmin {
    public suspend fun members(providerId: String): List<TeamMember>
    public suspend fun changeRole(providerId: String, accountId: String, role: String): TeamMember
    public suspend fun removeMember(providerId: String, accountId: String)
    public suspend fun invitations(providerId: String): List<TeamInvitation>
    /** The code goes to the invitee by e-mail; the answer never has it. */
    public suspend fun invite(providerId: String, email: String, role: String): TeamInvitation
    public suspend fun revoke(providerId: String, invitationId: String)
    public suspend fun sendDeletionCode(providerId: String)
    public suspend fun deleteProvider(providerId: String, proof: DeleteProviderRequest)
}

public class TeamAdminApi(private val api: ApiClient) : TeamAdmin {
    private fun base(providerId: String, vararg more: String) = listOf("providers", providerId) + more

    override suspend fun members(providerId: String): List<TeamMember> = api.get(base(providerId, "members"))
    override suspend fun changeRole(providerId: String, accountId: String, role: String): TeamMember =
        api.put(base(providerId, "members", accountId), RoleRequest(role))
    override suspend fun removeMember(providerId: String, accountId: String): Unit = api.delete(base(providerId, "members", accountId))
    override suspend fun invitations(providerId: String): List<TeamInvitation> = api.get(base(providerId, "invitations"))
    override suspend fun invite(providerId: String, email: String, role: String): TeamInvitation =
        api.post(base(providerId, "invitations"), InviteRequest(email, role))
    override suspend fun revoke(providerId: String, invitationId: String): Unit = api.delete(base(providerId, "invitations", invitationId))
    override suspend fun sendDeletionCode(providerId: String): Unit = api.postEmpty(base(providerId, "deletion-code"))
    override suspend fun deleteProvider(providerId: String, proof: DeleteProviderRequest): Unit =
        api.send(ApiRequest("DELETE", base(providerId), body = api.encode(DeleteProviderRequest.serializer(), proof))).let { }
}
