package com.kursbul.app.feature.panel

import android.app.Activity
import com.kursbul.app.R
import com.kursbul.app.feature.panel.membership.BuyNotice
import com.kursbul.app.feature.panel.membership.BuyViewModel
import com.kursbul.app.platform.billing.Billing
import com.kursbul.app.platform.billing.BillingUpdate
import com.kursbul.app.platform.billing.Replacement
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.api.Providers
import com.kursbul.core.model.Membership
import com.kursbul.core.panel.BuyAction
import com.kursbul.core.panel.PlanOffer
import com.kursbul.core.panel.StoreOffer
import com.kursbul.core.panel.StorePhase
import com.kursbul.core.panel.StorePurchase
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

class BuyViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class FakeBilling : Billing {
        override val updates = MutableSharedFlow<BillingUpdate>(extraBufferCapacity = 8)
        var offers: List<StoreOffer>? = listOf(StoreOffer("kursbul_pro", "monthly", "tok", listOf(StorePhase(1_000_000, "₺1,00", "P1M"))))
        var held: List<StorePurchase>? = emptyList()
        var opened: Replacement? = null
        var opens = 0
        override suspend fun offers(productIds: Collection<String>) = offers
        override suspend fun purchases() = held
        override fun buy(activity: Activity, offer: PlanOffer, providerId: String, replace: Replacement?): Boolean {
            opens++
            opened = replace
            return true
        }
    }

    private val billing = FakeBilling()
    private val handedIn = mutableListOf<String>()
    private var answer: () -> Membership = { Membership(state = "ACTIVE", planCode = "PRO") }
    private val shown = mutableListOf<Membership>()

    /** What the API says when a button is pressed. */
    private var current: () -> Membership = { Membership(state = "NONE") }

    /** Only the purchase call and the check before it are used here; anything else fails the test. */
    private val purchaseOnly = Proxy.newProxyInstance(
        Providers::class.java.classLoader, arrayOf(Providers::class.java),
        InvocationHandler { _, method, args ->
            check(method.name == "attachGooglePurchase") { method.name }
            handedIn += args[1] as String
            answer()
        },
    ) as Providers

    /** Written out, because a proxy would wrap what [current] throws and hide a lost connection. */
    private val providers = object : Providers by purchaseOnly {
        override suspend fun membership(providerId: String) = current()
    }

    private fun vm(isOwner: Boolean = true) = BuyViewModel("k1", isOwner, billing, providers) { shown += it }

    private fun purchase(token: String, account: String? = "k1", paid: Boolean = true, acknowledged: Boolean = false, product: String = "kursbul_pro") =
        StorePurchase(listOf(product), token, account, paid, acknowledged)

    private val activity = Activity()

    @Test
    fun aPurchaseCountsWhenTheApiConfirmsIt() {
        val vm = vm()
        val offer = vm.state.value.offers.single()
        vm.buy(activity, offer, BuyAction.BUY)
        assertEquals("PRO", vm.state.value.busy)
        assertEquals(1, billing.opens)
        shown.clear()
        billing.updates.tryEmit(BillingUpdate.Purchased(listOf(purchase("t1"))))
        assertEquals(listOf("t1"), handedIn)
        assertEquals("PRO", shown.single().planCode)
        assertEquals(BuyNotice(R.string.pbuy_done, true), vm.state.value.notice)
        assertNull(vm.state.value.busy)
    }

    @Test
    fun pendingCancelledAndForeignPurchasesAreNotHandedIn() {
        val vm = vm()
        billing.updates.tryEmit(BillingUpdate.Purchased(listOf(purchase("p", paid = false))))
        assertEquals(BuyNotice(R.string.pbuy_pending, true), vm.state.value.notice)
        billing.updates.tryEmit(BillingUpdate.Cancelled)
        assertNull(vm.state.value.notice)
        billing.updates.tryEmit(BillingUpdate.Purchased(listOf(purchase("x", account = "k2"))))
        assertTrue(handedIn.isEmpty())
    }

    @Test
    fun anUnconfirmedPaymentIsHandedInAgainAndAFailureIsSaid() {
        billing.held = listOf(purchase("late"), purchase("done", acknowledged = true))
        answer = { throw apiError(503, "STORE_UNAVAILABLE") }
        val vm = vm()
        assertEquals(listOf("late"), handedIn)
        assertEquals(BuyNotice(R.string.pbuy_err_not_confirmed, false), vm.state.value.notice)
    }

    @Test
    fun aPlanChangeReplacesTheRunningPurchase() {
        billing.held = listOf(purchase("old", acknowledged = true, product = "kursbul_starter"))
        current = { Membership(state = "ACTIVE", planCode = "STARTER", source = "GOOGLE_PLAY", purchasedByYou = true) }
        val vm = vm()
        vm.buy(activity, vm.state.value.offers.single(), BuyAction.UPGRADE)
        assertEquals(Replacement("old", "kursbul_starter", later = false), billing.opened)
    }

    @Test
    fun withoutTheRunningPurchaseNoPlanChangeOpens() {
        val vm = vm()
        vm.buy(activity, vm.state.value.offers.single(), BuyAction.UPGRADE)
        vm.buy(activity, vm.state.value.offers.single(), BuyAction.BLOCKED)
        assertEquals(0, billing.opens)
        assertNull(vm.state.value.busy)
    }

    @Test
    fun aMembershipBoughtInTheAppStoreMeanwhileStopsThePayment() {
        val vm = vm()
        current = { Membership(state = "ACTIVE", planCode = "PRO", source = "APP_STORE", purchasedByYou = true) }
        vm.buy(activity, vm.state.value.offers.single(), BuyAction.BUY)
        assertEquals(0, billing.opens)
        assertEquals("APP_STORE", shown.single().source)
        assertEquals(BuyNotice(R.string.pbuy_changed, false), vm.state.value.notice)
        assertNull(vm.state.value.busy)
    }

    @Test
    fun withoutAnAnswerFromTheApiNoPaymentOpens() {
        val vm = vm()
        current = { throw ApiNetworkException(java.io.IOException("offline")) }
        vm.buy(activity, vm.state.value.offers.single(), BuyAction.BUY)
        assertEquals(0, billing.opens)
        assertEquals(BuyNotice(R.string.error_network, false), vm.state.value.notice)
        assertNull(vm.state.value.busy)
    }

    @Test
    fun restoreSaysWhatHappened() {
        val vm = vm()
        vm.restore()
        assertEquals(BuyNotice(R.string.pbuy_nothing_to_restore, false), vm.state.value.notice)
        billing.held = null
        vm.restore()
        assertEquals(BuyNotice(R.string.pbuy_unreachable, false), vm.state.value.notice)
        billing.held = listOf(purchase("again", acknowledged = true))
        vm.restore()
        assertEquals(listOf("again"), handedIn)
    }

    @Test
    fun staffNeverReachGooglePlay() {
        val vm = vm(isOwner = false)
        assertTrue(vm.state.value.offers.isEmpty())
        assertEquals(false, vm.state.value.loading)
    }
}
