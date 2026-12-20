package com.kursbul.core.applications

import com.kursbul.core.model.ApplicationDetail
import com.kursbul.core.model.ApplicationStatus
import java.time.Instant

/** What the applicant may do in each status, and the little timeline of one application (web `src/applications/status.ts`, API doc 19 status machine). */
public object ApplicationStatuses {
    /** The statuses a filter offers: COURSE_DELETED is never set by the API today, UNKNOWN is not a status. */
    public val FILTER: List<ApplicationStatus> = listOf(
        ApplicationStatus.SUBMITTED,
        ApplicationStatus.IN_REVIEW,
        ApplicationStatus.TRYOUT_PENDING,
        ApplicationStatus.ACCEPTED,
        ApplicationStatus.REJECTED,
        ApplicationStatus.WITHDRAWN,
        ApplicationStatus.LEFT,
        ApplicationStatus.REMOVED,
    )

    private val OPEN = setOf(ApplicationStatus.SUBMITTED, ApplicationStatus.IN_REVIEW, ApplicationStatus.TRYOUT_PENDING)

    /** Still waiting for an answer from the kurum. */
    public fun isOpen(status: ApplicationStatus): Boolean = status in OPEN

    /** Başvuruyu geri çek: only while the answer is awaited. */
    public fun canWithdraw(status: ApplicationStatus): Boolean = isOpen(status)

    /** Kurstan ayrıl: only once accepted. */
    public fun canLeave(status: ApplicationStatus): Boolean = status == ApplicationStatus.ACCEPTED

    /** Health answers can be withdrawn while the detail still has a health block. */
    public fun canWithdrawHealth(app: ApplicationDetail): Boolean = app.health != null

    /** The tone of the status pill: green for good, red for a negative end, amber for "waiting for the tryout", grey for the rest (web `StatusText`). */
    public enum class Tone { OK, WARN, BAD, NEUTRAL }

    public fun tone(status: ApplicationStatus): Tone = when (status) {
        ApplicationStatus.ACCEPTED -> Tone.OK
        ApplicationStatus.TRYOUT_PENDING -> Tone.WARN
        ApplicationStatus.REJECTED,
        ApplicationStatus.WITHDRAWN,
        ApplicationStatus.LEFT,
        ApplicationStatus.REMOVED,
        ApplicationStatus.COURSE_DELETED,
        -> Tone.BAD
        ApplicationStatus.SUBMITTED, ApplicationStatus.IN_REVIEW, ApplicationStatus.UNKNOWN -> Tone.NEUTRAL
    }

    public enum class TimelineKey { SUBMITTED, ACCEPTED, ENDED }

    public data class TimelineEntry(val key: TimelineKey, val at: Instant, val status: ApplicationStatus? = null)

    private val ENDED = setOf(ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN, ApplicationStatus.LEFT, ApplicationStatus.REMOVED)

    /** The API gives dates, not a history list: sent, accepted, and the end (rejected, withdrawn, left, removed). Oldest first. */
    public fun timeline(app: ApplicationDetail): List<TimelineEntry> {
        val out = mutableListOf<TimelineEntry>()
        app.submittedAt?.let { out += TimelineEntry(TimelineKey.SUBMITTED, it) }
        app.acceptedAt?.let { out += TimelineEntry(TimelineKey.ACCEPTED, it) }
        val ended = app.finalStatusAt
        if (ended != null && app.status in ENDED) out += TimelineEntry(TimelineKey.ENDED, ended, app.status)
        return out.sortedBy { it.at }
    }
}
