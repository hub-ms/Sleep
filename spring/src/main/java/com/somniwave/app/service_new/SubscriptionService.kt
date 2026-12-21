package com.somniwave.app.service_new

import com.somniwave.app.entity_new.SubscriptionEntity
import com.somniwave.app.entity_new.SubscriptionStatusType
import com.somniwave.app.exception.BillingException
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import com.somniwave.app.data.remote.dto.request.PurchaseVerifyRequest
import com.somniwave.app.data.remote.dto.request.RestorePurchasesRequest
import com.somniwave.app.data.remote.dto.response.SubscriptionResponse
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
    private val earlyBirdService: EarlyBirdService,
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
        // 심사용 Seed의 모의 토큰은 Google Play 구매 토큰이 아니다. 어떤 경로로도 Publisher API에 보내지 않는다.
        if (request.purchaseToken == ReviewerSeedService.REVIEWER_MOCK_PURCHASE_TOKEN) {
            throw BillingException.InvalidToken(IllegalArgumentException("Reviewer seed token is not a Play purchase"))
        }
        val existing = subscriptionRepository.findByPurchaseToken(request.purchaseToken)
        // 구독은 Play(구글) 계정에 붙는다. 그 구독을 쓰던 앱 계정이 탈퇴했다면 같은 Play 계정으로 새로 가입한
        // 계정이 이어받는다. 12-10 QA: 결제 후 탈퇴·재가입하면 Play 에는 구독이 살아 있는데 복원이 매번
        // TokenAlreadyBound 로 거절돼, 다시 결제할 수도 없고 프리미엄도 못 받는 상태가 됐다.
        // 살아 있는 다른 계정에 묶인 토큰은 계정 간 공유를 막기 위해 계속 거절한다.
        val previousOwner = existing?.userId?.takeIf { it != userId }
        if (previousOwner != null) {
            if (!isWithdrawn(previousOwner)) throw BillingException.TokenAlreadyBound()
            log.info("탈퇴 계정의 구독을 새 계정으로 옮김: from=$previousOwner to=$userId token=${maskToken(request.purchaseToken)}")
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
            this.userId = userId
            productId = request.productId
            this.status = status
            expiryTime = lineItem.expiryTime?.let { toLocalDateTime(it) }
            autoRenewing = lineItem.autoRenewingPlan?.autoRenewEnabled ?: false
            updatedAt = LocalDateTime.now()
        }
        // 처음 검증할 때만 오퍼를 기록·확인한다(복원·재검증 때 다시 판정하면 창이 끝난 뒤라 오탐이 된다).
        if (existing == null) {
            entity.offerId = lineItem.offerDetails?.offerId
            if (entity.offerId == EARLY_BIRD_OFFER_ID) {
                val startedAt = purchase.startTime?.let { Instant.parse(it) } ?: Instant.now()
                if (!earlyBirdService.wasWindowOpenAt(userId, startedAt)) {
                    entity.earlyBirdViolation = true
                    log.warn("얼리버드 창 밖 결제: userId=$userId token=${maskToken(request.purchaseToken)} startTime=${purchase.startTime}")
                }
            }
        }
        entity.acknowledgementPending = purchase.acknowledgementState == "ACKNOWLEDGEMENT_STATE_PENDING"
        if (entity.acknowledgementPending) {
            runCatching {
                googlePlayBillingService.acknowledgePurchase(request.productId, request.purchaseToken)
            }.onSuccess {
                entity.acknowledgementPending = false
            }.onFailure {
                entity.acknowledgementPending = true
                log.warn("구매 승인(acknowledge) 실패, 백그라운드 재시도 예정: ${it.message}")
            }
        }
        subscriptionRepository.save(entity)

        syncUserPremiumFlag(userId)
        previousOwner?.let { syncUserPremiumFlag(it) }
        return entity.toResponse()
    }

    /** 탈퇴(soft delete)했거나 이미 영구 삭제된 계정인지. */
    private fun isWithdrawn(userId: Long): Boolean =
        userRepository.findById(userId).map { it.isDeleted }.orElse(true)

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
        return findEntitledSubscription(userId)?.toResponse() ?: SubscriptionResponse(isPremium = false)
    }

    /**
     * RTDN 구독 알림을 받으면 Play에서 최신 상태를 다시 조회해 기록과 사용자 프리미엄 여부를 갱신한다.
     * 모르는 토큰이거나 재조회에 실패하면 건너뛴다.
     */
    @Transactional
    fun handleRtdn(purchaseToken: String, notificationType: Int) {
        // 테스트용 Seed 토큰은 RTDN 처리 대상이 아니다.
        if (purchaseToken == ReviewerSeedService.REVIEWER_MOCK_PURCHASE_TOKEN) {
            log.info("RTDN 무시: 리뷰어 Seed 모의 토큰")
            return
        }
        val existing = subscriptionRepository.findByPurchaseToken(purchaseToken)
        if (existing == null) {
            log.info("RTDN 수신: 매칭되는 구독 레코드가 없어 건너뜀 (type=$notificationType, purchaseToken=${maskToken(purchaseToken)})")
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
