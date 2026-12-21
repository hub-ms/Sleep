package com.somniwave.app.service_new

import com.somniwave.app.dto_new.mapper.toResponse
import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.repository_new.UserJpaRepository
import com.somniwave.app.data.remote.dto.response.UserResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

/**
 * 사용자 계정 정보 조회·수정 서비스.
 *
 * 로그인/연결 수단 관리는 [AuthService]가, 구독 상태 갱신은 SubscriptionService가 맡고,
 * 여기서는 계정 화면이 보여주거나 바꾸는 값(닉네임, 프리미엄 여부)만 다룬다.
 */
@Service
@Transactional(readOnly = true)
class UserService(
    private val userJpaRepository: UserJpaRepository,
    private val authService: AuthService,
    private val subscriptionService: SubscriptionService,
    private val clock: Clock,
    private val memberNumberAssigner: MemberNumberAssigner,
) {
    companion object {
        /** 닉네임 최소 길이(공백 제거 후). 앱의 account_nickname_rule_guide 문구와 같아야 한다. */
        const val NICKNAME_MIN_LENGTH = 2

        /** 닉네임 최대 길이(공백 제거 후). */
        const val NICKNAME_MAX_LENGTH = 12

        /** 닉네임을 바꾼 뒤 다시 바꿀 수 있을 때까지 기다려야 하는 일수. */
        const val NICKNAME_CHANGE_COOLDOWN_DAYS = 30L
    }

    /**
     * 계정 화면용 사용자 정보(연결된 로그인 수단 포함). 탈퇴 처리된 계정이면 예외.
     * 회원번호 도입 전 가입자는 여기서 처음 회원번호를 받는다(그래서 쓰기 트랜잭션).
     */
    @Transactional
    fun getUserInfo(userId: Long): UserResponse {
        val user = findActiveUser(userId)
        subscriptionService.syncUserPremiumFlag(userId)
        if (memberNumberAssigner.ensure(user)) userJpaRepository.save(user)
        return user.toResponse(authService.connectedAuthMethods(user))
    }

    /**
     * 닉네임을 바꾼다.
     *
     * - 앞뒤 공백을 지운 길이가 [NICKNAME_MIN_LENGTH]~[NICKNAME_MAX_LENGTH]가 아니면 [IllegalArgumentException]
     * - 다른 사용자가 이미 쓰는 닉네임이면 [IllegalStateException](409)
     * - 마지막 변경 후 [NICKNAME_CHANGE_COOLDOWN_DAYS]일이 지나지 않았으면 [IllegalStateException](409)
     *
     * 지금과 같은 닉네임이면 아무것도 바꾸지 않고(쿨다운도 소모하지 않고) 현재 정보를 돌려준다.
     * @return 변경 후 사용자 정보
     */
    @Transactional
    fun updateNickname(userId: Long, rawNickname: String): UserResponse {
        val user = findActiveUser(userId)
        val nickname = rawNickname.trim()
        require(nickname.length in NICKNAME_MIN_LENGTH..NICKNAME_MAX_LENGTH) {
            "닉네임은 ${NICKNAME_MIN_LENGTH}~${NICKNAME_MAX_LENGTH}자여야 해요."
        }
        if (nickname == user.nickname) {
            return user.toResponse(authService.connectedAuthMethods(user))
        }
        val now = LocalDateTime.now(clock)
        user.nicknameUpdatedAt?.let { last ->
            val nextAllowed = last.plusDays(NICKNAME_CHANGE_COOLDOWN_DAYS)
            check(!now.isBefore(nextAllowed)) {
                "닉네임은 ${NICKNAME_CHANGE_COOLDOWN_DAYS}일에 한 번만 바꿀 수 있어요. ${nextAllowed.toLocalDate()} 이후에 다시 시도해 주세요."
            }
        }
        check(!userJpaRepository.existsByNickname(nickname)) { "이미 사용 중인 닉네임이에요." }

        user.nickname = nickname
        user.nicknameUpdatedAt = now
        return userJpaRepository.save(user).toResponse(authService.connectedAuthMethods(user))
    }

    /** 존재하고 탈퇴 처리되지 않은 사용자를 찾는다. 없으면 [IllegalArgumentException], 탈퇴했으면 [IllegalStateException]. */
    private fun findActiveUser(userId: Long): UserEntity {
        val user = userJpaRepository.findById(userId)
            .orElseThrow { IllegalArgumentException("유저를 찾을 수 없습니다: $userId") }
        check(!user.isDeleted) { "탈퇴 처리된 계정입니다." }
        return user
    }
}