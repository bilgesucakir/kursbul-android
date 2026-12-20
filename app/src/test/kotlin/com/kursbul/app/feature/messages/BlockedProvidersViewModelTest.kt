package com.kursbul.app.feature.messages

import com.kursbul.app.R
import com.kursbul.app.testing.FakeChat
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.model.BlockedProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BlockedProvidersViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val chat = FakeChat()
    private val a = BlockedProvider("p1", "Örnek Kulüp", "cv1")
    private val b = BlockedProvider("p2", "Diğer Kulüp", "cv2")

    @Test
    fun loadsTheBlockedKurums() {
        chat.onBlocks = { listOf(a, b) }
        assertEquals(listOf(a, b), BlockedProvidersViewModel("acc-1", chat).state.value.items)
    }

    @Test
    fun aFailedReadShowsTheError() {
        chat.onBlocks = { throw apiError(500, "SERVER_ERROR") }
        val s = BlockedProvidersViewModel("acc-1", chat).state.value
        assertEquals(ErrorText.Plain(R.string.error_generic), s.loadError)
        assertNull(s.items)
    }

    @Test
    fun unblockingAsksFirstThenCallsTheThreadsUnblockAndTakesTheRowOff() {
        chat.onBlocks = { listOf(a, b) }
        val vm = BlockedProvidersViewModel("acc-1", chat)
        vm.ask(a)
        assertEquals(a, vm.state.value.pending)
        assertTrue(chat.calls.none { it.startsWith("unblock") })
        vm.confirm()
        assertEquals(listOf("unblock cv1"), chat.calls.filter { it.startsWith("unblock") })
        assertEquals(listOf(b), vm.state.value.items)
        assertEquals("Örnek Kulüp", vm.state.value.unblockedName)
        assertNull(vm.state.value.pending)
    }

    @Test
    fun cancellingChangesNothing() {
        chat.onBlocks = { listOf(a) }
        val vm = BlockedProvidersViewModel("acc-1", chat)
        vm.ask(a)
        vm.cancel()
        assertNull(vm.state.value.pending)
        assertEquals(listOf(a), vm.state.value.items)
    }

    @Test
    fun aFailedUnblockKeepsTheRowAndSaysSo() {
        chat.onBlocks = { listOf(a) }
        chat.onUnblock = { throw apiError(500, "SERVER_ERROR") }
        val vm = BlockedProvidersViewModel("acc-1", chat)
        vm.ask(a)
        vm.confirm()
        assertEquals(listOf(a), vm.state.value.items)
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.failed)
    }
}
