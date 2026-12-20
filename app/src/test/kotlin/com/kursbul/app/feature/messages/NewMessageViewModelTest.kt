package com.kursbul.app.feature.messages

import com.kursbul.app.R
import com.kursbul.app.testing.FakeCatalog
import com.kursbul.app.testing.FakeChat
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.card
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.model.PublicCourse
import com.kursbul.core.model.PublicCourseDetails
import com.kursbul.core.model.PublicProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NewMessageViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val catalog = FakeCatalog()
    private val chat = FakeChat()

    private fun vm(providerId: String?, courseId: String?) = NewMessageViewModel("acc-1", providerId, courseId, catalog, chat)

    @Test
    fun aKurumPageNamesTheKurum() {
        catalog.onProvider = { PublicProvider(id = it, name = "Moda Spor") }
        val s = vm("p-1", null).state.value
        assertEquals(NewMessagePhase.READY, s.phase)
        assertEquals("Moda Spor", s.providerName)
        assertEquals(null, s.courseName)
    }

    @Test
    fun aCoursePageGivesTheKurumAndTheCourse() {
        catalog.onCourse = { PublicCourse(card(it, "Yüzme"), PublicCourseDetails()) }
        catalog.onProvider = { PublicProvider(id = it, name = "Örnek Kulüp") }
        val s = vm(null, "c1").state.value
        assertEquals("p-1", s.providerId)
        assertEquals("Yüzme", s.courseName)
        assertEquals("c1", s.courseId)
    }

    @Test
    fun aCourseOfAnotherKurumIsLeftOut() {
        val s = vm("other-kurum", "c1").state.value
        assertEquals(NewMessagePhase.READY, s.phase)
        assertEquals(null, s.courseName)
        assertEquals(null, s.courseId)
    }

    @Test
    fun aMissingKurumOrCourseIsUnavailable() {
        assertEquals(NewMessagePhase.UNAVAILABLE, vm(null, null).state.value.phase)
        catalog.onProvider = { throw apiError(404, "PROVIDER_NOT_FOUND") }
        assertEquals(NewMessagePhase.UNAVAILABLE, vm("p-1", null).state.value.phase)
        catalog.onCourse = { throw apiError(404, "COURSE_NOT_FOUND") }
        assertEquals(NewMessagePhase.UNAVAILABLE, vm(null, "c1").state.value.phase)
    }

    @Test
    fun aFailedLookupIsAnErrorThatCanBeTriedAgain() {
        var calls = 0
        catalog.onProvider = {
            calls++
            if (calls == 1) throw apiError(500, "SERVER_ERROR")
            PublicProvider(id = it, name = "Moda Spor")
        }
        val vm = vm("p-1", null)
        assertEquals(NewMessagePhase.ERROR, vm.state.value.phase)
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.lookupError)
        vm.lookup()
        assertEquals(NewMessagePhase.READY, vm.state.value.phase)
    }

    @Test
    fun theFirstMessageStartsTheThreadWithTheCourseAndOpensIt() {
        catalog.onCourse = { PublicCourse(card(it, "Yüzme"), PublicCourseDetails()) }
        val vm = vm(null, "c1")
        vm.onDraft("  Merhaba ")
        vm.send()
        assertEquals(listOf("Merhaba"), chat.sent)
        assertTrue("start p-1 c1" in chat.calls)
        assertEquals("started", vm.state.value.openedConversationId)
        vm.opened()
        assertEquals(null, vm.state.value.openedConversationId)
    }

    @Test
    fun anEmptyTextIsNotSentAndAFailureKeepsTheText() {
        val vm = vm("p-1", null)
        vm.send()
        assertEquals(SendProblem.Empty, vm.state.value.problem)
        chat.onStart = { _, _, _ -> throw apiError(409, "OWN_PROVIDER") }
        vm.onDraft("Merhaba")
        vm.send()
        assertEquals(SendProblem.Failed(ErrorText.Plain(R.string.error_chat_own_provider)), vm.state.value.problem)
        assertEquals("Merhaba", vm.state.value.draft)
        assertEquals(null, vm.state.value.openedConversationId)
    }
}
