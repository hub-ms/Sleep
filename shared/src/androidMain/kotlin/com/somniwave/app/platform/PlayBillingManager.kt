package com.somniwave.app.platform

import com.somniwave.app.domain.model.pickIntroPhase
import android.content.Context
import androidx.media3.common.util.UnstableApi
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryPurchasesAsync
import com.somniwave.app.util.qa.QaLog
import com.somniwave.app.util.qa.QaEvent
import com.revenuecat.purchases.kmp.Purchases
import com.revenuecat.purchases.kmp.ktx.awaitGetProducts
import com.revenuecat.purchases.kmp.ktx.awaitPurchase
import com.revenuecat.purchases.kmp.models.Period
import com.revenuecat.purchases.kmp.models.PeriodUnit
import com.revenuecat.purchases.kmp.models.StoreProduct
import com.revenuecat.purchases.kmp.models.SubscriptionOption
import com.revenuecat.purchases.kmp.models.freePhase
import com.revenuecat.purchases.kmp.models.fullPricePhase
import com.somniwave.app.domain.model.BillingProductDetails
import com.somniwave.app.domain.model.BillingProducts
import com.somniwave.app.domain.model.BillingPurchaseResult
import com.somniwave.app.domain.model.BillingPurchaseState
import io.github.aakira.napier.Napier
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Play Console 에서 연간 일반 무료체험 오퍼에 붙이는 태그. */
private const val FREE_TRIAL_OFFER_TAG = "free-trial"

/** Play Billing 서비스 연결 자체가 실패했음을 호출자에게 알린다. */
class BillingConnectionException(
    responseCode: Int,
    debugMessage: String,
) : Exception("Play Billing 연결 실패 (responseCode=$responseCode): $debugMessage")

/**
 * 상품 조회·구매 플로우는 RevenueCat SDK(Purchases.sharedInstance)로 처리한다. 구매 엔진만
 * RevenueCat으로 옮기고, 백엔드(Spring)의 자체 영수증 검증은 그대로 유지하기로 했기 때문에
 * RevenueCat이 반환하는 StoreTransaction.purchaseToken(=Google Play의 원본 purchase token)을
 * 그대로 백엔드에 전달한다.
 *
 * 다만 RevenueCat의 복원/CustomerInfo API는 이미 활성화된 구독의 원본 purchase token을
 * 노출하지 않는다. 백엔드의 /api/billing/restore는 이 raw token이 꼭 필요하므로,
 * queryActivePurchases()만 별도의 최소 raw BillingClient로 직접 조회한다.
 */
actual class PlayBillingManager(context: Context) {

    // 복원(queryActivePurchases) 전용 조회용 클라이언트. 이 클라이언트로는 구매 플로우를
    // 띄우지 않으므로 리스너는 호출될 일이 없다.
    private val restoreBillingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener { _, _ -> }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    /** 구매 조회용 BillingClient가 연결돼 있지 않으면 연결될 때까지 기다린다. */
    private suspend fun ensureConnected() {
        if (restoreBillingClient.isReady) return

        // startConnection 의 리스너는 자동 재연결 과정에서 여러 번 호출될 수 있어 isActive 로 막는다.
        val setupResult = suspendCancellableCoroutine { cont ->
            restoreBillingClient.startConnection(
                object : BillingClientStateListener {
                    override fun onBillingSetupFinished(billingResult: BillingResult) {
                        if (cont.isActive) cont.resume(billingResult)
                    }

                    override fun onBillingServiceDisconnected() {
                        Napier.w("PlayBillingManager: billing service disconnected")
                    }
                }
            )
        }

        if (setupResult.responseCode != BillingResponseCode.OK) {
            Napier.e(
                "PlayBillingManager: billing setup failed" +
                        " responseCode=${setupResult.responseCode}" +
                        " debugMessage=${setupResult.debugMessage}"
            )
            throw BillingConnectionException(setupResult.responseCode, setupResult.debugMessage)
        }
    }

    /** RevenueCat에서 구독 상품의 요금제·오퍼를 조회해 화면용 상품 정보로 바꾼다. */
    actual suspend fun queryProductDetails(productIds: List<String>): List<BillingProductDetails> {
        // RevenueCat 키가 아직 설정되지 않은 동안(local.properties: revenuecat.api.key)에는
        // Purchases.sharedInstance 접근 자체가 크래시를 일으키므로 isConfigured로 먼저 확인한다.
        if (!Purchases.isConfigured) {
            // 🐛 버그 수정: "구독상품 찾을 수 없음" 버그 재현 시 이 경로가 조용한 Warn 로그 한
            // 줄로 묻혀 있어서, "RevenueCat이 애초에 미설정"인 경우와 "설정은 됐는데 상품이
            // 0개 반환됨"(Play Console/RevenueCat 대시보드 설정 문제)을 로그만으로 구분할 수
            // 없었다. Error 레벨로 올려 둘을 구분할 수 있게 한다.
            Napier.e("PlayBillingManager: RevenueCat 미설정 — 상품 조회를 건너뜁니다 (local.properties: revenuecat.api.key 확인 필요)")
            return emptyList()
        }
        val products = Purchases.sharedInstance.awaitGetProducts(productIds)

        val summary = "PlayBillingManager: queryProductDetails" +
                " requested=[${productIds.joinToString()}]" +
                " returned=${products.size}[${products.joinToString { it.purchasingData.productId }}]"
        if (products.size < productIds.size) Napier.e(summary) else Napier.d(summary)
        // 연간 무료체험 오퍼가 안 보일 때 원인을 가르는 로그: Play 가 체험 오퍼를 아예 안 줬는지
        // (이미 구독한 계정은 대상 아님) 우리가 고르다 버렸는지가 여기서 갈린다.
        products.forEach { product ->
            QaLog.log(
                QaEvent.BILL_PRODUCTS,
                "step" to "raw_options",
                "product" to product.id,
                "options" to product.subscriptionOptionCandidates().joinToString(";") { option ->
                    "${option.id}|tags=${option.tags.joinToString(",")}|" +
                        option.pricingPhases.joinToString(">") { phase ->
                            "${phase.price.amountMicros / 1_000_000}${phase.price.currencyCode}/${phase.billingPeriod.toIso8601()}"
                        }
                },
            )
        }

        return products.flatMap { it.toDomainList() }
    }

    /** [planId] 오퍼로 Play 결제 화면을 띄우고 결과 구매를 돌려준다. 사용자가 취소하면 null. */
    @UnstableApi
    actual suspend fun launchPurchaseFlow(
        planId: String
    ): BillingPurchaseResult? {

        if (!Purchases.isConfigured) {
            Napier.w(
                "PlayBillingManager: RevenueCat 미설정 — 구매 플로우를 건너뜁니다"
            )
            return null
        }

        val products =
            Purchases.sharedInstance.awaitGetProducts(
                BillingProducts.ALL_PRODUCTS
            )

        val option =
            products
                .flatMap { it.subscriptionOptionCandidates() }
                .firstOrNull { it.id == planId }
                ?: run {
                    Napier.e(
                        "PlayBillingManager: planId=$planId 에 해당하는 상품을 찾을 수 없습니다."
                    )
                    return null
                }

        return try {
            // 🐛 버그 수정: 여기서 바로 queryActivePurchases() 로 넘어가 있었다 — Play 결제창을
            // 띄우는 awaitPurchase() 호출이 빠진 채였다. 그래서 구매 버튼을 눌러도 결제창이 뜨지
            // 않고, 빈 purchaseToken 으로 백엔드 검증을 시도해 항상 "구매 실패"가 떴다.
            //
            // awaitPurchase() 가 반환하는 KMP StoreTransaction 에는 purchaseToken 이 없다
            // (transactionId/productIds/purchaseTime 뿐). 그래서 구매가 끝난 뒤에도 토큰은
            // 여전히 raw BillingClient(queryActivePurchases)로 조회해야 한다.
            Purchases.sharedInstance.awaitPurchase(subscriptionOption = option)

            // 🐛 버그 수정: 결제 직후엔 raw BillingClient 가 새 구매를 아직 못 볼 때가 있다. 그러면
            // 토큰이 빈 문자열로 서버에 가서 InvalidToken 으로 거부되고 프리미엄이 기록되지 않았다.
            // 토큰이 보일 때까지 짧게 몇 번 다시 조회한다.
            var rawPurchase: BillingPurchaseResult? = null
            for (attempt in 0 until TOKEN_QUERY_ATTEMPTS) {
                rawPurchase = queryActivePurchases().firstOrNull {
                    it.productId == option.purchasingData.productId && it.purchaseToken.isNotBlank()
                }
                if (rawPurchase != null) break
                kotlinx.coroutines.delay(TOKEN_QUERY_INTERVAL_MS)
            }
            if (rawPurchase == null) {
                Napier.e("launchPurchaseFlow: 결제는 끝났지만 구매 토큰을 찾지 못했습니다.")
                error("purchase token not found after purchase")
            }

            BillingPurchaseResult(
                productId = option.purchasingData.productId,

                purchaseToken = rawPurchase.purchaseToken,

                state =
                    BillingPurchaseState.PURCHASED,

                isAcknowledged = true,
            )

        } catch (e: com.revenuecat.purchases.kmp.models.PurchasesTransactionException) {

            Napier.e(
                "launchPurchaseFlow failed " +
                        "userCancelled=${e.userCancelled} " +
                        "code=${e.error.code}"
            )

            if (e.userCancelled) {
                null
            } else {
                throw e
            }
        }
    }

    /** Play Billing에서 이 기기 스토어 계정의 구독 구매를 조회한다(구매 복원용). */
    actual suspend fun queryActivePurchases(): List<BillingPurchaseResult> {
        ensureConnected()
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val result = restoreBillingClient.queryPurchasesAsync(params)
        return result.purchasesList.mapNotNull { it.toDomain() }
    }

    /**
     * 구독 상품 하나를 **base plan 당 한 장**의 카드로 펼친다.
     *
     * 예전에는 `freeTrial ?: basePlan ?: first` 로 오퍼 하나만 고르고 productId 에 구독 상품
     * ID 를 넣어 돌려줬다. 그래서 월간·연간이 한 장으로 접혔고, 화면은 카드 한 장만 그렸다.
     *
     * ## 묶는 키가 주기가 아니라 base plan 인 이유
     *
     * 같은 연간에 기본 요금제와 프로모 오퍼가 같이 오면 카드가 두 장 생긴다. 사용자가
     * "무료체험도 할인도 없는 연간"을 고를 이유는 없으므로 혜택이 붙은 쪽만 남긴다.
     * 예전에는 결제 주기로 묶었는데, 주기가 같은 **서로 다른** 요금제가 생기면 그 둘까지
     * 하나로 접혀 버린다. base plan ID 로 묶으면 그런 사고가 없다.
     */
    private fun StoreProduct.toDomainList(): List<BillingProductDetails> {
        return subscriptionOptionCandidates().mapNotNull { option ->
            option.toDomain(
                purchasingData.productId
            )
        }
    }

    /**
     * 이 상품(base plan)에서 화면에 올릴 수 있는 오퍼들. 조회와 구매가 같은 목록을 써야 planId 가 어긋나지 않는다.
     *
     * KMP SDK 는 전체 목록 대신 기본 요금제·첫 무료체험·첫 할인·기본 오퍼만 내준다. 얼리버드 오퍼도 첫 phase 가
     * 무료라 `freeTrial`/`defaultOffer` 자리를 얼리버드가 차지하면 일반 체험 오퍼가 목록에서 빠질 수 있다 —
     * 그래서 두 오퍼는 Play Console 태그(free-trial, early-bird)로 따로 집어 온다.
     */
    private fun StoreProduct.subscriptionOptionCandidates(): List<SubscriptionOption> = buildList {
        val options = subscriptionOptions ?: return@buildList
        options.basePlan?.let(::add)
        addAll(options.withTag(FREE_TRIAL_OFFER_TAG))
        addAll(options.withTag(BillingProducts.EARLY_BIRD_OFFER_TAG))
        options.freeTrial?.let(::add)
        options.introOffer?.let(::add)
        options.defaultOffer?.let(::add)
    }.distinctBy { it.id }

    private val SubscriptionOption.isEarlyBirdOffer: Boolean
        get() = BillingProducts.EARLY_BIRD_OFFER_TAG in tags ||
            id.substringAfter(':', "") == BillingProducts.EARLY_BIRD_OFFER_ID

    /** RevenueCat 구독 옵션을 화면용 상품 정보로 바꾼다. 정가 단계가 없으면 null. */
    private fun SubscriptionOption.toDomain(
        productId: String
    ): BillingProductDetails? {

        val fullPhase = fullPricePhase ?: return null

        val freeTrialPhase = freePhase ?: pricingPhases.firstOrNull { phase ->
            phase.price.amountMicros == 0L
        }

        val introPhase = pickIntroPhase(pricingPhases, fullPhase) { it.price.amountMicros }

        return BillingProductDetails(
            productId = productId,

            planId = id,

            formattedPrice =
                fullPhase.price.formatted,

            priceAmountMicros =
                fullPhase.price.amountMicros,

            currencyCode =
                fullPhase.price.currencyCode,

            billingPeriodIso8601 = fullPhase.billingPeriod.toIso8601(),

            freeTrialPeriodIso8601 = freeTrialPhase?.billingPeriod?.toIso8601(),

            offerId =
                id.substringAfter(
                    ':',
                    missingDelimiterValue = ""
                ).takeIf {
                    it.isNotEmpty()
                },

            introPriceFormatted =
                introPhase?.price?.formatted,

            introPriceAmountMicros =
                introPhase?.price?.amountMicros,

            introPeriodIso8601 =
                introPhase?.billingPeriod?.toIso8601(),

            introCycleCount =
                introPhase?.billingCycleCount,

            isEarlyBird = isEarlyBirdOffer,
        )
    }

    /**
     * 🐛 버그 수정: RevenueCat KMP SDK의 [Period]는 `toString()`을 오버라이드하지 않는다 —
     * `billingPeriod.toString()`은 "P1Y" 같은 ISO-8601이 아니라 기본 `Object.toString()`
     * (`Period@해시`)을 반환했다. [BillingPeriod.parse]가 이걸 못 읽어서 주기 접미사·추천
     * 뱃지·연간 할인율·구독 타임라인이 전부 화면에서 사라지는 원인이었다.
     */
    private fun Period.toIso8601(): String = when (unit) {
        PeriodUnit.YEAR -> "P${value}Y"
        PeriodUnit.MONTH -> "P${value}M"
        PeriodUnit.WEEK -> "P${value}W"
        PeriodUnit.DAY -> "P${value}D"
        PeriodUnit.UNKNOWN -> ""
    }

    /** Play 구매를 서버 검증용 결과로 바꾼다. 상품 ID가 없으면 null. */
    private fun Purchase.toDomain(): BillingPurchaseResult? {
        val productId = products.firstOrNull() ?: return null

        return BillingPurchaseResult(
            productId = productId,
            purchaseToken = purchaseToken,
            state = when (purchaseState) {
                Purchase.PurchaseState.PURCHASED ->
                    BillingPurchaseState.PURCHASED

                Purchase.PurchaseState.PENDING ->
                    BillingPurchaseState.PENDING

                else ->
                    BillingPurchaseState.UNSPECIFIED
            },
            isAcknowledged = isAcknowledged
        )
    }
}

private const val TOKEN_QUERY_ATTEMPTS = 6
private const val TOKEN_QUERY_INTERVAL_MS = 500L
