package com.soundsleeper.app.data.remote.mapper

import com.soundsleeper.app.data.remote.dto.request.PurchaseVerifyRequest
import com.soundsleeper.app.data.remote.dto.request.RestorePurchasesRequest
import com.soundsleeper.app.data.remote.dto.response.PricingTierResponse
import com.soundsleeper.app.data.remote.dto.response.SubscriptionResponse
import com.soundsleeper.app.domain.model.BillingPurchaseResult
import com.soundsleeper.app.domain.model.PricingTier
import com.soundsleeper.app.domain.model.SubscriptionStatus

/** 구독 응답을 도메인 상태로 바꾼다. */
fun SubscriptionResponse.toDomain(): SubscriptionStatus = SubscriptionStatus(
    isPremium = isPremium,
    productId = productId,
    status = status,
    expiryTimeMillis = expiryTimeMillis,
    willRenew = willRenew,
)

/** 요금제 분기 응답을 도메인 값으로 바꾼다. */
fun PricingTierResponse.toDomain(): PricingTier = PricingTier(
    legacyEligible = legacyEligible,
    earlyBirdOpen = earlyBirdOpen,
    legacyCutoffAt = legacyCutoffAt,
)

/** 스토어 구매 결과를 검증 요청으로 바꾼다. */
fun BillingPurchaseResult.toPurchaseVerifyRequest(): PurchaseVerifyRequest = PurchaseVerifyRequest(
    productId = productId,
    purchaseToken = purchaseToken,
    orderId = orderId,
)
/** 구매 목록을 복원 요청으로 바꾼다. */
fun List<BillingPurchaseResult>.toRestorePurchasesRequest(): RestorePurchasesRequest = RestorePurchasesRequest(
    purchases = map { it.toPurchaseVerifyRequest() }
)
