package com.somniwave.app.repository_new

import com.somniwave.app.entity_new.SubscriptionEntity
import com.somniwave.app.entity_new.SubscriptionStatusType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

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

    /**
     * 계정이 이미 영구 삭제됐고, 마지막 변경·만료가 모두 [cutoff] 보다 이른 구독 기록을 지운다.
     * 탈퇴 후에도 전자상거래법에 따라 결제 기록을 보관하다가 보존 기간이 끝나면 파기하는 데 쓴다.
     */
    @Modifying
    @Query(
        "DELETE FROM SubscriptionEntity s " +
            "WHERE s.userId NOT IN (SELECT u.userId FROM UserEntity u) " +
            "AND s.updatedAt < :cutoff " +
            "AND (s.expiryTime IS NULL OR s.expiryTime < :cutoff)"
    )
    fun deleteRecordsOfDeletedUsersBefore(@Param("cutoff") cutoff: LocalDateTime): Int
}
