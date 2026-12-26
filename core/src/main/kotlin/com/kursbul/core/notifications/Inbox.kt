package com.kursbul.core.notifications

import com.kursbul.core.model.AppNotification
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** What a notification is about, for the colour and icon of its badge (web `notificationKind`). */
public enum class NotificationKind { APPLICATION, MESSAGE, SPACE, DUES, CANCEL, MATCH, OTHER }

/** Where opening a notification goes on the user side (web `notificationLink`, not the manager side). */
public sealed interface NotificationTarget {
    public data object MyCourses : NotificationTarget
    public data class Space(val courseId: String, val events: Boolean) : NotificationTarget
    /** A conversation, or the Mesajlar list when the notification names none. */
    public data class Conversation(val conversationId: String?) : NotificationTarget
    public data class Course(val courseId: String) : NotificationTarget
    public data class Application(val applicationId: String) : NotificationTarget
    /** The kurum side: a course of the panel on its Üyeler tab (a join request). */
    public data class CourseMembers(val courseId: String) : NotificationTarget
}

/** The sentence of a notification for the user side (web `notificationText`); the app turns it into words. */
public sealed interface NotificationSentence {
    public data class Simple(val key: String) : NotificationSentence
    public data class DuesFirst(val course: String, val from: Int, val to: Int, val month: YearMonth?) : NotificationSentence
    public data class DuesLast(val course: String) : NotificationSentence
}

/** A day of the list: "Bugün", "Dün", or the date (with the year when it is not this year). */
public sealed interface DayLabel {
    public data object Today : DayLabel
    public data object Yesterday : DayLabel
    public data class Date(val date: LocalDate, val withYear: Boolean) : DayLabel
}

/** The user's Bildirimler page (web NotificationsView, `space/display.ts`): kind, sentence, target and day, in Istanbul time. */
public object Inbox {
    public val ZONE: ZoneId = ZoneId.of("Europe/Istanbul")

    private val ENDED = setOf("REJECTED", "REMOVED", "WITHDRAWN", "LEFT", "COURSE_UNAVAILABLE", "HEALTH_CONSENT_WITHDRAWN")

    /** Statuses the user side has its own sentence for; any other is "Yeni bildirim". */
    public val USER_APP: Set<String> = setOf("SUBMITTED", "IN_REVIEW", "TRYOUT_PENDING", "ACCEPTED", "REJECTED", "REMOVED", "WITHDRAWN", "LEFT")
    public val USER_JOIN: Set<String> = setOf("ACCEPTED", "REJECTED", "EXPIRED", "WITHDRAWN", "PENDING")

    /** The kurum side has its own sentence for these (web `managerApp`, `managerJoin`); others are "mapp.other" / "mjoin.other". */
    public val MANAGER_APP: Set<String> = setOf("SUBMITTED", "WITHDRAWN", "LEFT")
    public val MANAGER_JOIN: Set<String> = setOf("PENDING", "WITHDRAWN")

    private fun isJoin(n: AppNotification) = n.payload.kind == "COURSE_JOIN"

    public fun kind(n: AppNotification): NotificationKind {
        val status = n.payload.status.orEmpty()
        if (isJoin(n)) return if (status in ENDED) NotificationKind.CANCEL else NotificationKind.APPLICATION
        return when (n.type) {
            "NEW_MESSAGE" -> NotificationKind.MESSAGE
            "NEW_ANNOUNCEMENT", "NEW_EVENT" -> NotificationKind.SPACE
            "DUES_REMINDER" -> NotificationKind.DUES
            "NEW_COURSE_MATCH" -> NotificationKind.MATCH
            "APPLICATION_STATUS" -> if (status in ENDED) NotificationKind.CANCEL else NotificationKind.APPLICATION
            "NEW_APPLICATION", "TRYOUT_INVITE" -> NotificationKind.APPLICATION
            else -> NotificationKind.OTHER
        }
    }

    /** The payment days, clamped to the length of the reminder's month. */
    private fun duesFirst(course: String, start: Int, end: Int, periodStart: String?): NotificationSentence {
        val month = periodStart?.let { runCatching { YearMonth.from(LocalDate.parse(it)) }.getOrNull() }
        val last = if (month == null) end else minOf(end, month.lengthOfMonth())
        return NotificationSentence.DuesFirst(course, minOf(start, last), last, month)
    }

    /** Keys: "join.STATUS", "app.STATUS", or the type ("NEW_EVENT"...), "HEALTH_CONSENT_WITHDRAWN", "COURSE_UNAVAILABLE", "other". */
    /** The sentence, worded for the side that reads it ([manager]: a kurum manager, web `notificationText`). */
    public fun sentence(n: AppNotification, manager: Boolean = false): NotificationSentence {
        val p = n.payload
        val status = p.status.orEmpty()
        val other = NotificationSentence.Simple("other")
        if (isJoin(n)) {
            if (manager) return NotificationSentence.Simple(if (status in MANAGER_JOIN) "mjoin.$status" else "mjoin.other")
            return if (status in USER_JOIN) NotificationSentence.Simple("join.$status") else other
        }
        return when (n.type) {
            "DUES_REMINDER" -> {
                val course = p.courseName.orEmpty()
                when {
                    p.kind == "LAST" -> NotificationSentence.DuesLast(course)
                    p.kind == "FIRST" && p.startDay != null && p.endDay != null -> duesFirst(course, p.startDay, p.endDay, p.periodStart)
                    else -> other
                }
            }
            "NEW_ANNOUNCEMENT", "NEW_EVENT", "TRYOUT_INVITE", "NEW_MESSAGE", "NEW_COURSE_MATCH", "NEW_APPLICATION" -> NotificationSentence.Simple(n.type)
            "APPLICATION_STATUS" -> when {
                status == "HEALTH_CONSENT_WITHDRAWN" || status == "COURSE_UNAVAILABLE" -> NotificationSentence.Simple(status)
                manager -> NotificationSentence.Simple(if (status in MANAGER_APP) "mapp.$status" else "mapp.other")
                status in USER_APP -> NotificationSentence.Simple("app.$status")
                else -> other
            }
            else -> other
        }
    }

    /** Where opening it goes (web `notificationLink`); a kurum manager has no course space, so fee and space notices open nothing. */
    public fun target(n: AppNotification, manager: Boolean = false): NotificationTarget? {
        val p = n.payload
        if (isJoin(n)) return if (manager) p.courseId?.let { NotificationTarget.CourseMembers(it) } else NotificationTarget.MyCourses
        if (manager && n.type in setOf("DUES_REMINDER", "NEW_ANNOUNCEMENT", "NEW_EVENT")) return null
        return when (n.type) {
            "DUES_REMINDER", "NEW_ANNOUNCEMENT" -> p.courseId?.let { NotificationTarget.Space(it, events = false) }
            "NEW_EVENT" -> p.courseId?.let { NotificationTarget.Space(it, events = true) }
            "NEW_MESSAGE" -> NotificationTarget.Conversation(p.conversationId)
            "NEW_COURSE_MATCH" -> p.courseId?.let { NotificationTarget.Course(it) }
            "APPLICATION_STATUS", "TRYOUT_INVITE", "NEW_APPLICATION" -> p.applicationId?.let { NotificationTarget.Application(it) }
            else -> null
        }
    }

    public fun day(at: Instant): LocalDate = at.atZone(ZONE).toLocalDate()

    public fun dayLabel(at: Instant, now: Instant): DayLabel {
        val d = day(at)
        val today = day(now)
        return when (d) {
            today -> DayLabel.Today
            today.minusDays(1) -> DayLabel.Yesterday
            else -> DayLabel.Date(d, withYear = d.year != today.year)
        }
    }

    /** Rows grouped by Istanbul day, the list order kept (newest first). */
    public fun groups(items: List<AppNotification>): List<Pair<LocalDate?, List<AppNotification>>> {
        val out = mutableListOf<Pair<LocalDate?, MutableList<AppNotification>>>()
        for (n in items) {
            val key = n.createdAt?.let(::day)
            val last = out.lastOrNull()
            if (last != null && last.first == key) last.second.add(n) else out.add(key to mutableListOf(n))
        }
        return out
    }
}
