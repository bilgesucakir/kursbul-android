package com.kursbul.app.platform.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.kursbul.core.panel.PlanOffer
import com.kursbul.core.panel.StoreOffer
import com.kursbul.core.panel.StorePhase
import com.kursbul.core.panel.StorePurchase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/** What came out of Google Play's own purchase sheet. */
sealed interface BillingUpdate {
    data class Purchased(val purchases: List<StorePurchase>) : BillingUpdate
    data object Cancelled : BillingUpdate
    data object AlreadyOwned : BillingUpdate
    data object Failed : BillingUpdate
}

/** The running purchase a plan change replaces. [later]: at the next renewal (to the cheaper plan), otherwise at once. */
data class Replacement(val token: String, val productId: String, val later: Boolean)

/** Google Play purchases of the membership; an interface so the view model is tested without Google Play. */
interface Billing {
    val updates: SharedFlow<BillingUpdate>

    /** The offers of these subscriptions for this Google account, or null when Google Play cannot be reached. */
    suspend fun offers(productIds: Collection<String>): List<StoreOffer>?

    /** The running purchases of this Google account, or null when Google Play cannot be reached. */
    suspend fun purchases(): List<StorePurchase>?

    /** Opens Google Play's purchase sheet for the kurum [providerId]; the result arrives in [updates]. False when it could not open. */
    fun buy(activity: Activity, offer: PlanOffer, providerId: String, replace: Replacement?): Boolean
}

class PlayBilling(context: Context) : Billing {
    private val _updates = MutableSharedFlow<BillingUpdate>(extraBufferCapacity = 8)
    override val updates: SharedFlow<BillingUpdate> = _updates.asSharedFlow()

    private val connecting = Mutex()
    private var details: Map<String, ProductDetails> = emptyMap()

    private val client: BillingClient by lazy {
        BillingClient.newBuilder(context.applicationContext)
            .setListener { result, purchases -> _updates.tryEmit(update(result, purchases)) }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
    }

    private fun update(result: BillingResult, purchases: List<Purchase>?): BillingUpdate = when (result.responseCode) {
        BillingResponseCode.OK -> BillingUpdate.Purchased(purchases.orEmpty().map(::toPurchase))
        BillingResponseCode.USER_CANCELED -> BillingUpdate.Cancelled
        BillingResponseCode.ITEM_ALREADY_OWNED -> BillingUpdate.AlreadyOwned
        else -> BillingUpdate.Failed
    }

    private fun toPurchase(p: Purchase) = StorePurchase(
        productIds = p.productsList.map { it.productId },
        token = p.purchaseToken,
        accountId = p.accountIdentifiers?.obfuscatedAccountId,
        paid = p.purchaseState == Purchase.PurchaseState.PURCHASED,
        acknowledged = p.isAcknowledged,
    )

    private suspend fun connect(): Boolean = connecting.withLock {
        if (client.isReady) return@withLock true
        suspendCancellableCoroutine { waiting ->
            client.startConnection(object : BillingClientStateListener {
                // The listener lives on and is called again after a reconnect; only the first answer counts here.
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (waiting.isActive) waiting.resume(result.responseCode == BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    if (waiting.isActive) waiting.resume(false)
                }
            })
        }
    }

    override suspend fun offers(productIds: Collection<String>): List<StoreOffer>? {
        if (!connect()) return null
        val query = QueryProductDetailsParams.newBuilder().setProductList(
            productIds.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(ProductType.SUBS).build() },
        ).build()
        val found = suspendCancellableCoroutine<List<ProductDetails>?> { waiting ->
            client.queryProductDetailsAsync(query) { result, products ->
                if (waiting.isActive) waiting.resume(products.productDetailsList.takeIf { result.responseCode == BillingResponseCode.OK })
            }
        } ?: return null
        details = found.associateBy { it.productId }
        return found.flatMap { product ->
            product.subscriptionOfferDetails.orEmpty().map { offer ->
                StoreOffer(
                    productId = product.productId,
                    basePlanId = offer.basePlanId,
                    offerToken = offer.offerToken,
                    phases = offer.pricingPhases.pricingPhaseList.map { StorePhase(it.priceAmountMicros, it.formattedPrice, it.billingPeriod) },
                )
            }
        }
    }

    override suspend fun purchases(): List<StorePurchase>? {
        if (!connect()) return null
        val query = QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build()
        return suspendCancellableCoroutine { waiting ->
            client.queryPurchasesAsync(query) { result, list ->
                if (waiting.isActive) waiting.resume(if (result.responseCode == BillingResponseCode.OK) list.map(::toPurchase) else null)
            }
        }
    }

    override fun buy(activity: Activity, offer: PlanOffer, providerId: String, replace: Replacement?): Boolean {
        val product = ProductDetailsParams.newBuilder()
            .setProductDetails(details[offer.productId] ?: return false)
            .setOfferToken(offer.offerToken)
        // The kurum's id goes with the purchase: the API gives the membership only to that kurum (doc 27).
        val flow = BillingFlowParams.newBuilder().setObfuscatedAccountId(providerId)
        if (replace != null) {
            product.setSubscriptionProductReplacementParams(
                SubscriptionProductReplacementParams.newBuilder()
                    .setOldProductId(replace.productId)
                    .setReplacementMode(
                        if (replace.later) SubscriptionProductReplacementParams.ReplacementMode.DEFERRED
                        else SubscriptionProductReplacementParams.ReplacementMode.WITH_TIME_PRORATION,
                    )
                    .build(),
            )
            flow.setSubscriptionUpdateParams(BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(replace.token).build())
        }
        return client.launchBillingFlow(activity, flow.setProductDetailsParamsList(listOf(product.build())).build()).responseCode == BillingResponseCode.OK
    }
}
