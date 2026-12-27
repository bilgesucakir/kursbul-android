package com.kursbul.core.panel

import com.kursbul.core.applications.ApplicationStatuses
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.InstantSerializer
import com.kursbul.core.model.RejectionReason
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** One row of the kurum's Başvurular (API doc 19 `ProviderApplicationSummary`): the applicant's summary plus whether nobody of the kurum opened it yet. */
@Serializable
public data class ProviderApplicationRow(
    val id: String,
    val version: Int = 0,
    val status: ApplicationStatus = ApplicationStatus.UNKNOWN,
    val courseId: String? = null,
    val courseType: CourseType? = null,
    val courseName: String = "",
    val applicantFirstName: String = "",
    val applicantLastName: String = "",
    val applicantAge: Int = 0,
    val applicantGrade: Int? = null,
    @Serializable(with = InstantSerializer::class) val submittedAt: Instant? = null,
    val unseen: Boolean = false,
) {
    override fun toString(): String = "ProviderApplicationRow(id=$id, status=$status, unseen=$unseen)"
}

/** The list orders of doc 19 (`sort`), in the web's order. */
public enum class ApplicationSort { NEWEST, OLDEST, NAME_ASC, NAME_DESC, STATUS }

/** The status filter: [NEW] is the unseen list ("Yeni"), [ALL] has no filter, [status] is one status. */
public data class StatusFilter(val key: String) {
    val status: ApplicationStatus? get() = ApplicationStatus.entries.firstOrNull { it.name == key }

    public companion object {
        public val NEW: StatusFilter = StatusFilter("NEW")
        public val ALL: StatusFilter = StatusFilter("ALL")
        /** As web PROVIDER_STATUS_FILTERS: Yeni, Tüm durumlar, then every status a filter offers. */
        public val OPTIONS: List<StatusFilter> = listOf(NEW, ALL) + ApplicationStatuses.FILTER.map { StatusFilter(it.name) }
    }
}

/** The buttons one application offers (web `providerActions`, docs/tabs/panel-applications.md section 2). */
public data class ProviderActions(val review: Boolean, val tryout: Boolean, val accept: Boolean, val reject: Boolean, val remove: Boolean) {
    val any: Boolean get() = review || tryout || accept || reject || remove
}

/** A tryout invitation (doc 19): the Turkish day and clock become one instant. */
@Serializable
public data class TryoutInvitationRequest(
    val version: Int,
    @Serializable(with = InstantSerializer::class) val tryoutAt: Instant,
    val tryoutPlace: String,
    val tryoutNotes: String? = null,
)

@Serializable
public data class RejectRequest(val version: Int, val reason: RejectionReason? = null, val note: String? = null)

@Serializable
public data class RemoveRequest(val version: Int, val note: String? = null)

@Serializable
public data class VersionRequest(val version: Int)

/** What the tryout form says back: an empty set means it can be sent. */
public enum class TryoutProblem { DATE, TIME, PAST, PLACE, PLACE_LONG, NOTES_LONG }

/** The kurum's rules for applications, ported from web applications/status.ts and panel/applicationActions.ts. Pure: `now` is a parameter. */
public object PanelApplicationRules {
    public const val NOTE_MAX: Int = 500
    public const val PLACE_MAX: Int = 200
    public const val TRYOUT_NOTES_MAX: Int = 500
    public const val MESSAGE_MAX: Int = 2000

    /** Turkey has no daylight saving: the tryout clock is always this zone. */
    public val TURKEY: ZoneId = ZoneId.of("Europe/Istanbul")

    /** With no choice made: every application, newest first (web DEFAULT_PROVIDER_STATUS, owner 2026-12-23). */
    public val DEFAULT_STATUS: StatusFilter = StatusFilter.ALL

    /** The new ones are listed oldest first so nobody waits longest; every other list starts with the newest. */
    public fun defaultSort(filter: StatusFilter): ApplicationSort = if (filter == StatusFilter.NEW) ApplicationSort.OLDEST else ApplicationSort.NEWEST

    /** "Mesaj gönder" shows while the application is still going or accepted. */
    public val MESSAGE_STATUSES: Set<ApplicationStatus> =
        setOf(ApplicationStatus.SUBMITTED, ApplicationStatus.IN_REVIEW, ApplicationStatus.TRYOUT_PENDING, ApplicationStatus.ACCEPTED)

    private val OPEN = setOf(ApplicationStatus.SUBMITTED, ApplicationStatus.IN_REVIEW, ApplicationStatus.TRYOUT_PENDING)

    public fun actions(status: ApplicationStatus, tryoutRequired: Boolean): ProviderActions {
        val early = status == ApplicationStatus.SUBMITTED || status == ApplicationStatus.IN_REVIEW
        return ProviderActions(
            review = status == ApplicationStatus.SUBMITTED,
            tryout = early && tryoutRequired,
            accept = (early && !tryoutRequired) || status == ApplicationStatus.TRYOUT_PENDING,
            reject = status in OPEN,
            remove = status == ApplicationStatus.ACCEPTED,
        )
    }

    /** The doc 19 reasons in the order a kurum thinks of them; OTHER last. */
    public val REJECTION_REASONS: List<RejectionReason> = listOf(
        RejectionReason.DID_NOT_ATTEND_TRYOUT,
        RejectionReason.AGE_NOT_SUITABLE,
        RejectionReason.TRYOUT_RESULT,
        RejectionReason.COURSE_FULL,
        RejectionReason.OTHER,
    )

    /** The tryout's instant from "yyyy-MM-dd" and "HH:mm" on the Turkish clock, or null when either does not parse. */
    public fun tryoutInstant(date: String, time: String): Instant? = try {
        LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(TURKEY).toInstant()
    } catch (_: DateTimeParseException) {
        null
    }

    public fun validateTryout(date: String, time: String, place: String, notes: String, now: Instant): Set<TryoutProblem> = buildSet {
        if (date.isBlank()) add(TryoutProblem.DATE)
        if (time.isBlank()) add(TryoutProblem.TIME)
        if (date.isNotBlank() && time.isNotBlank()) {
            val at = tryoutInstant(date, time)
            if (at == null) add(TryoutProblem.DATE) else if (!at.isAfter(now)) add(TryoutProblem.PAST)
        }
        val p = place.trim()
        if (p.isEmpty()) add(TryoutProblem.PLACE) else if (p.length > PLACE_MAX) add(TryoutProblem.PLACE_LONG)
        if (notes.length > TRYOUT_NOTES_MAX) add(TryoutProblem.NOTES_LONG)
    }

    /** Call only after [validateTryout] came back empty. The note is left out when empty. */
    public fun tryoutRequest(date: String, time: String, place: String, notes: String, version: Int): TryoutInvitationRequest =
        TryoutInvitationRequest(version, requireNotNull(tryoutInstant(date, time)), place.trim(), notes.trim().ifEmpty { null })

    /** Reason and note are both optional; nothing is sent for an empty one. */
    public fun rejectRequest(reason: RejectionReason?, note: String, version: Int): RejectRequest = RejectRequest(version, reason, note.trim().ifEmpty { null })

    public fun removeRequest(note: String, version: Int): RemoveRequest = RemoveRequest(version, note.trim().ifEmpty { null })

    public fun noteTooLong(note: String): Boolean = note.length > NOTE_MAX

    /** The list call for a view (web toProviderListParams): Yeni asks for the unseen ones, Tüm durumlar for everything, a status for that status. */
    public fun query(filter: StatusFilter, sort: ApplicationSort, courseId: String?, page: Int, size: Int, q: String = ""): com.kursbul.core.api.ProviderApplicationQuery =
        com.kursbul.core.api.ProviderApplicationQuery(
            courseId = courseId,
            status = filter.status,
            unseen = if (filter == StatusFilter.NEW) true else null,
            sort = sort,
            page = page,
            size = size,
            q = q,
        )
}
