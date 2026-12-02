package com.soundsleeper.app.service_new

import com.soundsleeper.app.dto_new.mapper.toResponse
import com.soundsleeper.app.config.JwtTokenProvider
import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.repository_new.UserJpaRepository
import com.soundsleeper.app.repository_new.AuthInfoJpaRepository
import com.soundsleeper.app.entity_new.AuthInfoEntity
import com.soundsleeper.app.exception.LastAuthMethodException
import com.soundsleeper.app.exception.WithdrawnAccountException
import com.soundsleeper.app.data.remote.dto.response.AuthInfoResponse
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.util.NicknameGenerator
import com.soundsleeper.app.util.AuthScenarioLogger
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * 로그인·계정 연결·토큰·탈퇴를 담당하는 서비스. 소셜 토큰은 SocialVerifier로 검증하고,
 * 로그아웃·탈퇴한 토큰은 Redis 블랙리스트에 남은 수명만큼 올려 다시 쓰지 못하게 한다.
 */
@Service
class AuthService(
    private val redisTemplate: RedisTemplate<String, String>,
    private val userJpaRepository: UserJpaRepository,
    private val authInfoJpaRepository: AuthInfoJpaRepository,
    private val jwtTokenProvider: JwtTokenProvider,
    private val socialVerifierFactory: SocialVerifierFactory,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * 탈퇴한 계정인지 보고, [WithdrawalPolicy] 에 따라 거절하거나 되살린다.
     *
     * - 탈퇴 후 7일 안: 재가입·복구 모두 불가(isRestorable=false, restorableUntil=다시 가입할 수 있는 시각).
     * - 7일~30일: [restore] 가 false 인 1차 호출은 거절해서 앱이 "복구할까요?"를 묻게 하고,
     *   사용자가 동의해 restore=true 로 다시 부르면 되살린다. 묻지 않고 되살리면 탈퇴가 조용히
     *   취소돼 사용자가 자기 계정 상태를 오해한다.
     * - 30일 이후는 스케줄러가 영구 삭제하므로 여기까지 오지 않는다.
     */
    private fun ensureNotWithdrawn(user: UserEntity, restore: Boolean) {
        if (!user.isDeleted) return

        val now = LocalDateTime.now()
        // deletedAt 이 없는 예전 데이터는 deleteAfter(탈퇴+7일)에서 거꾸로 계산한다.
        val deletedAt = user.deletedAt
            ?: user.deleteAfter?.minusDays(WithdrawalPolicy.REJOIN_BLOCK_DAYS)
            ?: now.minusDays(WithdrawalPolicy.REJOIN_BLOCK_DAYS)
        val rejoinAt = WithdrawalPolicy.rejoinAvailableAt(deletedAt)

        if (now.isBefore(rejoinAt)) {
            throw WithdrawnAccountException(restorableUntil = rejoinAt, isRestorable = false)
        }

        if (!restore) {
            throw WithdrawnAccountException(
                restorableUntil = WithdrawalPolicy.restorableUntil(deletedAt),
                isRestorable = true,
            )
        }

        // 소셜 연결(AuthInfoEntity)과 수면 기록은 탈퇴해도 지우지 않으므로 되돌리기만 하면 된다.
        user.isDeleted = false
        user.deletedAt = null
        user.deleteAfter = null
    }

    /**
     * 소셜 토큰으로 로그인한다. 처음 보는 소셜 계정이면 가입시키고(isNewUser=true), 탈퇴 유예 중인
     * 계정이면 [restore]가 true일 때만 되살리고 아니면 WithdrawnAccountException(410)을 던진다.
     */
    @Transactional
    fun socialLogin(
        provider: AuthProvider,
        accessToken: String,
        restore: Boolean = false,
    ): AuthInfoResponse {
        val verifier = socialVerifierFactory.get(provider)
        val socialInfo = verifier.verify(accessToken)
        AuthScenarioLogger.auth02_05()

        // 1. socialId + provider로 기존 소셜 계정 조회
        val existingSocialEntity = authInfoJpaRepository.findByAuthIdAndProvider(
            socialInfo.socialId,
            socialInfo.provider
        )

        // 2. 기존 소셜 계정이 있으면 해당 사용자 정보 업데이트 후 반환
        if (existingSocialEntity != null) {
            val user = existingSocialEntity.user ?: throw IllegalStateException("연결된 유저 엔티티가 없습니다.")

            // 탈퇴한 계정도 AuthInfoEntity 는 남아 있어 이 분기로 그대로 들어온다.
            ensureNotWithdrawn(user, restore)

            user.connectedProviders.add(provider)
            user.lastLoginAt = LocalDateTime.now()
            val updatedUser = userJpaRepository.save(user)

            val userAccessToken = jwtTokenProvider.getAccessToken(updatedUser.userId)
            val userRefreshToken = jwtTokenProvider.getRefreshToken(updatedUser.userId)
            AuthScenarioLogger.auth02_06(updatedUser.userId)

            return existingSocialEntity.toResponse(
                accessToken = userAccessToken,
                refreshToken = userRefreshToken,
                userResponse = updatedUser.toResponse()
            )
        }

        // 3. 해당 소셜 계정은 없지만, 이메일이 겹치는 유저가 있는지 확인 (계정 통합)
        //
        // 예전에는 이메일을 못 받았을 때 "{socialId}@{provider}.user" 를 지어내 그대로 저장했다.
        // 그 값이 계정 화면에 사용자의 이메일인 것처럼 표시되는 문제가 있었다.
        // 이제는 모르면 null 로 둔다. 통합할 이메일이 없으면 통합 조회도 의미가 없으므로 건너뛴다.
        val email = socialInfo.email
        val existingUser = email?.let { userJpaRepository.findByEmail(it) }
            // 이메일이 같은 탈퇴 계정에 소셜을 덧붙이면 탈퇴가 흐지부지 취소된다.
            ?.also { ensureNotWithdrawn(it, restore) }
        // 이메일이 겹치는 기존 유저에 소셜 계정을 덧붙이는 "계정 통합"은 신규 가입이 아니다.
        // 아래에서 user 를 새로 만드는 경우에만 가입으로 본다.
        val isNewUser = existingUser == null

        val user = existingUser ?: run {
            // 4. 완전 신규 사용자 생성
            val baseNickname = socialInfo.nickname.takeIf { it.isNotBlank() }
            val nickname = if (baseNickname != null) {
                "${baseNickname}_${(100..999).random()}"
            } else {
                NicknameGenerator.generate()
            }

            userJpaRepository.save(
                UserEntity(
                    email = email,
                    nickname = nickname,
                )
            )
        }

        user.connectedProviders.add(provider)
        user.lastLoginAt = LocalDateTime.now()
        val finalUser = userJpaRepository.save(user)

        // 5. 사용자에 새 소셜 계정 연결 (다중 계정)
        val newSocialEntity = authInfoJpaRepository.save(
            AuthInfoEntity(
                provider = socialInfo.provider,
                authId = socialInfo.socialId,
                user = finalUser
            )
        )

        val userAccessToken = jwtTokenProvider.getAccessToken(finalUser.userId)
        val userRefreshToken = jwtTokenProvider.getRefreshToken(finalUser.userId)
        val userResponse = finalUser.toResponse()

        return newSocialEntity.toResponse(
            accessToken = userAccessToken,
            refreshToken = userRefreshToken,
            userResponse = userResponse,
            isNewUser = isNewUser
        )
    }

    /** 로그인한 계정에 다른 소셜 로그인 수단을 추가로 연결한다. 그 소셜 계정이 다른 사용자에 묶여 있으면 이 계정으로 옮긴다. */
    @Transactional
    fun connectSocial(userId: Long, provider: AuthProvider, accessToken: String) {
        val verifier = socialVerifierFactory.get(provider)
        val socialInfo = verifier.verify(accessToken)

        val user = userJpaRepository.findById(userId)
            .orElseThrow { IllegalArgumentException("유저 없음") }

        // 어느 경로로 연결되든 connectedProviders에 반영한다. 이게 빠지면 social_info 행 수와
        // 어긋나서 해제 가드가 오판한다(연결이 2개인데 정상 해제가 409로 막히는 등).
        user.connectedProviders.add(socialInfo.provider)
        userJpaRepository.save(user)

        val merged = mergeSocialToNewUser(
            socialInfo.socialId,
            socialInfo.provider,
            userId
        )
        if (merged) {
            log.info("소셜 계정 병합 완료: userId={}, provider={}", userId, provider)
            return
        }

        val existingByUser = authInfoJpaRepository.findByUserIdAndProvider(userId, provider)
        if (existingByUser != null) {
            log.info("이미 연결된 소셜 계정 갱신: userId=$userId, provider=$provider")
            return
        }

        authInfoJpaRepository.save(
            AuthInfoEntity(
                provider = socialInfo.provider,
                authId = socialInfo.socialId,
                user = user
            )
        )
    }

    /**
     * 이미 존재하는 소셜 연결을 [targetUserId] 계정으로 옮긴다.
     * @return 옮겼거나 이미 그 계정에 있으면 true, 옮길 연결이 없으면 false
     */
    @Transactional
    fun mergeSocialToNewUser(
        socialId: String,
        provider: AuthProvider,
        targetUserId: Long
    ): Boolean {
        val existingSocial = authInfoJpaRepository.findByAuthIdAndProvider(socialId, provider)
            ?: return false // 병합할 소셜 정보 없음

        if (existingSocial.user?.userId == targetUserId) {
            log.info("이미 같은 사용자에 연결됨: userId={}, provider={}", targetUserId, provider)
            return true
        }

        log.info("계정 병합: {}에서 {}로 소셜 계정 이동", existingSocial.user?.userId, targetUserId)

        // 1. 기존 연결 완전 삭제
        // Hibernate는 delete()를 즉시 실행하지 않고 flush 시점까지 지연시키며, 같은 트랜잭션
        // 안에서 delete와 insert가 (social_id, provider) 유니크 제약에 걸리는 같은 값을 다룰 때
        // insert가 먼저 flush되면 제약 위반이 발생한다. 아래 insert 전에 delete를 즉시 반영하도록
        // 명시적으로 flush한다.
        authInfoJpaRepository.delete(existingSocial)
        authInfoJpaRepository.flush()

        // 2. 새 연결 생성
        val targetUser = userJpaRepository.findById(targetUserId)
            .orElseThrow { IllegalArgumentException("대상 사용자 없음: $targetUserId") }

        authInfoJpaRepository.save(
            AuthInfoEntity(
                provider = provider,
                authId = socialId,
                user = targetUser
            )
        )

        log.info("계정 병합 완료: socialId={}, provider={}, targetUserId={}", socialId, provider, targetUserId)
        return true
    }

    // 🐛 버그 수정: @Transactional이 빠져 있어 open-in-view=false 환경에서 findById()가 리턴한
    // 엔티티의 Hibernate 세션이 즉시 닫혔다. 아래 user.connectedProviders(LAZY 컬렉션) 접근이
    // 트랜잭션 밖에서 이뤄져 매 호출 LazyInitializationException으로 500이 났다 — 액세스 토큰
    // 만료(5분)마다 클라이언트가 자동으로 부르는 바로 이 엔드포인트가 항상 실패해, 로그인한
    // 사용자도 5분 뒤부터는 보호된 API를 계속 쓰지 못했다.
    @Transactional
    fun refreshToken(refreshToken: String): AuthInfoResponse {
        val isBlacklisted = redisTemplate.hasKey("BLACKLIST:$refreshToken")
        if (isBlacklisted) {
            AuthScenarioLogger.auth06_03()
            throw IllegalArgumentException("블랙리스트된 토큰입니다.")
        }
        if (!jwtTokenProvider.validateToken(refreshToken)) {
            AuthScenarioLogger.auth06_02()
            throw IllegalArgumentException("유효하지 않은 토큰입니다.")
        }
        val userId = jwtTokenProvider.extractUserId(refreshToken)
        val user = userJpaRepository.findById(userId)
            .orElseThrow { IllegalArgumentException("사용자를 찾을 수 없습니다.") }
            .also { ensureNotWithdrawn(it, restore = false) }

        val accessToken = jwtTokenProvider.getAccessToken(user.userId)
        val newRefreshToken = jwtTokenProvider.getRefreshToken(user.userId)
        AuthScenarioLogger.auth05_03(userId)

        return AuthInfoResponse(
            accessToken = accessToken,
            refreshToken = newRefreshToken,
            user = user.toResponse(),
            authId = user.email ?: user.userId.toString(),
            provider = user.connectedProviders.firstOrNull() ?: AuthProvider.GOOGLE
        )
    }

    /** 변경: (Authentication, String?) -> (Long, String?) */
    fun logout(userId: Long, accessToken: String?) {
        AuthScenarioLogger.auth04_05(userId)
        accessToken?.let { token ->
            val expiration = jwtTokenProvider.getRemainingTime(token)
            if (expiration > 0L) {
                redisTemplate.opsForValue()
                    .set("BLACKLIST:$token", "logout", expiration, TimeUnit.MILLISECONDS)
            }
        }
    }

    /** 변경: accessToken: String -> String? */
    @Transactional
    fun withdraw(userId: Long, accessToken: String?) {
        val user = userJpaRepository.findById(userId)
            .orElseThrow { IllegalArgumentException("No existing user") }

        user.isDeleted = true
        val now = LocalDateTime.now()
        user.deletedAt = now
        user.deleteAfter = WithdrawalPolicy.rejoinAvailableAt(now)
        userJpaRepository.save(user)
        AuthScenarioLogger.auth11_04(userId)

        // 탈퇴 후 리프레시 토큰 재발급은 refreshToken() 의 ensureNotWithdrawn 이 막는다.
        accessToken?.let { token ->
            val expiration = jwtTokenProvider.getRemainingTime(token)
            if (expiration > 0L) {
                redisTemplate.opsForValue()
                    .set("BLACKLIST:$token", "withdraw", expiration, TimeUnit.MILLISECONDS)
            }
        }
    }

    /**
     * 이 유저에게 실제로 남아 있는 로그인 수단.
     *
     * 해제 가드(마지막 수단 차단)와 앱 화면의 "연결됨" 표시가 **같은 계산**을 쓰게 하려고
     * 한 곳에 모았다. 예전에는 서버는 social_info 행 수를, 앱은 자기 메모리에 쌓인 집합을
     * 각자 보고 있어서, 정상 해제가 409 로 막히거나 비활성 버튼이 되는 일이 생겼다.
     *
     * 비정규화 값인 user.connectedProviders 는 믿지 않는다. 실제 자격증명 행과 이메일
     * 인증 여부만으로 판단한다.
     */
    fun connectedAuthMethods(user: UserEntity): Set<AuthProvider> =
        authInfoJpaRepository.findAllByUser_UserId(user.userId).map { it.provider }.toSet() +
            (if (user.email != null) setOf(AuthProvider.GOOGLE) else emptySet())
    /** 해제 가드용으로 남은 로그인 수단 개수를 센다. */
    private fun authMethodCount(user: UserEntity): Long =
        connectedAuthMethods(user).size.toLong()

    /** 소셜 로그인 수단 하나를 해제한다. 마지막 남은 수단이면 LastAuthMethodException(409). */
    @Transactional
    fun disconnectSocial(userId: Long, provider: AuthProvider) {
        val user = userJpaRepository.findByIdForUpdate(userId)   // 동시 해제 직렬화
            ?: throw IllegalArgumentException("User not found")

        val target = authInfoJpaRepository.findByUserIdAndProvider(userId, provider)
            ?: throw IllegalArgumentException("연결되지 않은 로그인 수단입니다: $provider")

        // connectedProviders(비정규화 값)가 아니라 실제 자격증명 기준으로 센다.
        if (authMethodCount(user) - 1 < 1) {
            throw LastAuthMethodException()      // 컨트롤러가 409로 변환 → 앱의 차단 모달
        }

        // UserEntity.authInfo가 cascade = ALL 이라 컬렉션에 남아 있으면 flush 때 되살아난다.
        user.authInfo.remove(target)
        authInfoJpaRepository.delete(target)     // 실제 레코드 삭제 (재로그인 시 부활 방지)

        user.connectedProviders.remove(provider)
        userJpaRepository.save(user)
    }
}
