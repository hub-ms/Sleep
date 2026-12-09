package com.somniwave.app.repository_new

import com.somniwave.app.entity_new.SubscriptionEntity
import com.somniwave.app.entity_new.SubscriptionStatusType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/** 구독 기록([SubscriptionEntity]) 저장소. */
@Repository
interface SubscriptionJpaRepository : JpaRepository<SubscriptionEntity, Long> {
    /** 구매 토큰으로 구독 기록을 찾는다(RTDN 처리, 중복 검증 방지). */
    fun findByPurchaseToken(purchaseToken: String): SubscriptionEntity?
    /** 이 사용자가 한 번이라도 구독(검증된 구매)한 적이 있는지. 얼리버드는 첫 구독에만 준다. */
    fun existsByUserId(userId: Long): Boolean
    /** 사용자의 구독 중 주어진 상태인 것 전부. 만료 시각까지 따져 프리미엄을 판정하는 데 쓴다. */
    fun findByUserIdAndStatusIn(
        userId: Long,
        statuses: List<SubscriptionStatusType>,
    ): List<SubscriptionEntity>
}
