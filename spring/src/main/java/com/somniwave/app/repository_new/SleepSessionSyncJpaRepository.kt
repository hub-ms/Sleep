package com.somniwave.app.repository_new

import com.somniwave.app.entity_new.SleepSessionSyncEntity
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query

/**
 * 클라이언트가 백업한 수면 리포트([SleepSessionSyncEntity]) 저장소.
 * 서버에 남는 수면 기록은 이 테이블이 유일하다(구 sleep_sessions 테이블은 더 이상 쓰지 않는다).
 */
interface SleepSessionSyncJpaRepository : JpaRepository<SleepSessionSyncEntity, Long> {

    /** (사용자, 클라이언트 세션 ID) 쌍으로 기존 백업을 찾는다. 동기화 upsert 판단에 쓴다. */
    fun findByUserIdAndSessionId(userId: Long, sessionId: String): SleepSessionSyncEntity?

    /** 사용자 백업을 오래된 것부터 페이지 단위로 읽는다(앱의 기록 복원 `GET /sleep/sessions`). */
    fun findByUserIdOrderByIdAsc(userId: Long, pageable: Pageable): Slice<SleepSessionSyncEntity>

    /**
     * 사용자 본인의 세션 하나만 지운다. userId 조건을 함께 걸어 다른 사용자의 기록은 지울 수 없다.
     * @return 실제로 지운 행 수(0이면 없는 세션이거나 남의 세션)
     */
    @Modifying
    @Query("delete from SleepSessionSyncEntity s where s.userId = :userId and s.sessionId = :sessionId")
    fun deleteByUserIdAndSessionId(userId: Long, sessionId: String): Int

    /** 사용자의 모든 세션 백업을 지운다("데이터 초기화", 탈퇴 유예 만료 시). */
    @Modifying
    @Query("delete from SleepSessionSyncEntity s where s.userId = :userId")
    fun deleteAllByUserId(userId: Long): Int
}
