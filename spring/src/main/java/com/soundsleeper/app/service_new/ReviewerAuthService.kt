package com.soundsleeper.app.service_new

import com.soundsleeper.app.config.JwtTokenProvider
import com.soundsleeper.app.config.ReviewerProperties
import com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse
import com.soundsleeper.app.dto_new.mapper.toResponse
import com.soundsleeper.app.entity_new.AuthInfoEntity
import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.repository_new.AuthInfoJpaRepository
import com.soundsleeper.app.repository_new.UserJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

/** 심사 계정 로그인이 꺼져 있다(설정 없음). 컨트롤러가 404 로 바꾼다. */
class ReviewerLoginDisabledException : RuntimeException("reviewer login disabled")

/** 이메일 또는 비밀번호가 틀렸다. 컨트롤러가 401 로 바꾼다. */
class ReviewerLoginFailedException : RuntimeException("invalid reviewer credentials")

/**
 * 스토어 심사관 전용 이메일 로그인. 일반 사용자용 이메일 가입·로그인은 없다.
 *
 * 응답 DTO 가 소셜 provider 를 요구하므로, 심사 계정은 고정 authId([REVIEWER_AUTH_ID])의
 * GOOGLE 연결 한 줄로 표현한다. 실제 구글 계정의 sub 는 숫자라 이 값과 겹치지 않는다.
 */
@Service
class ReviewerAuthService(
    private val properties: ReviewerProperties,
    private val userJpaRepository: UserJpaRepository,
    private val authInfoJpaRepository: AuthInfoJpaRepository,
    private val jwtTokenProvider: JwtTokenProvider,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val encoder = BCryptPasswordEncoder()

    @Transactional
    fun login(email: String, password: String): AuthInfoResponse {
        if (!properties.enabled) throw ReviewerLoginDisabledException()
        // 이메일이 달라도 해시 비교를 한 번 해서, 응답 시간으로 이메일 일치 여부가 드러나지 않게 한다.
        val passwordOk = encoder.matches(password, properties.passwordBcrypt)
        if (!properties.isReviewerEmail(email) || !passwordOk) {
            log.warn("[REVIEWER] 심사 계정 로그인 실패")
            throw ReviewerLoginFailedException()
        }

        val authInfo = authInfoJpaRepository.findByAuthIdAndProvider(REVIEWER_AUTH_ID, AuthProvider.GOOGLE)
        val user = authInfo?.user ?: userJpaRepository.findByEmail(properties.email.trim())
            ?: UserEntity(
                email = properties.email.trim(),
                emailVerified = true,
                nickname = REVIEWER_NICKNAME,
            )
        // 심사 중 탈퇴를 눌러 봤더라도 다음 로그인에서는 다시 쓸 수 있어야 한다.
        user.isDeleted = false
        user.deletedAt = null
        user.deleteAfter = null
        if (properties.grantPremium) user.isPremium = true
        user.connectedProviders.add(AuthProvider.GOOGLE)
        user.lastLoginAt = LocalDateTime.now()
        val savedUser = userJpaRepository.save(user)

        val link = authInfo ?: authInfoJpaRepository.save(
            AuthInfoEntity(provider = AuthProvider.GOOGLE, authId = REVIEWER_AUTH_ID, user = savedUser)
        )
        log.info("[REVIEWER] 심사 계정 로그인: userId={}", savedUser.userId)
        return link.toResponse(
            accessToken = jwtTokenProvider.getAccessToken(savedUser.userId),
            refreshToken = jwtTokenProvider.getRefreshToken(savedUser.userId),
            userResponse = savedUser.toResponse(),
        )
    }

    companion object {
        const val REVIEWER_AUTH_ID = "store-reviewer"
        const val REVIEWER_NICKNAME = "심사용 계정"
    }
}
