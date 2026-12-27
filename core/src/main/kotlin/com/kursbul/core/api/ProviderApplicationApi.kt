package com.kursbul.core.api

import com.kursbul.core.model.ApplicationDetail
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.Conversation
import com.kursbul.core.model.Page
import com.kursbul.core.panel.ApplicationSort
import com.kursbul.core.panel.ProviderApplicationRow
import com.kursbul.core.panel.RejectRequest
import com.kursbul.core.panel.RemoveRequest
import com.kursbul.core.panel.TryoutInvitationRequest
import com.kursbul.core.panel.VersionRequest
import kotlinx.serialization.Serializable

/** What a kurum's list asks for (doc 19): [courseId] only on the all-courses list; [unseen] true = only the new ones. */
public data class ProviderApplicationQuery(
    val courseId: String? = null,
    val status: ApplicationStatus? = null,
    val unseen: Boolean? = null,
    /** A part of the applicant's name. */
    val q: String = "",
    val sort: ApplicationSort = ApplicationSort.NEWEST,
    val page: Int = 0,
    val size: Int = 10,
)

/** The kurum side of applications (API doc 19), OWNER and STAFF alike. Every action sends the `version` read (409 STALE_VERSION otherwise). */
public interface ProviderApplications {
    /** `GET /providers/{id}/applications`, or `/providers/{id}/courses/{courseId}/applications` when [oneCourse] is given. */
    public suspend fun list(providerId: String, query: ProviderApplicationQuery, oneCourse: String? = null): Page<ProviderApplicationRow>

    /** Opening it marks it seen for the whole kurum. Health answers are in it. */
    public suspend fun get(providerId: String, applicationId: String): ApplicationDetail
    public suspend fun review(providerId: String, applicationId: String, version: Int): ApplicationDetail
    public suspend fun tryout(providerId: String, applicationId: String, body: TryoutInvitationRequest): ApplicationDetail
    public suspend fun accept(providerId: String, applicationId: String, version: Int): ApplicationDetail
    public suspend fun reject(providerId: String, applicationId: String, body: RejectRequest): ApplicationDetail
    public suspend fun remove(providerId: String, applicationId: String, body: RemoveRequest): ApplicationDetail

    /** "Mesaj gönder" (doc 21): opens the conversation with the account that applied, or goes on with the one there is. */
    public suspend fun message(providerId: String, applicationId: String, body: String): Conversation
}

@Serializable
internal data class ApplicationMessageRequest(val body: String)

public class ProviderApplicationApi(private val api: ApiClient) : ProviderApplications {
    override suspend fun message(providerId: String, applicationId: String, body: String): Conversation =
        api.post(listOf("providers", providerId, "applications", applicationId, "conversation"), ApplicationMessageRequest(body))

    private fun one(providerId: String, applicationId: String, vararg more: String): List<String> =
        listOf("providers", providerId, "applications", applicationId) + more

    override suspend fun list(providerId: String, query: ProviderApplicationQuery, oneCourse: String?): Page<ProviderApplicationRow> {
        val params = buildList {
            if (oneCourse == null && query.courseId != null) add("courseId" to query.courseId)
            if (query.status != null && query.status != ApplicationStatus.UNKNOWN) add("status" to query.status.name)
            if (query.unseen != null) add("unseen" to query.unseen.toString())
            if (query.q.isNotBlank()) add("q" to query.q)
            add("sort" to query.sort.name)
            add("page" to query.page.toString())
            add("size" to query.size.toString())
        }
        val path = if (oneCourse == null) listOf("providers", providerId, "applications") else listOf("providers", providerId, "courses", oneCourse, "applications")
        return api.get(path, params)
    }

    override suspend fun get(providerId: String, applicationId: String): ApplicationDetail = api.get(one(providerId, applicationId))

    override suspend fun review(providerId: String, applicationId: String, version: Int): ApplicationDetail =
        api.post(one(providerId, applicationId, "review"), VersionRequest(version))

    override suspend fun tryout(providerId: String, applicationId: String, body: TryoutInvitationRequest): ApplicationDetail =
        api.post(one(providerId, applicationId, "tryout-invitation"), body)

    override suspend fun accept(providerId: String, applicationId: String, version: Int): ApplicationDetail =
        api.post(one(providerId, applicationId, "accept"), VersionRequest(version))

    override suspend fun reject(providerId: String, applicationId: String, body: RejectRequest): ApplicationDetail =
        api.post(one(providerId, applicationId, "reject"), body)

    override suspend fun remove(providerId: String, applicationId: String, body: RemoveRequest): ApplicationDetail =
        api.post(one(providerId, applicationId, "remove"), body)
}
