package com.kursbul.app.feature.panel.membership

import android.app.Activity
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.platform.billing.Billing
import com.kursbul.app.platform.billing.BillingUpdate
import com.kursbul.app.platform.billing.Replacement
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.api.Providers
import com.kursbul.core.model.Membership
import com.kursbul.core.panel.BuyAction
import com.kursbul.core.panel.BuyRules
import com.kursbul.core.panel.PlanOffer
import com.kursbul.core.panel.StorePurchase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BuyNotice(@param:StringRes val text: Int, val success: Boolean)

data class BuyState(
    val loading: Boolean = true,
    /** Empty when Google Play cannot be reached or does not sell the plans here. */
    val offers: List<PlanOffer> = emptyList(),
    /** This Google account's purchases for this kurum. */
    val purchases: List<StorePurchase> = emptyList(),
    /** The plan being bought, or "" while purchases are checked. */
    val busy: String? = null,
    val notice: BuyNotice? = null,
) {
    /** The running purchase that a plan change replaces. */
    val owned: StorePurchase? get() = purchases.firstOrNull { it.paid }
}

/**
 * Buying on Üyelik with Google Play (API doc 27). The purchase counts only when the API confirms it: the app hands the purchase
 * token in, the API asks Google. A paid purchase that did not reach the API is handed in again whenever this page opens.
 */
class BuyViewModel(
    private val providerId: String,
    private val isOwner: Boolean,
    private val billing: Billing,
    private val providers: Providers,
    private val onMembership: (Membership) -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(BuyState())
    val state: StateFlow<BuyState> = _state.asStateFlow()

    init {
        if (isOwner) {
            viewModelScope.launch { billing.updates.collect(::onUpdate) }
            load()
        } else {
            _state.update { it.copy(loading = false) }
        }
    }

    fun load() {
        if (!isOwner) return
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            val offers = billing.offers(BuyRules.PRODUCTS.values).orEmpty()
            val mine = readPurchases()
            _state.update { it.copy(loading = false, offers = BuyRules.offers(offers), purchases = mine.orEmpty()) }
            handIn(BuyRules.toHandIn(mine.orEmpty(), providerId), announce = false)
        }
    }

    private suspend fun readPurchases(): List<StorePurchase>? = billing.purchases()?.filter { it.accountId == providerId }

    fun buy(activity: Activity, offer: PlanOffer, action: BuyAction) {
        if (_state.value.busy != null) return
        val old = _state.value.owned
        val change = action == BuyAction.UPGRADE || action == BuyAction.DOWNGRADE
        if (action != BuyAction.BUY && !(change && old != null)) return
        val replace = if (change && old != null) Replacement(old.token, old.productIds.first(), later = action == BuyAction.DOWNGRADE) else null
        _state.update { it.copy(busy = offer.planCode, notice = null) }
        viewModelScope.launch {
            // The page may be old: the kurum may have got a membership on another device or in the App Store meanwhile. Nobody pays
            // twice, so Google Play opens only when the API says now what the button said.
            val now = try {
                providers.membership(providerId)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                return@launch finish(BuyNotice(if (e is ApiNetworkException) R.string.error_network else R.string.pbuy_failed, false))
            }
            onMembership(now)
            if (BuyRules.action(now, offer.planCode, isOwner, old != null) != action) return@launch finish(BuyNotice(R.string.pbuy_changed, false))
            if (!billing.buy(activity, offer, providerId, replace)) finish(BuyNotice(R.string.pbuy_failed, false))
        }
    }

    /** "Satın almaları geri yükle": hands in everything this Google account holds for the kurum, also what was confirmed before. */
    fun restore() {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = "", notice = null) }
        viewModelScope.launch {
            val mine = readPurchases()
            val paid = mine.orEmpty().filter { it.paid }
            when {
                mine == null -> finish(BuyNotice(R.string.pbuy_unreachable, false))
                paid.isEmpty() -> finish(BuyNotice(R.string.pbuy_nothing_to_restore, false))
                else -> handIn(paid)
            }
        }
    }

    private suspend fun onUpdate(update: BillingUpdate) {
        when (update) {
            BillingUpdate.Cancelled -> finish(null)
            BillingUpdate.Failed -> finish(BuyNotice(R.string.pbuy_failed, false))
            BillingUpdate.AlreadyOwned -> finish(BuyNotice(R.string.pbuy_already_owned, false))
            is BillingUpdate.Purchased -> {
                val mine = update.purchases.filter { it.accountId == providerId }
                val paid = mine.filter { it.paid }
                when {
                    paid.isNotEmpty() -> handIn(paid)
                    mine.isNotEmpty() -> finish(BuyNotice(R.string.pbuy_pending, true))
                    else -> finish(null)
                }
            }
        }
    }

    /** [announce] false: only a failure is said (the plan card shows the rest). */
    private suspend fun handIn(purchases: List<StorePurchase>, announce: Boolean = true) {
        if (purchases.isEmpty()) return
        _state.update { it.copy(busy = it.busy ?: "") }
        var notice: BuyNotice? = null
        for (p in purchases) {
            notice = try {
                onMembership(providers.attachGooglePurchase(providerId, p.token))
                BuyNotice(R.string.pbuy_done, true)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                BuyNotice(errorText(e), false)
            }
        }
        val fresh = readPurchases()
        _state.update { it.copy(purchases = fresh ?: it.purchases) }
        finish(notice?.takeIf { announce || !it.success })
    }

    private fun finish(notice: BuyNotice?) = _state.update { it.copy(busy = null, notice = notice) }

    private fun errorText(e: Exception): Int = when ((e as? ApiError)?.code) {
        "MEMBERSHIP_ALREADY_ACTIVE" -> R.string.pbuy_err_other_active
        "PURCHASE_ALREADY_USED", "APP_ACCOUNT_TOKEN_MISMATCH" -> R.string.pbuy_err_used
        "PURCHASE_NOT_ACTIVE", "INVALID_PURCHASE_TOKEN" -> R.string.pbuy_err_not_active
        // The payment is safe: it is handed in again at the next visit, and Google refunds what is never confirmed.
        else -> R.string.pbuy_err_not_confirmed
    }
}
