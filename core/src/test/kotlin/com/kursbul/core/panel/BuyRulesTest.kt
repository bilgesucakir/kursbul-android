package com.kursbul.core.panel

import com.kursbul.core.model.Membership
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertNull
import org.junit.Test

class BuyRulesTest {
    private val none = Membership(state = "NONE")
    private val google = Membership(state = "ACTIVE", planCode = "STARTER", source = "GOOGLE_PLAY", purchasedByYou = true)

    @Test
    fun aKurumWithoutAMembershipCanBuyBoth() {
        assertEquals(BuyAction.BUY, BuyRules.action(none, "STARTER", isOwner = true, owned = false))
        assertEquals(BuyAction.BUY, BuyRules.action(none, "PRO", isOwner = true, owned = false))
        assertEquals(BuyNote.NOT_OWNER, BuyRules.note(none, isOwner = false, owned = false))
    }

    @Test
    fun theOneWhoPaysCanChangeThePlan() {
        assertEquals(BuyAction.CURRENT, BuyRules.action(google, "STARTER", isOwner = true, owned = true))
        assertEquals(BuyAction.UPGRADE, BuyRules.action(google, "PRO", isOwner = true, owned = true))
        assertEquals(BuyAction.DOWNGRADE, BuyRules.action(google.copy(planCode = "PRO", state = "GRACE"), "STARTER", isOwner = true, owned = true))
    }

    @Test
    fun aRunningMembershipIsNeverBoughtTwice() {
        assertEquals(BuyNote.MANAGED_BY_APP_STORE, BuyRules.note(google.copy(source = "APP_STORE"), isOwner = true, owned = false))
        assertEquals(BuyNote.OTHER_PAYER, BuyRules.note(google.copy(purchasedByYou = false), isOwner = true, owned = true))
        assertEquals(BuyNote.OTHER_GOOGLE_ACCOUNT, BuyRules.note(google, isOwner = true, owned = false))
        assertEquals(BuyAction.BLOCKED, BuyRules.action(google.copy(source = "APP_STORE"), "PRO", isOwner = true, owned = false))
    }

    @Test
    fun theFreeTrialOfferWinsAndTheRenewingPriceIsShown() {
        val month = StorePhase(100_000_000, "₺100,00", "P1M")
        val offers = BuyRules.offers(
            listOf(
                StoreOffer("kursbul_pro", "monthly", "base", listOf(month)),
                StoreOffer("kursbul_pro", "monthly", "trial", listOf(StorePhase(0, "Ücretsiz", "P1M"), month)),
                StoreOffer("kursbul_starter", "yearly", "y", listOf(month.copy(period = "P1Y"))),
                StoreOffer("kursbul_starter", "monthly", "m", listOf(month)),
                StoreOffer("something_else", "monthly", "x", listOf(month)),
            ),
        )
        assertEquals(listOf("m", "y", "trial"), offers.map { it.offerToken })
        assertEquals(PlanOffer("PRO", "kursbul_pro", "trial", "₺100,00", "P1M", "P1M"), offers.last())
        assertNull(offers.first().trial)
    }

    @Test
    fun periods() {
        assertEquals(1, BuyRules.months("P1M"))
        assertEquals(12, BuyRules.months("P1Y"))
        assertNull(BuyRules.months("P30D"))
        assertEquals(30, BuyRules.days("P4W2D"))
        assertNull(BuyRules.months("nonsense"))
    }

    @Test
    fun onlyThisKurumsPaidAndUnconfirmedPurchasesAreHandedIn() {
        val p = StorePurchase(listOf("kursbul_pro"), "t", "k1", paid = true, acknowledged = false)
        val all = listOf(p, p.copy(token = "done", acknowledged = true), p.copy(token = "pending", paid = false), p.copy(token = "other", accountId = "k2"))
        assertEquals(listOf("t"), BuyRules.toHandIn(all, "k1").map { it.token })
    }
}
