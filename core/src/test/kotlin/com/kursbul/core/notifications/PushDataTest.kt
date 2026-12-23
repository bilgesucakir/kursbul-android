package com.kursbul.core.notifications

import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import org.junit.Test

/** The data of a push opens the same page as the Bildirimler row (API doc 35). */
class PushDataTest {
    @Test
    fun anApplicationPushOpensTheApplication() {
        val data = mapOf("notificationId" to "n1", "type" to "APPLICATION_STATUS", "side" to "user", "applicationId" to "app1", "status" to "IN_REVIEW")
        val n = PushData.toNotification(data)!!
        assertEquals("n1", n.id)
        assertEquals(NotificationTarget.Application("app1"), Inbox.target(n))
        assertFalse(PushData.isManager(data))
    }

    @Test
    fun numbersComeBackAsNumbersAndAMessageOpensItsConversation() {
        val dues = PushData.toNotification(mapOf("notificationId" to "n2", "type" to "DUES_REMINDER", "kind" to "LAST", "dueDay" to "10", "courseId" to "c1"))!!
        assertEquals(10, dues.payload.dueDay)
        assertEquals(NotificationTarget.Space("c1", events = false), Inbox.target(dues))
        val msg = PushData.toNotification(mapOf("notificationId" to "n3", "type" to "NEW_MESSAGE", "conversationId" to "cv1", "side" to "manager"))!!
        assertEquals(NotificationTarget.Conversation("cv1"), Inbox.target(msg))
        assertTrue(PushData.isManager(mapOf("side" to "manager")))
    }

    @Test
    fun extrasThatAreNotOurPushAreIgnored() {
        assertNull(PushData.toNotification(mapOf("google.message_id" to "x")))
        assertNull(PushData.toNotification(mapOf("notificationId" to "n1")))
    }
}
