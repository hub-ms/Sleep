package com.somniwave.app.data.remote.mapper

import com.somniwave.app.data.remote.dto.request.PurchaseVerifyRequest
import com.somniwave.app.data.remote.dto.request.RestorePurchasesRequest
import com.somniwave.app.data.remote.dto.response.EarlyBirdResponse
import com.somniwave.app.data.remote.dto.response.SubscriptionResponse
import com.somniwave.app.domain.model.BillingPurchaseResult
import com.somniwave.app.domain.model.EarlyBirdOffer
import com.somniwave.app.domain.model.EarlyBirdStatus
import kotlin.time.Instant
import com.somniwave.app.domain.model.SubscriptionStatus

/** 구독 응답을 도메인 상태로 바꾼다. */
fun SubscriptionResponse.toDomain(): SubscriptionStatus = SubscriptionStatus(
    isPremium = isPremium,
    productId = productId,
    status = status,
    expiryTimeMillis = expiryTimeMillis,
    willRenew = willRenew,
)

/**
 * 얼리버드 응답을 도메인 값으로 바꾼다. 자격이 없거나 시각을 못 읽으면 null(할인을 약속하지 않는다).
 * [deviceNowMillis] 는 응답을 받은 순간의 기기 시각 — 서버 시각과의 차이를 보정값으로 남긴다.
 */
fun EarlyBirdResponse.toDomain(deviceNowMillis: Long): EarlyBirdOffer? {
    if (!eligible) return null
    val endsAt = endsAt?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() } ?: return null
    val serverNow = serverNow?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
    return EarlyBirdOffer(
        endsAtMillis = endsAt,
        clockOffsetMillis = serverNow?.minus(deviceNowMillis) ?: 0L,
    )
}

/** 페이월용 얼리버드 상태. 종료 시각이 서버 시각을 지났을 때만 만료 안내 대상으로 판정한다. */
fun EarlyBirdResponse.toStatus(deviceNowMillis: Long): EarlyBirdStatus {
    val endsAtMillis = endsAt
        ?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
        ?: return EarlyBirdStatus(trialEligible = trialEligible)
    val serverNowMillis = serverNow
        ?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
    val offer = if (eligible) {
        EarlyBirdOffer(
            endsAtMillis = endsAtMillis,
            clockOffsetMillis = serverNowMillis?.minus(deviceNowMillis) ?: 0L,
        )
    } else {
        null
    }
    return EarlyBirdStatus(
        offer = offer,
        expired = !eligible && serverNowMillis != null && endsAtMillis <= serverNowMillis,
        trialEligible = trialEligible,
    )
}

/** 스토어 구매 결과를 검증 요청으로 바꾼다. */
fun BillingPurchaseResult.toPurchaseVerifyRequest(): PurchaseVerifyRequest = PurchaseVerifyRequest(
    productId = productId,
    purchaseToken = purchaseToken,
)
/** 구매 목록을 복원 요청으로 바꾼다. */
fun List<BillingPurchaseResult>.toRestorePurchasesRequest(): RestorePurchasesRequest = RestorePurchasesRequest(
    purchases = map { it.toPurchaseVerifyRequest() }
)
