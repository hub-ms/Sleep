package com.somniwave.app.entity_new

import jakarta.persistence.*
import java.time.LocalDateTime

/** Play 구독 상태를 단순화한 값. ACTIVE·CANCELED(만료 전)·IN_GRACE_PERIOD는 프리미엄으로 본다. */
enum class SubscriptionStatusType { ACTIVE, CANCELED, IN_GRACE_PERIOD, ON_HOLD, PAUSED, EXPIRED }

@Entity
@Table(
    name = "subscriptions",
    indexes = [
        Index(name = "subscription_user_id_idx", columnList = "user_id"),
        Index(name = "subscription_purchase_token_idx", columnList = "purchase_token", unique = true),
    ]
)
/** 구매 토큰 하나에 대응하는 구독 기록(`subscriptions`). RTDN과 검증 API가 상태를 갱신한다. */
class SubscriptionEntity(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,

    /** 탈퇴한 계정의 구독을 같은 Play 계정으로 새로 가입한 계정이 복원하면 옮겨진다(SubscriptionService). */
    @Column(name = "user_id", nullable = false)
    var userId: Long,

    @Column(name = "product_id", nullable = false)
    var productId: String,

    @Column(name = "purchase_token", nullable = false, unique = true, length = 1024)
    var purchaseToken: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: SubscriptionStatusType,

    var expiryTime: LocalDateTime? = null,

    @Column(nullable = false)
    var autoRenewing: Boolean = false,

    /** 결제한 오퍼 ID(Play offerDetails.offerId). 기본 요금제로 결제했으면 null. */
    @Column(name = "offer_id", length = 64)
    var offerId: String? = null,

    /** 얼리버드 창이 끝난 뒤 얼리버드 오퍼로 결제된 건. 권한은 주되 기록만 남긴다(수동 확인용). */
    @Column(name = "early_bird_violation", nullable = false)
    var earlyBirdViolation: Boolean = false,

    @Column(nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),
)
