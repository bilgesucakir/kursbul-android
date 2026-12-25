package com.kursbul.app.feature.panel.membership

import com.kursbul.app.platform.billing.Billing
import com.kursbul.core.api.Providers
import com.kursbul.core.model.Membership
import com.kursbul.core.panel.BuyRules
import kotlinx.coroutines.CancellationException

/**
 * Hands in paid purchases the API has not confirmed yet (the app was closed or offline right after paying). Runs when the panel
 * opens; Google refunds a purchase that is not confirmed within 3 days. Silent: a failure is tried again at the next start.
 */
class PurchaseSync(private val billing: Billing, private val providers: Providers) {
    suspend fun run(providerId: String, onMembership: (Membership) -> Unit) {
        try {
            for (p in BuyRules.toHandIn(billing.purchases().orEmpty(), providerId)) onMembership(providers.attachGooglePurchase(providerId, p.token))
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            // The Üyelik page says so when it is opened.
        }
    }
}
