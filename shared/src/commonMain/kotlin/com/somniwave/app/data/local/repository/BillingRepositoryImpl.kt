package com.somniwave.app.data.local.repository

import com.somniwave.app.data.auth.UserCacheManager
import com.somniwave.app.data.remote.api.BillingApi
import com.somniwave.app.data.remote.mapper.toDomain
import com.somniwave.app.data.remote.mapper.toPurchaseVerifyRequest
import com.somniwave.app.data.remote.mapper.toRestorePurchasesRequest
import com.somniwave.app.data.remote.mapper.toStatus
import com.somniwave.app.domain.model.BillingPurchaseResult
import com.somniwave.app.domain.model.EarlyBirdOffer
import com.somniwave.app.domain.model.EarlyBirdStatus
import com.somniwave.app.platform.DeviceIdentity
import kotlin.time.Clock
import com.somniwave.app.domain.model.SubscriptionStatus
import com.somniwave.app.domain.repository.BillingRepository

/** [BillingRepository] 구현. 서버 응답의 프리미엄 여부를 사용자 캐시에도 바로 반영한다. */
class BillingRepositoryImpl(
    private val billingApi: BillingApi,
    private val userCacheManager: UserCacheManager,
    private val deviceIdentity: DeviceIdentity? = null,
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

    override suspend fun getEarlyBird(isGuest: Boolean): Result<EarlyBirdOffer?> {
        return getEarlyBirdStatus(isGuest).map { it.offer }
    }

    override suspend fun getEarlyBirdStatus(isGuest: Boolean): Result<EarlyBirdStatus> {
        val response = if (isGuest) {
            // 기기 키가 없으면 게스트 창을 열 방법이 없다 — 가입하면 서버가 가입 시각부터 연다.
            val hash = deviceIdentity?.deviceHash() ?: return Result.success(EarlyBirdStatus())
            billingApi.startGuestEarlyBird(hash)
        } else {
            billingApi.getEarlyBird()
        }
        return response.map { it.toStatus(Clock.System.now().toEpochMilliseconds()) }
    }

    /** 성공했으면 사용자 캐시의 프리미엄 여부를 갱신한다(PremiumGate가 곧바로 따라 바뀐다). */
    private fun Result<SubscriptionStatus>.applyEntitlement(): Result<SubscriptionStatus> =
        onSuccess {
            userCacheManager.updatePremiumStatus(it)
        }
}
