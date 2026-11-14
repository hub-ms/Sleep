package com.soundsleeper.app.repository_new

import com.soundsleeper.app.entity_new.SleepSessionEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant

interface SleepSessionJpaRepository : JpaRepository<SleepSessionEntity, Long> {

    @Query("""
        SELECT s FROM SleepSessionEntity s
        WHERE s.userId = :userId
        AND s.startAt BETWEEN :from AND :to
        ORDER BY s.startAt DESC
    """)
    fun findByUserIdAndRange(
        userId: Long,
        from: Instant,
        to: Instant
    ): List<SleepSessionEntity>

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM SleepSessionEntity s WHERE s.userId = :userId")
    fun deleteByUserId(userId: Long): Int

    /** 레벨/스트릭 계산(ProgressService)이 "트래킹된 밤"을 날짜 단위로 재구성하는 데 쓴다. */
    @Query("SELECT s.startAt FROM SleepSessionEntity s WHERE s.userId = :userId")
    fun findAllStartAtByUserId(userId: Long): List<Instant>
}
