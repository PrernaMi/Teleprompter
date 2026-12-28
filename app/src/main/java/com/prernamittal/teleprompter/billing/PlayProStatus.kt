package com.prernamittal.teleprompter.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.prernamittal.teleprompter.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * [ProStatus] backed by Google Play Billing.
 *
 * Pro is one in-app product bought once ([PRODUCT_ID]). A subscription can be added later without
 * touching the rest of the app: purchases of type "subs" with [SUBSCRIPTION_ID] already count as Pro
 * here, only the buy button for it is missing.
 *
 * The last answer from Google Play is remembered, so Pro keeps working without internet.
 * [debugOverride] is true only in debug builds with the test switch on.
 */
class PlayProStatus(
    context: Context,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    debugOverride: StateFlow<Boolean>
) : ProStatus, PurchasesUpdatedListener {

    private val purchased = MutableStateFlow(false)
    private val knownPro = settings.knownPro.stateIn(scope, SharingStarted.Eagerly, false)

    override val isPro: StateFlow<Boolean> =
        combine(purchased, knownPro, debugOverride) { now, before, debug -> now || before || debug }
            .stateIn(scope, SharingStarted.Eagerly, false)

    private val _price = MutableStateFlow<String?>(null)
    override val price: StateFlow<String?> = _price

    private val _message = MutableStateFlow<String?>(null)
    override val message: StateFlow<String?> = _message

    private var product: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    override fun clearMessage() {
        _message.value = null
    }

    override fun refresh() {
        scope.launch {
            if (!connect()) return@launch
            loadProduct()
            checkPurchases()
        }
    }

    override fun buy(activity: Activity) {
        scope.launch {
            if (!connect()) {
                _message.value = "Google Play is not available right now. Check your connection and try again."
                return@launch
            }
            val details = product ?: loadProduct()
            if (details == null) {
                _message.value = "Pro is not available for purchase yet. Please try again later."
                return@launch
            }
            val params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build())
                )
                .build()
            val result = client.launchBillingFlow(activity, params)
            if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) checkPurchases()
        }
    }

    override suspend fun restore(): RestoreResult {
        if (!connect()) return RestoreResult.STORE_UNAVAILABLE
        return if (checkPurchases()) RestoreResult.RESTORED else RestoreResult.NOTHING_TO_RESTORE
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> scope.launch {
                val bought = handle(purchases.orEmpty())
                if (bought) {
                    _message.value = "Pro is unlocked. Thank you."
                } else if (purchases.orEmpty().any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                    _message.value = "Your payment is pending. Pro unlocks as soon as it goes through."
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { checkPurchases() }
            else -> _message.value = "The purchase did not go through. You were not charged."
        }
    }

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { continuation ->
            try {
                client.startConnection(object : BillingClientStateListener {
                    override fun onBillingSetupFinished(result: BillingResult) {
                        if (continuation.isActive) {
                            continuation.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                        }
                    }

                    override fun onBillingServiceDisconnected() {
                        if (continuation.isActive) continuation.resume(false)
                    }
                })
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resume(false)
            }
        }
    }

    private suspend fun loadProduct(): ProductDetails? {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        val details = suspendCancellableCoroutine<ProductDetails?> { continuation ->
            client.queryProductDetailsAsync(params) { _, found ->
                if (continuation.isActive) continuation.resume(found.productDetailsList.firstOrNull())
            }
        }
        if (details != null) {
            product = details
            _price.value = details.oneTimePurchaseOfferDetails?.formattedPrice
        }
        return details
    }

    /** Asks Google Play what this account owns. Returns true when Pro is among it. */
    private suspend fun checkPurchases(): Boolean {
        val owned = ownedPurchases(BillingClient.ProductType.INAPP) + ownedPurchases(BillingClient.ProductType.SUBS)
        val pro = handle(owned)
        // Only a clear "nothing owned" answer takes Pro away, for example after a refund
        if (!pro && owned.none { it.purchaseState == Purchase.PurchaseState.PENDING }) {
            purchased.value = false
            settings.setKnownPro(false)
        }
        return pro
    }

    private suspend fun ownedPurchases(type: String): List<Purchase> =
        suspendCancellableCoroutine { continuation ->
            val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
            client.queryPurchasesAsync(params) { result, purchases ->
                if (continuation.isActive) {
                    continuation.resume(
                        if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases else emptyList()
                    )
                }
            }
        }

    /** Confirms paid purchases with Google Play (otherwise they are refunded after three days). */
    private suspend fun handle(purchases: List<Purchase>): Boolean {
        val paid = purchases.filter { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                purchase.products.any { it == PRODUCT_ID || it == SUBSCRIPTION_ID }
        }
        paid.filterNot { it.isAcknowledged }.forEach { purchase ->
            val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
            suspendCancellableCoroutine<Unit> { continuation ->
                client.acknowledgePurchase(params) { if (continuation.isActive) continuation.resume(Unit) }
            }
        }
        if (paid.isNotEmpty()) {
            purchased.value = true
            settings.setKnownPro(true)
        }
        return paid.isNotEmpty()
    }

    companion object {
        /** One-time product id to create in Play Console. */
        const val PRODUCT_ID = "pro_unlock"

        /** Reserved for a later subscription. */
        const val SUBSCRIPTION_ID = "pro_subscription"
    }
}
