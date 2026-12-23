package com.kursbul.core.panel

import com.kursbul.core.model.Membership
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.model.PanelLocation
import java.time.Duration
import java.time.Instant

/** Where a Genel bakış line leads inside the panel. */
public enum class OverviewTarget { APPLICATIONS, TRYOUTS, MESSAGES, COURSES, COURSE, LOCATIONS, MEMBERSHIP }

/** One Genel bakış line (web `panel/overview.ts`): a fact, said by the app in words, and where its button goes. */
public sealed interface OverviewLine {
    public val target: OverviewTarget

    public data class NewApplications(val count: Long) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.APPLICATIONS }
    public data class Tryouts(val count: Long) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.TRYOUTS }

    /** [more]: the kurum has more threads than the page read, so the number is "n+". */
    public data class UnreadThreads(val count: Int, val more: Boolean) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.MESSAGES }
    public data class DraftOne(val courseId: String, val name: String) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.COURSE }
    public data class DraftMany(val count: Int) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.COURSES }
    public data class NotAcceptingOne(val courseId: String, val name: String) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.COURSE }
    public data class NotAcceptingMany(val count: Int) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.COURSES }
    public data class NoPinOne(val name: String) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.LOCATIONS }
    public data class NoPinMany(val count: Int) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.LOCATIONS }
    public data class FreeEnds(val at: Instant) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.MEMBERSHIP }
    public data class EndsSoon(val at: Instant) : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.MEMBERSHIP }
    public data object Grace : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.MEMBERSHIP }
    public data object NoMembership : OverviewLine { override val target: OverviewTarget get() = OverviewTarget.MEMBERSHIP }
}

/** The rules of web `panel/overview.ts`, as pure functions over what the API returned. */
public object Overview {
    /** Up to this many courses or locations get a line each; more are counted in one line. */
    public const val MAX_SINGLE_LINES: Int = 3

    /** The first page of threads read for the unread count (the API has no unread count). */
    public const val THREAD_PAGE: Int = 100

    /** The free period and a running plan are mentioned this long before they end. */
    public val MEMBERSHIP_NOTICE: Duration = Duration.ofDays(30)

    public fun applications(unseen: Long): List<OverviewLine> = if (unseen > 0) listOf(OverviewLine.NewApplications(unseen)) else emptyList()

    public fun tryouts(waiting: Long): List<OverviewLine> = if (waiting > 0) listOf(OverviewLine.Tryouts(waiting)) else emptyList()

    public fun messages(unreadCounts: List<Int>, totalElements: Long): List<OverviewLine> {
        val count = unreadCounts.count { it > 0 }
        return if (count == 0) emptyList() else listOf(OverviewLine.UnreadThreads(count, totalElements > unreadCounts.size))
    }

    /** Drafts, then published courses that do not accept applications. */
    public fun courses(courses: List<PanelCourse>): List<OverviewLine> {
        val drafts = courses.filter { it.status == "DRAFT" }
        val closed = courses.filter { it.status == "PUBLISHED" && !it.acceptingApplications }
        return buildList {
            if (drafts.size in 1..MAX_SINGLE_LINES) drafts.forEach { add(OverviewLine.DraftOne(it.id, it.name)) }
            else if (drafts.size > MAX_SINGLE_LINES) add(OverviewLine.DraftMany(drafts.size))
            if (closed.size in 1..MAX_SINGLE_LINES) closed.forEach { add(OverviewLine.NotAcceptingOne(it.id, it.name)) }
            else if (closed.size > MAX_SINGLE_LINES) add(OverviewLine.NotAcceptingMany(closed.size))
        }
    }

    /** Locations without a pin on the map. */
    public fun locations(locations: List<PanelLocation>): List<OverviewLine> {
        val missing = locations.filter { !it.hasCoordinates }
        return when {
            missing.isEmpty() -> emptyList()
            missing.size <= MAX_SINGLE_LINES -> missing.map { OverviewLine.NoPinOne(locationName(it)) }
            else -> listOf(OverviewLine.NoPinMany(missing.size))
        }
    }

    public fun locationName(l: PanelLocation): String = l.label?.takeIf { it.isNotBlank() } ?: l.addressLine?.takeIf { it.isNotBlank() } ?: l.districtName

    /**
     * Only while plans are enforced and only when something needs an answer: the free month or a plan that ends soon without
     * renewing, a grace period, or no membership. Before launch nothing is said about the plan.
     */
    public fun membership(m: Membership, now: Instant = Instant.now()): List<OverviewLine> {
        if (!m.enforce) return emptyList()
        fun soon(at: Instant?): Boolean = at != null && !Duration.between(now, at).minus(MEMBERSHIP_NOTICE).isPositive
        val at = m.expiresAt
        return when {
            m.state == "ACTIVE" && m.freeTrial && at != null && soon(at) -> listOf(OverviewLine.FreeEnds(at))
            m.state == "ACTIVE" && at != null && m.autoRenew != true && soon(at) -> listOf(OverviewLine.EndsSoon(at))
            m.state == "GRACE" -> listOf(OverviewLine.Grace)
            m.state == "NONE" -> listOf(OverviewLine.NoMembership)
            else -> emptyList()
        }
    }
}
