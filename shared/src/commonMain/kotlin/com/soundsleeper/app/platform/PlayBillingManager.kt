package com.soundsleeper.app.platform

import com.soundsleeper.app.domain.model.BillingProductDetails
import com.soundsleeper.app.domain.model.BillingPurchaseResult

/** 스토어 결제(RevenueCat 경유 Google Play Billing) 창구. 상품 조회·결제 화면·보유 구매 조회를 맡는다. */
expect class PlayBillingManager {
    /** 판매 중인 요금제·오퍼와 현지화된 가격을 조회한다. 결제가 설정되지 않았으면 빈 목록. */
    suspend fun queryProductDetails(productIds: List<String>): List<BillingProductDetails>
    /** [planId] 는 [BillingProductDetails.planId] — 화면에 보여 준 바로 그 오퍼로 결제한다. */
    suspend fun launchPurchaseFlow(planId: String): BillingPurchaseResult?
    /** 이 스토어 계정이 지금 가진 구독 구매들(구매 복원용). */
    suspend fun queryActivePurchases(): List<BillingPurchaseResult>
}
