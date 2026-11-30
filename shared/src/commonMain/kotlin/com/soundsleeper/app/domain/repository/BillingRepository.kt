package com.soundsleeper.app.domain.repository

import com.soundsleeper.app.domain.model.BillingPurchaseResult
import com.soundsleeper.app.domain.model.PricingTier
import com.soundsleeper.app.domain.model.SubscriptionStatus

/** 구독 결제 결과를 서버에서 검증·복원하고 상태를 조회하는 저장소. */
interface BillingRepository {
    /** 방금 끝난 구매를 서버에 보내 검증하고 계정에 묶는다. */
    suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus>
    /** 기기에 남아 있는 구매들을 서버에 다시 보내 이 계정에 묶는다("구매 복원"). */
    suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus>
    /** 서버가 아는 이 계정의 현재 구독 상태. */
    suspend fun getSubscriptionStatus(): Result<SubscriptionStatus>
    /** 이 계정에 구가(그랜드파더링) 요금제를 보여줄지. */
    suspend fun getPricingTier(): Result<PricingTier>
    /** 로그인 전(게스트)이 지금 가입하면 받게 될 요금제 분기. 계정과 무관한 공개 정보. */
    suspend fun getPublicPricingTier(): Result<PricingTier>
}
