package com.kursbul.core.api

import com.kursbul.core.model.Membership
import com.kursbul.core.model.Page
import com.kursbul.core.model.PanelApplicationRow
import com.kursbul.core.model.PanelConversation
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.model.PanelLocation
import com.kursbul.core.model.ProviderSummary

/** The kurum side's reads for the panel start (web `providerApi`, `courseApi`, `providerApplicationApi`, `providerChatApi`). */
public interface Providers {
    /** `GET /accounts/{id}/provider`; 404 NO_PROVIDER when the account manages none. */
    public suspend fun forAccount(accountId: String): ProviderSummary

    public suspend fun membership(providerId: String): Membership

    public suspend fun locations(providerId: String): List<PanelLocation>

    /** Every status, archived too, newest first. */
    public suspend fun courses(providerId: String, size: Int = 100): Page<PanelCourse>

    /** [unseen] true counts the applications nobody in the kurum has opened (the menu number, with size 1). */
    public suspend fun applications(providerId: String, status: String? = null, unseen: Boolean? = null, size: Int = 1): Page<PanelApplicationRow>

    public suspend fun conversations(providerId: String, size: Int): Page<PanelConversation>
}

public class ProviderApi(private val api: ApiClient) : Providers {
    override suspend fun forAccount(accountId: String): ProviderSummary = api.get(listOf("accounts", accountId, "provider"))

    override suspend fun membership(providerId: String): Membership = api.get(listOf("providers", providerId, "membership"))

    override suspend fun locations(providerId: String): List<PanelLocation> = api.get(listOf("providers", providerId, "locations"))

    override suspend fun courses(providerId: String, size: Int): Page<PanelCourse> =
        api.get(listOf("providers", providerId, "courses"), listOf("page" to "0", "size" to size.toString()))

    override suspend fun applications(providerId: String, status: String?, unseen: Boolean?, size: Int): Page<PanelApplicationRow> =
        api.get(
            listOf("providers", providerId, "applications"),
            buildList {
                status?.let { add("status" to it) }
                unseen?.let { add("unseen" to it.toString()) }
                add("page" to "0")
                add("size" to size.toString())
            },
        )

    override suspend fun conversations(providerId: String, size: Int): Page<PanelConversation> =
        api.get(listOf("providers", providerId, "conversations"), listOf("sort" to "NEWEST", "page" to "0", "size" to size.toString()))
}
