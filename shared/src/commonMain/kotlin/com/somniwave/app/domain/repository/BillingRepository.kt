package com.somniwave.app.domain.repository

import com.somniwave.app.domain.model.BillingPurchaseResult
import com.somniwave.app.domain.model.EarlyBirdOffer
import com.somniwave.app.domain.model.EarlyBirdStatus
import com.somniwave.app.domain.model.SubscriptionStatus

/** 구독 결제 결과를 서버에서 검증·복원하고 상태를 조회하는 저장소. */
interface BillingRepository {
    /** 방금 끝난 구매를 서버에 보내 검증하고 계정에 묶는다. */
    suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus>
    /** 기기에 남아 있는 구매들을 서버에 다시 보내 이 계정에 묶는다("구매 복원"). */
    suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus>
    /** 서버가 아는 이 계정의 현재 구독 상태. */
    suspend fun getSubscriptionStatus(): Result<SubscriptionStatus>
    /**
     * 24시간 얼리버드 창. 자격이 없거나 끝났으면 null. 게스트는 이 기기의 창을 연다(처음이면 지금부터).
     * 실패하면 Result.failure — 화면은 할인을 약속하지 않고 정가로 보여준다.
     */
    suspend fun getEarlyBird(isGuest: Boolean): Result<EarlyBirdOffer?>
    /** 페이월용 상세 상태. 기존 구현은 유효 오퍼만 제공하며 만료 여부는 false로 처리한다. */
    suspend fun getEarlyBirdStatus(isGuest: Boolean): Result<EarlyBirdStatus> =
        getEarlyBird(isGuest).map { EarlyBirdStatus(offer = it) }
}
