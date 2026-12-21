package com.somniwave.app.service_new

import com.somniwave.app.config.JwtTokenProvider
import com.somniwave.app.config.ReviewerProperties
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.dto_new.mapper.toResponse
import com.somniwave.app.entity_new.AuthInfoEntity
import com.somniwave.app.entity_new.SubscriptionEntity
import com.somniwave.app.entity_new.SubscriptionStatusType
import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.exception.ReviewerLoginException
import com.somniwave.app.repository_new.AuthInfoJpaRepository
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * 스토어 심사관 전용 로그인(`POST /auth/reviewer`).
 *
 * 12-02 에 없앤 예전 방식(서버 env 의 bcrypt 비밀번호)과 달리 다음 안전장치를 둔다.
 * - [ReviewerProperties.isEnabled] 가 false 면 기능이 없는 것처럼 404. 심사 제출 직전에만 켠다.
 * - 이메일은 [ReviewerProperties.allowedEmail] 하나만, 비밀번호는 Firebase Authentication 이 확인한다.
 *   Firebase 에서 계정을 사용 중지하면 로그인할 수 없다.
 * - IP 별로 10분에 실패 [MAX_FAILURES] 회를 넘으면 429, 실패마다 1초 지연.
 * - 발급한 토큰에는 reviewer 클레임이 붙어 허용 목록 기반 쓰기 권한([com.somniwave.app.config.ReviewerReadOnlyFilter])을 적용한다.
 *
 * 심사관이 회원탈퇴를 확인해도 다음 심사관 로그인 때 계정을 되살린다(7일 재가입 제한을 적용하지 않는다).
 */
@Service
class ReviewerAuthService(
    private val reviewerProperties: ReviewerProperties,
    private val firebasePasswordVerifier: FirebasePasswordVerifier,
    private val redisTemplate: RedisTemplate<String, String>,
    private val userJpaRepository: UserJpaRepository,
    private val authInfoJpaRepository: AuthInfoJpaRepository,
    private val subscriptionJpaRepository: SubscriptionJpaRepository,
    private val jwtTokenProvider: JwtTokenProvider,
    private val memberNumberAssigner: MemberNumberAssigner,
    private val authService: AuthService,
    private val sleepService: SleepService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** 실패 응답 전 지연(ms). 테스트에서만 0으로 바꾼다. */
    internal var failureDelayMillis: Long = 1_000L

    @Transactional
    fun login(email: String, password: String, clientIp: String): AuthInfoResponse {
        if (!reviewerProperties.isEnabled()) throw ReviewerLoginException.Disabled()

        val failKey = FAIL_KEY_PREFIX + clientIp
        val failures = redisTemplate.opsForValue().get(failKey)?.toIntOrNull() ?: 0
        if (failures >= MAX_FAILURES) {
            log.warn("[REVIEWER] 실패 횟수 초과로 거절")
            throw ReviewerLoginException.RateLimited()
        }

        val account = try {
            if (!reviewerProperties.isAllowedEmail(email)) {
                log.warn(
                    "[REVIEWER] 이메일 불일치: input='{}', allowed='{}'",
                    email,
                    reviewerProperties.allowedEmail.trim()
                )
                throw ReviewerLoginException.Failed()
            }
            firebasePasswordVerifier.verify(email.trim(), password).also {
                if (!reviewerProperties.isAllowedEmail(it.email)) {
                    log.warn("[REVIEWER] Firebase 응답 이메일 불일치: verified='{}'", it.email)
                    throw ReviewerLoginException.Failed()
                }
            }
        } catch (e: ReviewerLoginException.Failed) {
            redisTemplate.opsForValue().increment(failKey)
            redisTemplate.expire(failKey, FAIL_WINDOW_MINUTES, TimeUnit.MINUTES)
            if (failureDelayMillis > 0) Thread.sleep(failureDelayMillis)
            log.warn("[REVIEWER] 로그인 실패")
            throw e
        }
        redisTemplate.delete(failKey)

        val authId = AUTH_ID_PREFIX + account.localId
        val authInfo = authInfoJpaRepository.findByAuthIdAndProvider(authId, AuthProvider.GOOGLE)
        val user = authInfo?.user
            ?: userJpaRepository.findByEmail(account.email)
            ?: userJpaRepository.save(UserEntity(email = account.email, nickname = authService.generateUniqueNickname()))

        // 심사관이 탈퇴를 확인했어도 되살린다.
        if (user.isDeleted) {
            user.isDeleted = false
            user.deletedAt = null
            user.deleteAfter = null
            log.info("[REVIEWER] 탈퇴 상태의 심사 계정을 복구: userId={}", user.userId)
        }
        memberNumberAssigner.ensure(user)
        user.isPremium = true
        user.connectedProviders.add(AuthProvider.GOOGLE)
        user.lastLoginAt = LocalDateTime.now()
        val savedUser = userJpaRepository.save(user)
        // 매 심사 로그인마다 본인 계정의 이전 수면 데이터만 비워 깨끗한 검토 상태로 시작한다.
        // 앱에 준비된 예시 리포트가 있으면 빈 세션 상태에서 예시 리포트 경로를 사용한다.
        // 다른 사용자 데이터나 구독 권한은 건드리지 않는다.
        sleepService.deleteAllForUser(savedUser.userId)
        ensureReviewerSubscription(savedUser.userId)

        val savedAuthInfo = authInfo
            ?: authInfoJpaRepository.save(AuthInfoEntity(provider = AuthProvider.GOOGLE, authId = authId, user = savedUser))

        log.info("[REVIEWER] 로그인 성공: userId={}", savedUser.userId)
        return savedAuthInfo.toResponse(
            accessToken = jwtTokenProvider.getAccessToken(savedUser.userId, reviewer = true),
            refreshToken = jwtTokenProvider.getRefreshToken(savedUser.userId, reviewer = true),
            userResponse = savedUser.toResponse(),
            // 가입 직후 페이월로 보내지 않는다.
            isNewUser = false,
        )
    }

    /**
     * Premium flags are recalculated from active subscription rows, so persist the review grant as
     * an expiring entitlement as well as setting users.isPremium above.
     */
    private fun ensureReviewerSubscription(userId: Long) {
        val subscription = subscriptionJpaRepository.findByPurchaseToken(REVIEWER_PURCHASE_TOKEN)
            ?: SubscriptionEntity(
                userId = userId,
                productId = REVIEWER_PRODUCT_ID,
                purchaseToken = REVIEWER_PURCHASE_TOKEN,
                status = SubscriptionStatusType.ACTIVE,
            )
        subscription.apply {
            this.userId = userId
            productId = REVIEWER_PRODUCT_ID
            status = SubscriptionStatusType.ACTIVE
            expiryTime = REVIEWER_PREMIUM_EXPIRY
            autoRenewing = false
            updatedAt = LocalDateTime.now()
        }
        subscriptionJpaRepository.save(subscription)
    }

    companion object {
        /** 심사 계정의 social_info.social_id 접두사. 일반 구글 계정의 sub 와 겹치지 않는다. */
        const val AUTH_ID_PREFIX = "reviewer:"
        private const val REVIEWER_PRODUCT_ID = "somniwave_premium"
        private const val REVIEWER_PURCHASE_TOKEN = "manual-grant-store-reviewer"
        private val REVIEWER_PREMIUM_EXPIRY = LocalDateTime.of(2027, 3, 31, 23, 59, 59)
        internal const val FAIL_KEY_PREFIX = "REVIEWER_LOGIN_FAIL:"
        internal const val MAX_FAILURES = 5
        internal const val FAIL_WINDOW_MINUTES = 10L
    }
}
