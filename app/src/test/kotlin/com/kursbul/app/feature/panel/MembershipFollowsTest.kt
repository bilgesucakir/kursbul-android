package com.kursbul.app.feature.panel

import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.feature.panel.membership.MembershipViewModel
import com.kursbul.core.api.Providers
import com.kursbul.core.model.Membership
import com.kursbul.core.model.ProviderSummary
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/** A membership bought on another device or in another store shows when the app comes back to the front. */
class MembershipFollowsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val none = Membership(state = "NONE")
    private val apple = Membership(state = "ACTIVE", planCode = "PRO", source = "APP_STORE")
    private var answer: () -> Membership = { none }

    private val providers = Proxy.newProxyInstance(
        Providers::class.java.classLoader, arrayOf(Providers::class.java),
        InvocationHandler { _, method, _ ->
            when (method.name) {
                "forAccount" -> ProviderSummary(id = "k1")
                "membership" -> answer()
                else -> error(method.name)
            }
        },
    ) as Providers

    @Test
    fun thePanelFollowsAPlanBoughtElsewhere() {
        val store = PanelStore(providers, CoroutineScope(main.dispatcher))
        store.refreshMembership() // no kurum yet: nothing is asked
        assertEquals(PanelState.Idle, store.state.value)
        store.load("a1")
        assertEquals(none, (store.state.value as PanelState.Ready).membership)
        answer = { apple }
        store.refreshMembership()
        assertEquals(apple, (store.state.value as PanelState.Ready).membership)
        answer = { throw IOException("offline") }
        store.refreshMembership()
        assertEquals(apple, (store.state.value as PanelState.Ready).membership)
    }

    @Test
    fun theMembershipPageFollowsAndTellsThePanel() {
        val told = mutableListOf<Membership>()
        val vm = MembershipViewModel("k1", providers) { told += it }
        assertEquals(none, vm.state.value.membership)
        answer = { apple }
        vm.onResumed()
        assertEquals(apple, vm.state.value.membership)
        assertEquals(listOf(none, apple), told)
        answer = { throw IOException("offline") }
        vm.onResumed()
        assertEquals(apple, vm.state.value.membership)
        assertEquals(false, vm.state.value.failed)
    }
}
