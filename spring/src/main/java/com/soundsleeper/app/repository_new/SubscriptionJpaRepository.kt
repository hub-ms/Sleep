package com.soundsleeper.app.repository_new

import com.soundsleeper.app.entity_new.SubscriptionEntity
import com.soundsleeper.app.entity_new.SubscriptionStatusType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/** 구독 기록([SubscriptionEntity]) 저장소. */
@Repository
interface SubscriptionJpaRepository : JpaRepository<SubscriptionEntity, Long> {
    /** 구매 토큰으로 구독 기록을 찾는다(RTDN 처리, 중복 검증 방지). */
    fun findByPurchaseToken(purchaseToken: String): SubscriptionEntity?
    /** 사용자의 구독 중 주어진 상태인 것 전부. 만료 시각까지 따져 프리미엄을 판정하는 데 쓴다. */
    fun findByUserIdAndStatusIn(
        userId: Long,
        statuses: List<SubscriptionStatusType>,
    ): List<SubscriptionEntity>
}
