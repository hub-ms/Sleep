package com.somniwave.app.repository_new

import com.somniwave.app.entity_new.UserEntity
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

/** 사용자 계정([UserEntity]) 저장소. */
@Repository
interface UserJpaRepository : JpaRepository<UserEntity, Long> {
    /** 이메일로 사용자를 찾는다(소셜 로그인 시 같은 이메일의 기존 계정 연결 판단). */
    fun findByEmail(email: String): UserEntity?

    /** 닉네임 중복 여부. 닉네임 변경 시 검사한다. */
    fun existsByNickname(nickName: String): Boolean

    /** 회원번호 중복 여부. 회원번호를 발급할 때 검사한다. */
    fun existsByMemberNumber(memberNumber: String): Boolean

    /**
     * 로그인 수단 해제 시 유저 행을 잠근다.
     * 수단이 2개 남은 상태에서 서로 다른 provider 해제 요청이 동시에 들어오면 둘 다 "남은 수단 2개"를
     * 읽고 통과해 계정이 로그인 수단 0개로 잠기므로, 검사와 삭제를 이 락으로 직렬화한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserEntity u where u.userId = :userId")
    fun findByIdForUpdate(@Param("userId") userId: Long): UserEntity?

    /** [time] 이전에 탈퇴한([UserEntity.deletedAt]) 사용자 목록. 영구 삭제 스케줄러가 쓴다. */
    fun findAllByIsDeletedTrueAndDeletedAtBefore(
        time: LocalDateTime
    ): List<UserEntity>
}