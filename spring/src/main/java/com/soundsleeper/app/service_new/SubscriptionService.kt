package com.soundsleeper.app.service_new

import com.soundsleeper.app.config.PricingProperties
import com.soundsleeper.app.config.ReviewerProperties
import com.soundsleeper.app.entity_new.SubscriptionEntity
import com.soundsleeper.app.entity_new.SubscriptionStatusType
import com.soundsleeper.app.exception.BillingException
import com.soundsleeper.app.repository_new.SubscriptionJpaRepository
import com.soundsleeper.app.repository_new.UserJpaRepository
import com.soundsleeper.app.data.remote.dto.request.PurchaseVerifyRequest
import com.soundsleeper.app.data.remote.dto.request.RestorePurchasesRequest
import com.soundsleeper.app.data.remote.dto.response.SubscriptionResponse
import com.soundsleeper.app.dto_new.response.PricingTierResponse
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 프리미엄 권한 후보가 되는 상태.
 *
 * - ACTIVE / IN_GRACE_PERIOD: 권한 유지(유예 기간에는 결제 수단 복구를 기다린다).
 * - CANCELED: 해지 예약일 뿐이라 이미 결제된 만료 시각까지는 유지한다.
 * - ON_HOLD(계정 보류)·PAUSED·EXPIRED 는 Play 정책상 권한을 회수한다.
 */
private val ENTITLEMENT_STATUSES = listOf(
    SubscriptionStatusType.ACTIVE,
    SubscriptionStatusType.IN_GRACE_PERIOD,
    SubscriptionStatusType.CANCELED,
)

/** 로그에 구매 토큰 원문을 남기지 않는다. 앞 8자만 남겨 추적만 가능하게 한다. */
internal fun maskToken(token: String?): String =
    if (token.isNullOrEmpty()) "-" else token.take(8) + "…(" + token.length + ")"

/**
 * Google Play Billing 구독 검증, 복원, RTDN(실시간 개발자 알림) 처리 및 프리미엄 권한 동기화를 담당하는 서비스.
 */
@Service
class SubscriptionService(
    private val googlePlayBillingService: GooglePlayBillingService,
    private val subscriptionRepository: SubscriptionJpaRepository,
    private val userRepository: UserJpaRepository,
    private val pricingProperties: PricingProperties,
    // 심사 계정은 결제 없이 프리미엄으로 본다. 기본값은 비활성 설정(테스트 생성자 호환).
    private val reviewerProperties: ReviewerProperties = ReviewerProperties(),
) {
    private val log = LoggerFactory.getLogger(SubscriptionService::class.java)

    /**
     * 인앱 구매 토큰을 검증하고 유저에게 프리미엄 구독 권한을 부여합니다.
     * @param userId 사용자 ID
     * @param request 구매 검증 요청 데이터 (상품 ID 및 구매 토큰 포함)
     * @return 갱신된 구독 상태 응답 객체
     */
    @Transactional
    fun verifyAndGrant(userId: Long, request: PurchaseVerifyRequest): SubscriptionResponse {
        val existing = subscriptionRepository.findByPurchaseToken(request.purchaseToken)
        if (existing != null && existing.userId != userId) {
            throw BillingException.TokenAlreadyBound()
        }

        val purchase = runCatching { googlePlayBillingService.getSubscriptionPurchase(request.purchaseToken) }
            .getOrElse { throw BillingException.InvalidToken(it) }

        val lineItem = purchase.lineItems?.firstOrNull { it.productId == request.productId }
            ?: throw BillingException.ProductMismatch()

        val status = mapSubscriptionState(purchase.subscriptionState)

        val entity = (existing ?: SubscriptionEntity(
            userId = userId,
            productId = request.productId,
            purchaseToken = request.purchaseToken,
            status = status,
        )).apply {
            productId = request.productId
            this.status = status
            orderId = lineItem.latestSuccessfulOrderId ?: request.orderId
            startTime = purchase.startTime?.let { toLocalDateTime(it) }
            expiryTime = lineItem.expiryTime?.let { toLocalDateTime(it) }
            autoRenewing = lineItem.autoRenewingPlan?.autoRenewEnabled ?: false
            updatedAt = LocalDateTime.now()
        }
        subscriptionRepository.save(entity)

        if (purchase.acknowledgementState == "ACKNOWLEDGEMENT_STATE_PENDING") {
            runCatching {
                googlePlayBillingService.acknowledgePurchase(request.productId, request.purchaseToken)
            }.onFailure { log.warn("구매 승인(acknowledge) 실패, 다음 RTDN/복원 시 재시도됨: ${it.message}") }
        }

        syncUserPremiumFlag(userId)
        return entity.toResponse()
    }

    /** 여러 구매를 하나씩 검증해 이 계정에 묶은 뒤 최종 구독 상태를 돌려준다. */
    @Transactional
    fun restore(userId: Long, request: RestorePurchasesRequest): SubscriptionResponse {
        request.purchases.forEach { purchase ->
            runCatching { verifyAndGrant(userId, purchase) }
                .onFailure { log.warn("구매 복원 중 항목 검증 실패 (token=${maskToken(purchase.purchaseToken)}): ${it.message}") }
        }
        return currentStatus(userId)
    }

    /** 이 계정의 활성 구독 중 만료가 가장 늦은 것의 상태. 없으면 NONE. */
    fun currentStatus(userId: Long): SubscriptionResponse {
        // 앱은 화면 진입마다 이 값으로 프리미엄 표시를 맞춘다. 심사 계정은 구독 기록이 없어도
        // 프리미엄으로 응답해야 로그인 직후 받은 프리미엄이 바로 풀리지 않는다.
        if (isPremiumReviewer(userId)) return SubscriptionResponse(isPremium = true, status = "ACTIVE")
        return findEntitledSubscription(userId)?.toResponse() ?: SubscriptionResponse(isPremium = false)
    }

    // 가입일이 전환 시각보다 이전이면 구가를 유지한다. cutoff 가 비어 있으면(전환 전) 항상
    // true — 신가 base plan 을 아직 안 만든 상태에서 괜히 신규 유저를 걸러내지 않도록.
    fun pricingTier(userId: Long, now: Instant = Instant.now()): PricingTierResponse {
        val cutoff = pricingProperties.legacyCutoffAt
            ?: return tierResponse(legacyEligible = true, now = now)
        val createdAt = userRepository.findById(userId).orElse(null)
            ?.createdAt
            ?.atZone(ZoneId.systemDefault())
            ?.toInstant()
            ?: return tierResponse(legacyEligible = true, now = now)
        return tierResponse(legacyEligible = createdAt.isBefore(cutoff), now = now)
    }

    /**
     * 로그인 전(게스트) 요금제 분기. 지금 가입하면 어느 코호트에 들어가는지를 그대로 돌려준다 —
     * 전환 전이면 구가, 지난 뒤면 신가. 게스트가 전환 이후에도 구가를 보고 있다가 가입 직후
     * 가격이 바뀌는 일을 막고, "지금 가입하면 얼리버드" 안내의 근거가 된다.
     */
    fun publicPricingTier(now: Instant = Instant.now()): PricingTierResponse =
        tierResponse(legacyEligible = isEarlyBirdOpen(now), now = now)

    private fun isEarlyBirdOpen(now: Instant): Boolean =
        pricingProperties.legacyCutoffAt?.let { now.isBefore(it) } ?: true

    private fun tierResponse(legacyEligible: Boolean, now: Instant) = PricingTierResponse(
        legacyEligible = legacyEligible,
        earlyBirdOpen = isEarlyBirdOpen(now),
        legacyCutoffAt = pricingProperties.legacyCutoffAt?.toString(),
    )

    /**
     * RTDN 구독 알림을 받으면 Play에서 최신 상태를 다시 조회해 기록과 사용자 프리미엄 여부를 갱신한다.
     * 모르는 토큰이거나 재조회에 실패하면 건너뛴다.
     */
    @Transactional
    fun handleRtdn(purchaseToken: String, notificationType: Int) {
        val existing = subscriptionRepository.findByPurchaseToken(purchaseToken)
        if (existing == null) {
            log.info("RTDN 수신: 매칭되는 구독 레코드가 없어 건너뜀 (purchaseToken=${maskToken(purchaseToken)})")
            return
        }

        val purchase = runCatching { googlePlayBillingService.getSubscriptionPurchase(purchaseToken) }
            .getOrElse {
                log.error("RTDN 처리 중 구매 재조회 실패: ${it.message}", it)
                return
            }
        val lineItem = purchase.lineItems?.firstOrNull { it.productId == existing.productId }
            ?: purchase.lineItems?.firstOrNull()

        existing.apply {
            status = mapSubscriptionState(purchase.subscriptionState)
            expiryTime = lineItem?.expiryTime?.let { toLocalDateTime(it) }
            autoRenewing = lineItem?.autoRenewingPlan?.autoRenewEnabled ?: false
            latestNotificationType = notificationType
            updatedAt = LocalDateTime.now()
        }
        subscriptionRepository.save(existing)
        syncUserPremiumFlag(existing.userId)
    }

    // 환불(voided purchase)은 자동으로 프리미엄 권한을 해제하지 않는다 — 오탐(결제사 분쟁이
    // 해결되어 환불이 취소되는 경우 등)으로 정상 구독자의 권한을 잘못 뺏을 위험이 있어서다.
    // 운영자가 Google Play Console/이 로그를 보고 수동으로 판단하도록 경고 로그만 남긴다.
    fun logVoidedPurchase(purchaseToken: String, orderId: String?, productType: Int?, refundType: Int?) {
        val existing = subscriptionRepository.findByPurchaseToken(purchaseToken)
        log.warn(
            "RTDN 환불(voided purchase) 수신: 수동 확인 필요 " +
                "(purchaseToken=${maskToken(purchaseToken)}, orderId=$orderId, productType=$productType, " +
                "refundType=$refundType, userId=${existing?.userId})"
        )
    }

    /** 활성 구독이 있는지로 users.isPremium을 다시 계산한다(값이 바뀔 때만 저장). */
    @Transactional
    fun syncUserPremiumFlag(userId: Long) {
        if (isPremiumReviewer(userId)) return
        val isPremium = findEntitledSubscription(userId) != null
        userRepository.findById(userId).ifPresent { user ->
            if (user.isPremium != isPremium) {
                user.isPremium = isPremium
                userRepository.save(user)
            }
        }
    }

    /**
     * 지금 프리미엄 권한을 주는 구독 중 만료가 가장 늦은 것. 없으면 null.
     *
     * 만료 시각이 지난 기록은 상태와 무관하게 뺀다 — RTDN 을 놓쳐 ACTIVE 로 남은 기록이
     * 영원히 권한을 주지 않게 하기 위해서다. 해지 예약(CANCELED)은 만료 시각이 있어야만 인정한다.
     */
    private fun findEntitledSubscription(userId: Long, now: LocalDateTime = LocalDateTime.now()): SubscriptionEntity? =
        subscriptionRepository.findByUserIdAndStatusIn(userId, ENTITLEMENT_STATUSES)
            .filter { sub ->
                val expiry = sub.expiryTime
                when {
                    expiry != null -> expiry.isAfter(now)
                    else -> sub.status != SubscriptionStatusType.CANCELED
                }
            }
            .maxByOrNull { it.expiryTime ?: LocalDateTime.MAX }

    /** 프리미엄을 주는 심사 계정인지. 설정이 꺼져 있으면 DB 를 보지 않는다. */
    private fun isPremiumReviewer(userId: Long): Boolean {
        if (!reviewerProperties.enabled || !reviewerProperties.grantPremium) return false
        return userRepository.findById(userId).map { reviewerProperties.isReviewerEmail(it.email) }.orElse(false)
    }

    /** Play의 subscriptionState 문자열을 [SubscriptionStatusType]으로 바꾼다. 모르는 값은 EXPIRED. */
    private fun mapSubscriptionState(state: String?): SubscriptionStatusType = when (state) {
        "SUBSCRIPTION_STATE_ACTIVE" -> SubscriptionStatusType.ACTIVE
        "SUBSCRIPTION_STATE_IN_GRACE_PERIOD" -> SubscriptionStatusType.IN_GRACE_PERIOD
        "SUBSCRIPTION_STATE_ON_HOLD" -> SubscriptionStatusType.ON_HOLD
        "SUBSCRIPTION_STATE_PAUSED" -> SubscriptionStatusType.PAUSED
        "SUBSCRIPTION_STATE_CANCELED" -> SubscriptionStatusType.CANCELED
        "SUBSCRIPTION_STATE_EXPIRED" -> SubscriptionStatusType.EXPIRED
        else -> SubscriptionStatusType.EXPIRED
    }

    /** Play의 RFC 3339 시각을 서버 타임존 LocalDateTime으로 바꾼다. */
    private fun toLocalDateTime(rfc3339: String): LocalDateTime =
        LocalDateTime.ofInstant(Instant.parse(rfc3339), ZoneId.systemDefault())

    /** 구독 기록을 앱 응답으로 바꾼다. 활성 상태이면서 만료 전일 때만 isPremium이다. */
    private fun SubscriptionEntity.toResponse(): SubscriptionResponse = SubscriptionResponse(
        isPremium = status in ENTITLEMENT_STATUSES && (expiryTime == null || expiryTime!!.isAfter(LocalDateTime.now())),
        productId = productId,
        status = status.name,
        expiryTimeMillis = expiryTime?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
        willRenew = autoRenewing,
    )
}
