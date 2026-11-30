package com.soundsleeper.app.platform

import com.soundsleeper.app.domain.model.BillingProductDetails
import com.soundsleeper.app.domain.model.BillingPurchaseResult

/** JVM에는 스토어 결제가 없다. 상품·구매가 없는 것으로 응답한다. */
actual class PlayBillingManager {
    /** 항상 빈 목록. */
    actual suspend fun queryProductDetails(productIds: List<String>): List<BillingProductDetails> = emptyList()
    /** 항상 null(구매 없음). */
    actual suspend fun launchPurchaseFlow(planId: String): BillingPurchaseResult? = null
    /** 항상 빈 목록. */
    actual suspend fun queryActivePurchases(): List<BillingPurchaseResult> = emptyList()
}
