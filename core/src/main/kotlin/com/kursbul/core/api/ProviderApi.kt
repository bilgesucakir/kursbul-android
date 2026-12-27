package com.kursbul.core.api

import com.kursbul.core.model.AcceptingRequest
import com.kursbul.core.model.CourseCounts
import com.kursbul.core.model.CourseSort
import com.kursbul.core.model.CourseStatus
import com.kursbul.core.model.Membership
import com.kursbul.core.model.ProviderCourse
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

    /** Hands in a Google Play purchase; the API checks it with Google and answers the new membership (owner only, API doc 27). */
    public suspend fun attachGooglePurchase(providerId: String, purchaseToken: String): Membership

    public suspend fun locations(providerId: String): List<PanelLocation>

    /** Every status, archived too, newest first. */
    public suspend fun courses(providerId: String, size: Int = 100): Page<PanelCourse>

    /** [unseen] true counts the applications nobody in the kurum has opened (the menu number, with size 1). */
    public suspend fun applications(providerId: String, status: String? = null, unseen: Boolean? = null, size: Int = 1): Page<PanelApplicationRow>

    public suspend fun conversations(providerId: String, size: Int): Page<PanelConversation>

    // ---- Kurslar (API doc 16, web courseApi)

    public suspend fun courseCounts(providerId: String): CourseCounts

    /** One page of the Kurslar list; [status] null is every status. */
    public suspend fun coursePage(providerId: String, status: CourseStatus?, sort: CourseSort, page: Int, size: Int, q: String = ""): Page<PanelCourse>

    public suspend fun course(providerId: String, courseId: String): ProviderCourse

    public suspend fun publish(providerId: String, courseId: String)

    /** Back to a draft (Taslağa al). */
    public suspend fun unpublish(providerId: String, courseId: String)

    public suspend fun archive(providerId: String, courseId: String)

    /** A new draft with the same fields; answers the copy. */
    public suspend fun duplicate(providerId: String, courseId: String): ProviderCourse

    public suspend fun deleteCourse(providerId: String, courseId: String)

    public suspend fun setAccepting(providerId: String, courseId: String, accepting: Boolean, version: Int): ProviderCourse

    /** A new course, saved as a draft. */
    public suspend fun createCourse(providerId: String, body: com.kursbul.core.panel.CourseRequest): ProviderCourse

    /** Saves the whole course; [body] carries the version it was loaded with (409 STALE_VERSION when someone saved first). */
    public suspend fun updateCourse(providerId: String, courseId: String, body: com.kursbul.core.panel.CourseRequest): ProviderCourse
}

public class ProviderApi(private val api: ApiClient) : Providers {
    override suspend fun forAccount(accountId: String): ProviderSummary = api.get(listOf("accounts", accountId, "provider"))

    override suspend fun membership(providerId: String): Membership = api.get(listOf("providers", providerId, "membership"))

    override suspend fun attachGooglePurchase(providerId: String, purchaseToken: String): Membership =
        api.post<GooglePurchaseRequest, Membership>(listOf("providers", providerId, "membership", "google"), GooglePurchaseRequest(purchaseToken))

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

    private fun coursePath(providerId: String, courseId: String, vararg more: String) = listOf("providers", providerId, "courses", courseId) + more

    override suspend fun courseCounts(providerId: String): CourseCounts = api.get(listOf("providers", providerId, "courses", "counts"))

    override suspend fun coursePage(providerId: String, status: CourseStatus?, sort: CourseSort, page: Int, size: Int, q: String): Page<PanelCourse> =
        api.get(
            listOf("providers", providerId, "courses"),
            buildList {
                status?.let { add("status" to it.name) }
                if (q.isNotBlank()) add("q" to q)
                add("sort" to sort.name)
                add("page" to page.toString())
                add("size" to size.toString())
            },
        )

    override suspend fun course(providerId: String, courseId: String): ProviderCourse = api.get(coursePath(providerId, courseId))

    override suspend fun publish(providerId: String, courseId: String): Unit = api.postEmpty(coursePath(providerId, courseId, "publish"))

    override suspend fun unpublish(providerId: String, courseId: String): Unit = api.postEmpty(coursePath(providerId, courseId, "unpublish"))

    override suspend fun archive(providerId: String, courseId: String): Unit = api.postEmpty(coursePath(providerId, courseId, "archive"))

    override suspend fun duplicate(providerId: String, courseId: String): ProviderCourse =
        api.request(ApiRequest("POST", coursePath(providerId, courseId, "duplicate")), ProviderCourse.serializer())

    override suspend fun deleteCourse(providerId: String, courseId: String): Unit = api.delete(coursePath(providerId, courseId))

    override suspend fun setAccepting(providerId: String, courseId: String, accepting: Boolean, version: Int): ProviderCourse =
        api.put(coursePath(providerId, courseId, "accepting-applications"), AcceptingRequest(accepting, version))

    override suspend fun createCourse(providerId: String, body: com.kursbul.core.panel.CourseRequest): ProviderCourse =
        api.post(listOf("providers", providerId, "courses"), body)

    override suspend fun updateCourse(providerId: String, courseId: String, body: com.kursbul.core.panel.CourseRequest): ProviderCourse =
        api.put(coursePath(providerId, courseId), body)
}

@kotlinx.serialization.Serializable
internal data class GooglePurchaseRequest(val purchaseToken: String)
