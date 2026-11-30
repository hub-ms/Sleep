package com.soundsleeper.app.entity_new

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

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(name = "product_id", nullable = false)
    var productId: String,

    @Column(name = "purchase_token", nullable = false, unique = true, length = 1024)
    var purchaseToken: String,

    var orderId: String? = null,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: SubscriptionStatusType,

    var startTime: LocalDateTime? = null,
    var expiryTime: LocalDateTime? = null,

    @Column(nullable = false)
    var autoRenewing: Boolean = false,

    var latestNotificationType: Int? = null,

    @Column(nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now(),
)
