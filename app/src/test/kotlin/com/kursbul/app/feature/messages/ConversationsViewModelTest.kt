package com.kursbul.app.feature.messages

import com.kursbul.app.R
import com.kursbul.app.testing.FakeChat
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.testing.conversation
import com.kursbul.app.testing.conversationsPage
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.model.Page
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConversationsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val chat = FakeChat()

    private fun vm() = ConversationsViewModel("acc-1", chat)

    @Test
    fun loadsTheFirstPage() {
        chat.onList = { conversationsPage(0, 2, 1, 2) }
        val s = vm().state.value
        assertEquals(listOf("cv1", "cv2"), s.items.map { it.id })
        assertTrue(s.hasMore)
        assertFalse(s.loading)
    }

    @Test
    fun noConversationsIsTheEmptyState() {
        chat.onList = { Page() }
        assertTrue(vm().state.value.isEmpty)
    }

    @Test
    fun aFailedReadShowsTheErrorAndRetryLoadsAgain() {
        var calls = 0
        chat.onList = {
            calls++
            if (calls == 1) throw apiError(500, "SERVER_ERROR")
            conversationsPage(0, 1, 1, 1)
        }
        val vm = vm()
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.error)
        vm.load()
        assertEquals(1, vm.state.value.items.size)
        assertEquals(null, vm.state.value.error)
    }

    @Test
    fun moreAddsTheNextPageWithoutRepeats() {
        chat.onList = { page -> if (page == 0) conversationsPage(0, 2, 1, 2) else conversationsPage(1, 2, 2, 2) }
        val vm = vm()
        vm.more()
        assertEquals(listOf("cv1", "cv2", "cv3"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.hasMore)
        assertEquals(listOf("list 0", "list 1"), chat.calls)
    }

    @Test
    fun theQuietRefreshPutsTheFreshRowsInFrontAndKeepsTheOthers() = runTest {
        chat.onList = { page -> if (page == 0) conversationsPage(0, 2, 1, 2) else conversationsPage(1, 2, 3, 2) }
        val vm = vm()
        vm.more()
        chat.onList = { Page(items = listOf(conversation("cv3", unread = 2), conversation("cv1")), page = 0, size = 2, totalElements = 4, totalPages = 2) }
        vm.refreshQuietly()
        val s = vm.state.value
        assertEquals(listOf("cv3", "cv1", "cv2", "cv4"), s.items.map { it.id })
        assertEquals(2, s.unread)
    }

    @Test
    fun aFailedQuietRefreshKeepsWhatIsShown() = runTest {
        chat.onList = { conversationsPage(0, 1, 1, 2) }
        val vm = vm()
        chat.onList = { throw apiError(500, "SERVER_ERROR") }
        vm.refreshQuietly()
        assertEquals(2, vm.state.value.items.size)
        assertEquals(null, vm.state.value.error)
    }

    @Test
    fun pullingKeepsTheRowsAndReplacesThem() {
        chat.onList = { conversationsPage(0, 1, 1, 1) }
        val vm = vm()
        chat.onList = { conversationsPage(0, 1, 5, 2) }
        vm.pull()
        assertEquals(listOf("cv5", "cv6"), vm.state.value.items.map { it.id })
        assertFalse(vm.state.value.refreshing)
        assertNotNull(vm.state.value)
    }
}
