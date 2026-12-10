package dev.wonjin.filmroll.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import dev.wonjin.filmroll.data.store.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * FilmRoll Pro — 일회성 구매(non-consumable) 단일 상품.
 *
 * 해금 항목: Pro 필름 6종 + 전면 광고 제거 (배너는 유지 — 롤 화면 수익원).
 *
 * 상태는 [SettingsStore.proUnlocked]에 저장하고, 앱 시작 시
 * [connect]의 queryPurchases로 Play 영수증을 재확인해 복원한다.
 */
class ProManager(
    private val context: Context,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) : PurchasesUpdatedListener {

    val skuPro = "filmroll_pro"

    private val billing = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            com.android.billingclient.api.PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    private var productDetails: ProductDetails? = null
    private val _connecting = MutableStateFlow(false)
    val connecting: StateFlow<Boolean> = _connecting

    /** Activity에서 호출 — 연결 + 상품 조회 + 기존 구매 복원 */
    fun connect(activity: Activity) {
        _connecting.value = true
        billing.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                _connecting.value = false
                if (result.responseCode != BillingClient.BillingResponseCode.OK) return
                queryProduct(activity)
                restorePurchases()
            }

            override fun onBillingServiceDisconnected() {
                // 다음 화면 진입 때 connect가 다시 시도한다
            }
        })
    }

    private fun queryProduct(activity: Activity) {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(skuPro)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        billing.queryProductDetailsAsync(params) { result, queryResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                productDetails = queryResult.productDetailsList.firstOrNull()
            }
        }
    }

    /** Play 영수증 재확인 — 재설치 후 복원 */
    private fun restorePurchases() {
        billing.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { _, purchases ->
            val owned = purchases.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            if (owned) {
                scope.launch { settings.setProUnlocked(true) }
            }
        }
    }

    /** Pro 구매 시작. 상품 정보가 아직 없으면 false */
    fun launchPurchase(activity: Activity): Boolean {
        val details = productDetails ?: return false
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            )
            .build()
        billing.launchBillingFlow(activity, params)
        return true
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        if (result.responseCode != BillingClient.BillingResponseCode.OK) return
        purchases?.forEach { purchase ->
            val isPro = purchase.products.contains(skuPro)
            if (!isPro) return@forEach
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                scope.launch { settings.setProUnlocked(true) }
                if (!purchase.isAcknowledged) {
                    billing.acknowledgePurchase(
                        AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(purchase.purchaseToken)
                            .build()
                    ) { }
                }
            }
        }
    }
}