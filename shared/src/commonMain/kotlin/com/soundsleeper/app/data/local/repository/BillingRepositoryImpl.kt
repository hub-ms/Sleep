package com.soundsleeper.app.data.local.repository

import com.soundsleeper.app.data.auth.UserCacheManager
import com.soundsleeper.app.data.remote.api.BillingApi
import com.soundsleeper.app.data.remote.mapper.toDomain
import com.soundsleeper.app.data.remote.mapper.toPurchaseVerifyRequest
import com.soundsleeper.app.data.remote.mapper.toRestorePurchasesRequest
import com.soundsleeper.app.domain.model.BillingPurchaseResult
import com.soundsleeper.app.domain.model.PricingTier
import com.soundsleeper.app.domain.model.SubscriptionStatus
import com.soundsleeper.app.domain.premium.TrialReminderCoordinator
import com.soundsleeper.app.domain.repository.BillingRepository

/** [BillingRepository] 구현. 서버 응답의 프리미엄 여부를 사용자 캐시에도 바로 반영한다. */
class BillingRepositoryImpl(
    private val billingApi: BillingApi,
    private val userCacheManager: UserCacheManager,
    /** 체험 종료 안내 예약을 구독 상태에 맞춘다(체험 오퍼로 결제한 기기에서만 동작). */
    private val trialReminder: TrialReminderCoordinator? = null,
) : BillingRepository {

    override suspend fun verifyPurchase(purchase: BillingPurchaseResult): Result<SubscriptionStatus> =
        billingApi.verifyPurchase(purchase.toPurchaseVerifyRequest())
            .map { it.toDomain() }
            .applyEntitlement()

    override suspend fun restorePurchases(purchases: List<BillingPurchaseResult>): Result<SubscriptionStatus> =
        billingApi.restorePurchases(purchases.toRestorePurchasesRequest())
            .map { it.toDomain() }
            .applyEntitlement()

    override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> =
        billingApi.getStatus()
            .map { it.toDomain() }
            .applyEntitlement()

    override suspend fun getPricingTier(): Result<PricingTier> =
        billingApi.getPricingTier().map { it.toDomain() }

    override suspend fun getPublicPricingTier(): Result<PricingTier> =
        billingApi.getPublicPricingTier().map { it.toDomain() }

    /** 성공했으면 사용자 캐시의 프리미엄 여부를 갱신한다(PremiumGate가 곧바로 따라 바뀐다). */
    private fun Result<SubscriptionStatus>.applyEntitlement(): Result<SubscriptionStatus> =
        onSuccess {
            userCacheManager.updatePremiumStatus(it)
            trialReminder?.onSubscriptionStatus(it)
        }
}
