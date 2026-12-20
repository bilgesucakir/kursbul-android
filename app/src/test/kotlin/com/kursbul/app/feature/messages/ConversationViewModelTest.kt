package com.kursbul.app.feature.messages

import com.kursbul.app.R
import com.kursbul.app.testing.FakeChat
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.chatMessage
import com.kursbul.app.testing.conversation
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.model.ApplicationEvent
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ChatMessage
import com.kursbul.core.model.ChatSide
import com.kursbul.core.model.MessageKind
import com.kursbul.core.model.MessagePage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class ConversationViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val chat = FakeChat()

    private fun vm() = ConversationViewModel("acc-1", "cv1", chat)

    private fun step(id: String) = ChatMessage(
        id = id,
        kind = MessageKind.APPLICATION_EVENT,
        side = ChatSide.PROVIDER,
        createdAt = Instant.parse("2026-12-20T12:00:00Z"),
        event = ApplicationEvent(applicationId = "ap1", status = ApplicationStatus.ACCEPTED, courseName = "Kurs c1"),
    )

    @Test
    fun opensWithTheNewestMessages() {
        chat.onMessages = { _, _ -> MessagePage(listOf(chatMessage("m1"), chatMessage("m2", own = true)), hasMore = true) }
        val s = vm().state.value
        assertEquals(ThreadStatus.READY, s.status)
        assertEquals(listOf("m1", "m2"), s.messages.map { it.id })
        assertTrue(s.hasOlder)
        assertEquals(listOf("get cv1", "messages newest"), chat.calls)
    }

    @Test
    fun aThreadWithUnreadMessagesIsMarkedReadWhenOpened() {
        chat.onGet = { conversation(it, unread = 3) }
        chat.onMarkRead = { conversation(it, unread = 0) }
        val s = vm().state.value
        assertEquals(0, s.conversation?.unreadCount)
        assertTrue("read cv1" in chat.calls)
    }

    @Test
    fun aThreadWithNothingNewIsNotMarkedRead() {
        vm()
        assertFalse(chat.calls.any { it.startsWith("read") })
    }

    @Test
    fun aMissingConversationIsNotFoundAndAFailureIsAnError() {
        chat.onGet = { throw apiError(404, "CONVERSATION_NOT_FOUND") }
        assertEquals(ThreadStatus.NOT_FOUND, vm().state.value.status)
        chat.onGet = { throw apiError(500, "SERVER_ERROR") }
        val s = vm().state.value
        assertEquals(ThreadStatus.ERROR, s.status)
        assertEquals(ErrorText.Plain(R.string.error_generic), s.loadError)
    }

    @Test
    fun olderMessagesGoInFrontUsingTheFirstIdAsTheCursor() {
        chat.onMessages = { before, _ ->
            if (before == null) MessagePage(listOf(chatMessage("m3"), chatMessage("m4")), hasMore = true) else MessagePage(listOf(chatMessage("m1"), chatMessage("m2"), chatMessage("m3")), hasMore = false)
        }
        val vm = vm()
        vm.older()
        val s = vm.state.value
        assertEquals(listOf("m1", "m2", "m3", "m4"), s.messages.map { it.id })
        assertFalse(s.hasOlder)
        assertTrue("messages before m3" in chat.calls)
    }

    @Test
    fun theNewestMessagesAreFollowedWithTheLastIdAndTheOtherSidesMessagesMarkItRead() = runTest {
        chat.onMessages = { _, after ->
            if (after == null) MessagePage(listOf(chatMessage("m1")), false) else MessagePage(listOf(chatMessage("m2"), chatMessage("m3", own = true)), false)
        }
        val vm = vm()
        vm.poll()
        assertEquals(listOf("m1", "m2", "m3"), vm.state.value.messages.map { it.id })
        assertTrue("messages after m1" in chat.calls)
        assertTrue("read cv1" in chat.calls)
    }

    @Test
    fun aPollWithNothingNewAddsNothingAndDoesNotMarkRead() = runTest {
        chat.onMessages = { _, _ -> MessagePage(listOf(chatMessage("m1")), false) }
        val vm = vm()
        // the same message comes again: it is not added twice
        vm.poll()
        assertEquals(1, vm.state.value.messages.size)
        assertFalse(chat.calls.any { it.startsWith("read") })
    }

    @Test
    fun aStepLineThatCameInUpdatesTheLastLineButDoesNotMarkRead() = runTest {
        chat.onMessages = { _, after -> if (after == null) MessagePage(listOf(chatMessage("m1", own = true)), false) else MessagePage(listOf(step("s1")), false) }
        val vm = vm()
        vm.poll()
        assertEquals(ApplicationStatus.ACCEPTED, vm.state.value.conversation?.lastEvent?.status)
        assertFalse(chat.calls.any { it.startsWith("read") })
    }

    @Test
    fun aFailedPollIsIgnored() = runTest {
        chat.onMessages = { _, after -> if (after == null) MessagePage(listOf(chatMessage("m1")), false) else throw apiError(500, "SERVER_ERROR") }
        val vm = vm()
        vm.poll()
        assertEquals(1, vm.state.value.messages.size)
        assertEquals(ThreadStatus.READY, vm.state.value.status)
    }

    @Test
    fun sendingTrimsTheTextAddsTheMessageAndClearsTheBox() {
        val vm = vm()
        vm.onDraft("  Merhaba  ")
        vm.send()
        val s = vm.state.value
        assertEquals(listOf("Merhaba"), chat.sent)
        assertEquals("", s.draft)
        assertEquals(listOf("sent-1"), s.messages.map { it.id })
        assertEquals("Merhaba", s.conversation?.lastMessage?.preview)
        assertFalse(s.sending)
    }

    @Test
    fun anEmptyOrTooLongTextIsNotSent() {
        val vm = vm()
        vm.onDraft("   ")
        vm.send()
        assertEquals(SendProblem.Empty, vm.state.value.problem)
        vm.onDraft("a".repeat(2001))
        vm.send()
        assertEquals(SendProblem.TooLong, vm.state.value.problem)
        assertTrue(chat.sent.isEmpty())
        // typing again clears the message
        vm.onDraft("a")
        assertNull(vm.state.value.problem)
    }

    @Test
    fun aRefusedSendKeepsTheTextAndReadsTheConversationAgain() {
        chat.onSend = { throw apiError(409, "CONVERSATION_BLOCKED") }
        val vm = vm()
        chat.onGet = { conversation(it, canSend = false) }
        vm.onDraft("Merhaba")
        vm.send()
        val s = vm.state.value
        assertEquals("Merhaba", s.draft)
        assertEquals(SendProblem.Failed(ErrorText.Plain(R.string.error_chat_blocked)), s.problem)
        assertFalse(s.conversation!!.canSend)
    }

    @Test
    fun blockAndUnblockReplaceTheConversation() {
        val vm = vm()
        vm.block()
        assertTrue(vm.state.value.conversation!!.blockedByMe)
        assertFalse(vm.state.value.conversation!!.canSend)
        vm.unblock()
        assertTrue(vm.state.value.conversation!!.canSend)
        assertEquals(listOf("block cv1", "unblock cv1"), chat.calls.filter { it.contains("block") })
    }

    @Test
    fun aFailedBlockShowsTheErrorAndNothingChanges() {
        chat.onBlock = { throw apiError(500, "SERVER_ERROR") }
        val vm = vm()
        vm.block()
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.actionError)
        assertFalse(vm.state.value.conversation!!.blockedByMe)
        assertFalse(vm.state.value.busy)
    }
}
