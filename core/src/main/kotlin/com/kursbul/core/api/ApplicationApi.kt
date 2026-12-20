package com.kursbul.core.api

import com.kursbul.core.model.ApplicationDetail
import com.kursbul.core.model.ApplicationRequest
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ApplicationSummary
import com.kursbul.core.model.Page

/** What the apply flow and Başvurularım need from the API (doc 19). A fake replaces it in tests. The account id is always in the path; there is no `/me`. */
public interface Applications {
    /** `POST /accounts/{accountId}/applications` (201, the new application). The error codes are in doc 19 "The checks, in this order". */
    public suspend fun submit(accountId: String, request: ApplicationRequest): ApplicationDetail

    /** `GET /accounts/{accountId}/applications`: newest first; [status] filters, [page] counts from 0. */
    public suspend fun list(accountId: String, status: ApplicationStatus?, page: Int, size: Int = SearchApi.PAGE_SIZE): Page<ApplicationSummary>

    /** `GET .../{applicationId}`: the tryout is in the answer only while the application waits for it. */
    public suspend fun get(accountId: String, applicationId: String): ApplicationDetail

    /** `POST .../{applicationId}/withdraw`: only while SUBMITTED, IN_REVIEW or TRYOUT_PENDING (else 409 `INVALID_STATUS_TRANSITION`). */
    public suspend fun withdraw(accountId: String, applicationId: String): ApplicationDetail

    /** `POST .../{applicationId}/leave`: only from ACCEPTED. */
    public suspend fun leave(accountId: String, applicationId: String): ApplicationDetail

    /** `DELETE .../{applicationId}/health-consent` (204): deletes the health answers, the application stays. 404 `HEALTH_CONSENT_NOT_FOUND`. */
    public suspend fun withdrawHealthConsent(accountId: String, applicationId: String)
}

public class ApplicationApi(private val api: ApiClient) : Applications {
    override suspend fun submit(accountId: String, request: ApplicationRequest): ApplicationDetail =
        api.post(listOf("accounts", accountId, "applications"), request)

    override suspend fun list(accountId: String, status: ApplicationStatus?, page: Int, size: Int): Page<ApplicationSummary> {
        val query = buildList {
            if (status != null && status != ApplicationStatus.UNKNOWN) add("status" to status.name)
            add("page" to page.toString())
            add("size" to size.toString())
        }
        return api.get(listOf("accounts", accountId, "applications"), query)
    }

    override suspend fun get(accountId: String, applicationId: String): ApplicationDetail =
        api.get(listOf("accounts", accountId, "applications", applicationId))

    override suspend fun withdraw(accountId: String, applicationId: String): ApplicationDetail =
        api.request(ApiRequest("POST", listOf("accounts", accountId, "applications", applicationId, "withdraw")), ApplicationDetail.serializer())

    override suspend fun leave(accountId: String, applicationId: String): ApplicationDetail =
        api.request(ApiRequest("POST", listOf("accounts", accountId, "applications", applicationId, "leave")), ApplicationDetail.serializer())

    override suspend fun withdrawHealthConsent(accountId: String, applicationId: String): Unit =
        api.delete(listOf("accounts", accountId, "applications", applicationId, "health-consent"))
}
