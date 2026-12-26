package com.kursbul.core.notifications

import com.kursbul.core.model.AppNotification
import com.kursbul.core.model.NotificationPayload
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertNull
import java.time.YearMonth
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class InboxTest {
    private fun n(type: String, p: NotificationPayload = NotificationPayload(), at: String = "2026-12-23T09:00:00Z") =
        AppNotification(id = type + p.status, type = type, payload = p, createdAt = Instant.parse(at))

    @Test
    fun kindsFollowTheWeb() {
        assertEquals(NotificationKind.CANCEL, Inbox.kind(n("APPLICATION_STATUS", NotificationPayload(status = "REJECTED"))))
        assertEquals(NotificationKind.APPLICATION, Inbox.kind(n("APPLICATION_STATUS", NotificationPayload(status = "ACCEPTED"))))
        assertEquals(NotificationKind.SPACE, Inbox.kind(n("NEW_EVENT")))
        assertEquals(NotificationKind.CANCEL, Inbox.kind(n("X", NotificationPayload(kind = "COURSE_JOIN", status = "REJECTED"))))
        assertEquals(NotificationKind.OTHER, Inbox.kind(n("SOMETHING_NEW")))
    }

    @Test
    fun sentencesAndTargets() {
        assertEquals(NotificationSentence.Simple("app.ACCEPTED"), Inbox.sentence(n("APPLICATION_STATUS", NotificationPayload(status = "ACCEPTED", applicationId = "a1"))))
        assertEquals(NotificationSentence.Simple("other"), Inbox.sentence(n("APPLICATION_STATUS", NotificationPayload(status = "ODD"))))
        val first = NotificationPayload(kind = "FIRST", courseName = "Piyano", startDay = 1, endDay = 5)
        assertEquals(NotificationSentence.DuesFirst("Piyano", 1, 5, null), Inbox.sentence(n("DUES_REMINDER", first)))
        assertEquals(NotificationSentence.DuesFirst("Piyano", 25, 28, YearMonth.of(2027, 2)), Inbox.sentence(n("DUES_REMINDER", first.copy(startDay = 25, endDay = 31, periodStart = "2027-02-01"))))
        assertEquals(NotificationSentence.DuesLast("Piyano"), Inbox.sentence(n("DUES_REMINDER", first.copy(kind = "LAST", dueDay = 5))))
        assertEquals(NotificationTarget.Space("c1", events = true), Inbox.target(n("NEW_EVENT", NotificationPayload(courseId = "c1"))))
        assertEquals(NotificationTarget.Conversation(null), Inbox.target(n("NEW_MESSAGE")))
        assertEquals(NotificationTarget.MyCourses, Inbox.target(n("X", NotificationPayload(kind = "COURSE_JOIN", status = "ACCEPTED"))))
        assertNull(Inbox.target(n("APPLICATION_STATUS")), "no application id: nothing to open")
    }

    @Test
    fun daysAreIstanbulDays() {
        val now = Instant.parse("2026-12-23T10:00:00Z")
        // 22:30 UTC on the 22nd is already the 23rd in Istanbul
        assertEquals(DayLabel.Today, Inbox.dayLabel(Instant.parse("2026-12-22T22:30:00Z"), now))
        assertEquals(DayLabel.Yesterday, Inbox.dayLabel(Instant.parse("2026-12-22T10:00:00Z"), now))
        assertEquals(DayLabel.Date(LocalDate.of(2025, 12, 1), withYear = true), Inbox.dayLabel(Instant.parse("2025-12-01T10:00:00Z"), now))
        val groups = Inbox.groups(listOf(n("A", at = "2026-12-23T09:00:00Z"), n("B", at = "2026-12-23T08:00:00Z"), n("C", at = "2026-12-21T08:00:00Z")))
        assertEquals(listOf(2, 1), groups.map { it.second.size })
    }

    @Test
    fun theKurumSideHasItsOwnWordsAndPages() {
        val newApp = n("APPLICATION_STATUS", NotificationPayload(status = "SUBMITTED", applicationId = "a1"))
        assertEquals(NotificationSentence.Simple("mapp.SUBMITTED"), Inbox.sentence(newApp, manager = true))
        assertEquals(NotificationSentence.Simple("app.SUBMITTED"), Inbox.sentence(newApp))
        assertEquals(NotificationSentence.Simple("mapp.other"), Inbox.sentence(n("APPLICATION_STATUS", NotificationPayload(status = "ACCEPTED")), manager = true))
        assertEquals(NotificationTarget.Application("a1"), Inbox.target(newApp, manager = true))
        val join = n("APPLICATION_STATUS", NotificationPayload(kind = "COURSE_JOIN", status = "PENDING", courseId = "c1"))
        assertEquals(NotificationSentence.Simple("mjoin.PENDING"), Inbox.sentence(join, manager = true))
        assertEquals(NotificationTarget.CourseMembers("c1"), Inbox.target(join, manager = true))
        assertEquals(NotificationTarget.MyCourses, Inbox.target(join))
        assertNull(Inbox.target(n("NEW_ANNOUNCEMENT", NotificationPayload(courseId = "c1")), manager = true))
        assertEquals(NotificationTarget.Conversation("t1"), Inbox.target(n("NEW_MESSAGE", NotificationPayload(conversationId = "t1")), manager = true))
    }
}
