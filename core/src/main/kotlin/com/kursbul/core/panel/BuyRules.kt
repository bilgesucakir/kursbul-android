package com.kursbul.core.panel

import com.kursbul.core.model.Membership
import java.time.DateTimeException
import java.time.Period

/** One price step of a Google Play offer: a free trial has [priceMicros] 0; the last step is the price that renews. [period] is ISO ("P1M"). */
public data class StorePhase(val priceMicros: Long, val price: String, val period: String)

/** An offer as Google Play returns it for this Google account (it leaves out the free trial of someone who already had one). */
public data class StoreOffer(val productId: String, val basePlanId: String, val offerToken: String, val phases: List<StorePhase>)

/** What the Üyelik page sells: a plan at [price] every [period], with [trial] (ISO period) free first when there is one. */
public data class PlanOffer(val planCode: String, val productId: String, val offerToken: String, val price: String, val period: String, val trial: String?)

/** A purchase Google Play holds for this Google account. [accountId] is the kurum it was bought for. */
public data class StorePurchase(val productIds: List<String>, val token: String, val accountId: String?, val paid: Boolean, val acknowledged: Boolean)

public enum class BuyAction { BUY, CURRENT, UPGRADE, DOWNGRADE, BLOCKED }

/** Why nothing can be bought here now. */
public enum class BuyNote { NOT_OWNER, MANAGED_BY_APP_STORE, OTHER_PAYER, OTHER_GOOGLE_ACCOUNT }

/** The membership purchase on Android (API doc 27): one running membership per kurum, changed only by the one who pays for it. */
public object BuyRules {
    /** The Google Play subscription of each plan (API `kursbul.store.google.products`), in the order of the page. */
    public val PRODUCTS: Map<String, String> = linkedMapOf("STARTER" to "kursbul_starter", "PRO" to "kursbul_pro")

    public fun running(m: Membership): Boolean = m.state == "ACTIVE" || m.state == "GRACE"

    /** [owned]: this Google account holds the running purchase, so Google Play can change it. */
    public fun note(m: Membership, isOwner: Boolean, owned: Boolean): BuyNote? = when {
        !isOwner -> BuyNote.NOT_OWNER
        !running(m) -> null
        m.source == "APP_STORE" -> BuyNote.MANAGED_BY_APP_STORE
        !m.purchasedByYou -> BuyNote.OTHER_PAYER
        !owned -> BuyNote.OTHER_GOOGLE_ACCOUNT
        else -> null
    }

    public fun action(m: Membership, planCode: String, isOwner: Boolean, owned: Boolean): BuyAction = when {
        note(m, isOwner, owned) != null -> BuyAction.BLOCKED
        !running(m) -> BuyAction.BUY
        m.planCode == planCode -> BuyAction.CURRENT
        planCode == "PRO" -> BuyAction.UPGRADE
        else -> BuyAction.DOWNGRADE
    }

    /** The offers to show: one per plan and paying period, the one with a free trial when Google Play gives it. */
    public fun offers(all: List<StoreOffer>): List<PlanOffer> = PRODUCTS.flatMap { (plan, product) ->
        all.filter { it.productId == product && it.phases.isNotEmpty() }
            .groupBy { it.basePlanId }
            .map { (_, offers) -> offers.firstOrNull { trialOf(it) != null } ?: offers.minBy { it.phases.size } }
            .map { PlanOffer(plan, product, it.offerToken, it.phases.last().price, it.phases.last().period, trialOf(it)) }
            .sortedBy { days(it.period) }
    }

    private fun trialOf(o: StoreOffer): String? = o.phases.first().takeIf { o.phases.size > 1 && it.priceMicros == 0L }?.period

    /** Months of a whole-month period ("P1M" 1, "P1Y" 12), or null ("P30D"). */
    public fun months(period: String): Int? = parse(period)?.takeIf { it.days == 0 && it.toTotalMonths() > 0 }?.toTotalMonths()?.toInt()

    public fun days(period: String): Int = parse(period)?.let { it.toTotalMonths().toInt() * 30 + it.days } ?: 0

    private fun parse(period: String): Period? = try {
        Period.parse(period)
    } catch (_: DateTimeException) {
        null
    }

    /** Purchases made for this kurum that the API may not know yet: paid but not acknowledged (the API acknowledges what it saved). */
    public fun toHandIn(purchases: List<StorePurchase>, providerId: String): List<StorePurchase> =
        purchases.filter { it.paid && !it.acknowledged && it.accountId == providerId }
}
