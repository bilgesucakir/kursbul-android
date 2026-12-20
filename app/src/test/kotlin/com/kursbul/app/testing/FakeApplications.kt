package com.kursbul.app.testing

import com.kursbul.core.api.Applications
import com.kursbul.core.model.ApplicantAnswer
import com.kursbul.core.model.ApplicationDetail
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.ApplicationRequest
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ApplicationSummary
import com.kursbul.core.model.Page

/** Made-up application (no real person). */
fun applicationDetail(id: String = "app-1", status: ApplicationStatus = ApplicationStatus.SUBMITTED) = ApplicationDetail(
    id = id,
    status = status,
    courseId = "c1",
    courseName = "Kurs c1",
    providerName = "Örnek Kulüp",
    applicant = ApplicantAnswer(firstName = "Deneme", lastName = "Kisi", age = 10),
    relationship = ApplicationRelationship.CHILD,
)

fun applicationSummary(id: String, status: ApplicationStatus = ApplicationStatus.SUBMITTED) =
    ApplicationSummary(id = id, status = status, courseId = "c1", courseName = "Kurs $id", providerName = "Örnek Kulüp")

/** A page of [count] applications numbered from [from]. */
fun applicationsPage(page: Int, totalPages: Int, from: Int, count: Int, total: Long = totalPages * 2L, status: ApplicationStatus = ApplicationStatus.SUBMITTED) =
    Page(items = (from until from + count).map { applicationSummary("a$it", status) }, page = page, size = count, totalElements = total, totalPages = totalPages)

/** A scriptable [Applications]: every call is recorded in [calls] by name only (never an answer of a person). */
class FakeApplications : Applications {
    val calls = mutableListOf<String>()
    val submitted = mutableListOf<ApplicationRequest>()

    var onSubmit: suspend (ApplicationRequest) -> ApplicationDetail = { applicationDetail("new-1") }
    var onList: suspend (ApplicationStatus?, Int) -> Page<ApplicationSummary> = { _, _ -> Page() }
    var onGet: suspend (String) -> ApplicationDetail = { applicationDetail(it) }
    var onWithdraw: suspend (String) -> ApplicationDetail = { applicationDetail(it, ApplicationStatus.WITHDRAWN) }
    var onLeave: suspend (String) -> ApplicationDetail = { applicationDetail(it, ApplicationStatus.LEFT) }
    var onWithdrawHealth: suspend (String) -> Unit = { }

    override suspend fun submit(accountId: String, request: ApplicationRequest): ApplicationDetail {
        calls += "submit"
        submitted += request
        return onSubmit(request)
    }

    override suspend fun list(accountId: String, status: ApplicationStatus?, page: Int, size: Int): Page<ApplicationSummary> {
        calls += "list ${status ?: "ALL"} $page"
        return onList(status, page)
    }

    override suspend fun get(accountId: String, applicationId: String): ApplicationDetail {
        calls += "get $applicationId"
        return onGet(applicationId)
    }

    override suspend fun withdraw(accountId: String, applicationId: String): ApplicationDetail {
        calls += "withdraw $applicationId"
        return onWithdraw(applicationId)
    }

    override suspend fun leave(accountId: String, applicationId: String): ApplicationDetail {
        calls += "leave $applicationId"
        return onLeave(applicationId)
    }

    override suspend fun withdrawHealthConsent(accountId: String, applicationId: String) {
        calls += "withdrawHealth $applicationId"
        onWithdrawHealth(applicationId)
    }
}
