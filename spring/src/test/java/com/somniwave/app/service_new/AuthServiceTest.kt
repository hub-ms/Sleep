package com.somniwave.app.service_new

import com.somniwave.app.config.JwtTokenProvider
import com.somniwave.app.config.ReviewerProperties
import com.somniwave.app.dto_new.SocialLoginInfo
import com.somniwave.app.entity_new.AuthInfoEntity
import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.exception.WithdrawnAccountException
import com.somniwave.app.repository_new.AuthInfoJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import com.somniwave.app.repository_new.SleepSessionSyncJpaRepository
import com.somniwave.app.exception.WithdrawnStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.data.redis.core.RedisTemplate
import java.time.LocalDateTime

class AuthServiceTest {

    @Suppress("UNCHECKED_CAST")
    private val redisTemplate = mock(RedisTemplate::class.java) as RedisTemplate<String, String>
    private val userJpaRepository = mock(UserJpaRepository::class.java)
    private val authInfoJpaRepository = mock(AuthInfoJpaRepository::class.java)
    private val jwtTokenProvider = mock(JwtTokenProvider::class.java)
    private val socialVerifierFactory = mock(SocialVerifierFactory::class.java)
    private val socialVerifier = mock(SocialVerifier::class.java)
    private val sleepSessionSyncRepository = mock(SleepSessionSyncJpaRepository::class.java)

    private lateinit var authService: AuthService

    @BeforeEach
    fun setUp() {
        authService = AuthService(
            redisTemplate = redisTemplate,
            userJpaRepository = userJpaRepository,
            authInfoJpaRepository = authInfoJpaRepository,
            jwtTokenProvider = jwtTokenProvider,
            socialVerifierFactory = socialVerifierFactory,
            memberNumberAssigner = MemberNumberAssigner(userJpaRepository),
            sleepSessionSyncRepository = sleepSessionSyncRepository,
            reviewerProperties = ReviewerProperties(),
            earlyBirdService = EarlyBirdService(
                mock(com.somniwave.app.repository_new.EarlyBirdDeviceJpaRepository::class.java),
                userJpaRepository,
                mock(com.somniwave.app.repository_new.SubscriptionJpaRepository::class.java),
                com.somniwave.app.config.PricingProperties(),
            ),
        )
    }

    @Test
    fun `가입 닉네임 내부값은 생성기로 만들고 이미 쓰이면 다시 만든다`() {
        `when`(userJpaRepository.existsByNickname(org.mockito.Mockito.anyString())).thenReturn(true, false)

        assertTrue(GENERATED.matches(authService.generateUniqueNickname()))
    }

    @Test
    fun `신규 가입은 소셜 프로필 닉네임 대신 생성한 내부 닉네임과 회원번호를 저장한다`() {
        val provider = AuthProvider.KAKAO
        `when`(socialVerifierFactory.get(provider)).thenReturn(socialVerifier)
        `when`(socialVerifier.verify("tok")).thenReturn(
            SocialLoginInfo(socialId = "k-1", email = null, nickname = "카카오프로필", provider = provider)
        )
        `when`(authInfoJpaRepository.findByAuthIdAndProvider("k-1", provider)).thenReturn(null)
        val saved = mutableListOf<UserEntity>()
        `when`(userJpaRepository.save(org.mockito.Mockito.any(UserEntity::class.java))).thenAnswer { inv ->
            (inv.arguments[0] as UserEntity).also { saved += it }
        }
        `when`(authInfoJpaRepository.save(org.mockito.Mockito.any(AuthInfoEntity::class.java))).thenAnswer { it.arguments[0] }
        `when`(jwtTokenProvider.getAccessToken(0L)).thenReturn("access")
        `when`(jwtTokenProvider.getRefreshToken(0L)).thenReturn("refresh")

        authService.socialLogin(provider, "tok", restore = false)

        val user = saved.last()
        assertTrue(GENERATED.matches(user.nickname), user.nickname)
        assertTrue(com.somniwave.app.util.MemberNumberGenerator.isValid(user.memberNumber!!))
    }

    @Test
    fun testWithdrawnUserThrowsExceptionWhenRestoreIsFalse() {
        val provider = AuthProvider.GOOGLE
        val socialToken = "google-token-123"
        val existingUser = UserEntity(
            userId = 10L,
            nickname = "withdrawnUser",
            isDeleted = true,
            deletedAt = LocalDateTime.now().minusDays(10),
        )
        val authInfo = AuthInfoEntity(
            id = 100L,
            provider = provider,
            authId = "sub-123",
            user = existingUser,
        )

        `when`(socialVerifierFactory.get(provider)).thenReturn(socialVerifier)
        `when`(socialVerifier.verify(socialToken)).thenReturn(
            SocialLoginInfo(
                socialId = "sub-123",
                email = "user@example.com",
                nickname = "GoogleUser",
                provider = provider,
            )
        )
        `when`(authInfoJpaRepository.findByAuthIdAndProvider("sub-123", provider))
            .thenReturn(authInfo)

        assertThrows(WithdrawnAccountException::class.java) {
            authService.socialLogin(provider, socialToken, restore = false)
        }
    }

    @Test
    fun testNewUserSocialLoginCreatesUserAndTokens() {
        val provider = AuthProvider.KAKAO
        val socialToken = "kakao-token-456"

        `when`(socialVerifierFactory.get(provider)).thenReturn(socialVerifier)
        `when`(socialVerifier.verify(socialToken)).thenReturn(
            SocialLoginInfo(
                socialId = "kakao-123",
                email = "kakao@example.com",
                nickname = "KakaoUser",
                provider = provider,
            )
        )
        `when`(authInfoJpaRepository.findByAuthIdAndProvider("kakao-123", provider))
            .thenReturn(null)

        val newUser = UserEntity(
            userId = 20L,
            nickname = "KakaoUser",
            email = "kakao@example.com",
        )
        `when`(userJpaRepository.save(org.mockito.Mockito.any())).thenReturn(newUser)
        val savedAuthInfo = AuthInfoEntity(
            id = 200L,
            provider = provider,
            authId = "kakao-123",
            user = newUser,
        )
        `when`(authInfoJpaRepository.save(org.mockito.Mockito.any())).thenReturn(savedAuthInfo)
        `when`(jwtTokenProvider.getAccessToken(20L)).thenReturn("access-token")
        `when`(jwtTokenProvider.getRefreshToken(20L)).thenReturn("refresh-token")

        val response = authService.socialLogin(provider, socialToken, restore = false)

        assertNotNull(response)
        assertEquals("access-token", response.accessToken)
        assertEquals("refresh-token", response.refreshToken)
    }

    /** 탈퇴한 [daysAgo]일 전 사용자가 [provider]로 로그인하는 상황을 준비한다. */
    private fun givenWithdrawnUser(daysAgo: Long, provider: AuthProvider = AuthProvider.GOOGLE): UserEntity {
        val user = UserEntity(
            userId = 30L,
            nickname = "withdrawn",
            isDeleted = true,
            deletedAt = LocalDateTime.now().minusDays(daysAgo),
            deleteAfter = LocalDateTime.now().minusDays(daysAgo).plusDays(WithdrawalPolicy.REJOIN_BLOCK_DAYS),
        )
        val authInfo = AuthInfoEntity(id = 300L, provider = provider, authId = "sub-w", user = user)
        `when`(socialVerifierFactory.get(provider)).thenReturn(socialVerifier)
        `when`(socialVerifier.verify("tok")).thenReturn(
            SocialLoginInfo(socialId = "sub-w", email = null, nickname = "W", provider = provider)
        )
        `when`(authInfoJpaRepository.findByAuthIdAndProvider("sub-w", provider)).thenReturn(authInfo)
        return user
    }

    @Test
    fun `탈퇴 후 7일 안에는 restore 를 보내도 복구되지 않고 재가입 불가로 거절한다`() {
        val user = givenWithdrawnUser(daysAgo = 3)
        val e = assertThrows(WithdrawnAccountException::class.java) {
            authService.socialLogin(AuthProvider.GOOGLE, "tok", restore = true)
        }
        assertEquals(false, e.isRestorable)
        assertEquals(WithdrawnStatus.BLOCKED, e.status)
        assertEquals(true, user.isDeleted)
    }

    @Test
    fun `카카오도 같은 정책 - 3일 BLOCKED, 15일 RESTORABLE, 31일 EXPIRED`() {
        val cases = listOf(3L to WithdrawnStatus.BLOCKED, 15L to WithdrawnStatus.RESTORABLE, 31L to WithdrawnStatus.EXPIRED)
        cases.forEach { (days, expected) ->
            givenWithdrawnUser(daysAgo = days, provider = AuthProvider.KAKAO)
            val e = assertThrows(WithdrawnAccountException::class.java) {
                authService.socialLogin(AuthProvider.KAKAO, "tok", restore = false)
            }
            assertEquals(expected, e.status, "탈퇴 ${days}일")
        }
    }

    @Test
    fun `30일이 지났으면 복구를 보내도 되살리지 않고 EXPIRED 로 새 계정 시작을 묻는다`() {
        val user = givenWithdrawnUser(daysAgo = 31)
        val e = assertThrows(WithdrawnAccountException::class.java) {
            authService.socialLogin(AuthProvider.GOOGLE, "tok", restore = true)
        }
        assertEquals(WithdrawnStatus.EXPIRED, e.status)
        assertEquals(true, user.isDeleted)
    }

    @Test
    fun `30일이 지나 새로 시작하기를 고르면 옛 계정을 지우고 신규 가입으로 로그인시킨다`() {
        val old = givenWithdrawnUser(daysAgo = 31)
        val fresh = UserEntity(userId = 40L, nickname = "fresh")
        `when`(userJpaRepository.save(org.mockito.Mockito.any())).thenReturn(fresh)
        `when`(authInfoJpaRepository.save(org.mockito.Mockito.any())).thenReturn(
            AuthInfoEntity(id = 400L, provider = AuthProvider.GOOGLE, authId = "sub-w", user = fresh)
        )
        `when`(jwtTokenProvider.getAccessToken(40L)).thenReturn("a")
        `when`(jwtTokenProvider.getRefreshToken(40L)).thenReturn("r")

        val response = authService.socialLogin(AuthProvider.GOOGLE, "tok", startNew = true)

        org.mockito.Mockito.verify(sleepSessionSyncRepository).deleteAllByUserId(30L)
        org.mockito.Mockito.verify(userJpaRepository).delete(old)
        assertEquals(true, response.isNewUser)
        assertEquals("a", response.accessToken)
    }

    @Test
    fun `30일이 안 됐으면 새로 시작하기를 보내도 무시하고 원래 상태로 거절한다`() {
        givenWithdrawnUser(daysAgo = 3)
        val blocked = assertThrows(WithdrawnAccountException::class.java) {
            authService.socialLogin(AuthProvider.GOOGLE, "tok", startNew = true)
        }
        assertEquals(WithdrawnStatus.BLOCKED, blocked.status)
        org.mockito.Mockito.verify(userJpaRepository, org.mockito.Mockito.never()).delete(org.mockito.Mockito.any())
    }

    @Test
    fun `다른 소셜 계정이라도 이메일이 같은 탈퇴 계정이면 같은 정책으로 거절한다`() {
        val provider = AuthProvider.GOOGLE
        val withdrawn = UserEntity(
            userId = 31L, nickname = "w2", email = "w@example.com", isDeleted = true,
            deletedAt = LocalDateTime.now().minusDays(2),
        )
        `when`(socialVerifierFactory.get(provider)).thenReturn(socialVerifier)
        `when`(socialVerifier.verify("tok2")).thenReturn(
            SocialLoginInfo(socialId = "sub-other", email = "w@example.com", nickname = "W", provider = provider)
        )
        `when`(userJpaRepository.findByEmail("w@example.com")).thenReturn(withdrawn)

        val e = assertThrows(WithdrawnAccountException::class.java) {
            authService.socialLogin(provider, "tok2")
        }
        assertEquals(WithdrawnStatus.BLOCKED, e.status)
    }

    @Test
    fun `탈퇴 후 7일이 지나면 먼저 복구 여부를 묻는다`() {
        givenWithdrawnUser(daysAgo = 10)
        val e = assertThrows(WithdrawnAccountException::class.java) {
            authService.socialLogin(AuthProvider.GOOGLE, "tok", restore = false)
        }
        assertEquals(true, e.isRestorable)
    }

    @Test
    fun `탈퇴 후 7일이 지나고 복구에 동의하면 계정을 되살려 로그인시킨다`() {
        val user = givenWithdrawnUser(daysAgo = 20)
        `when`(userJpaRepository.save(user)).thenReturn(user)
        `when`(jwtTokenProvider.getAccessToken(30L)).thenReturn("a")
        `when`(jwtTokenProvider.getRefreshToken(30L)).thenReturn("r")

        val response = authService.socialLogin(AuthProvider.GOOGLE, "tok", restore = true)

        assertEquals("a", response.accessToken)
        assertEquals(false, user.isDeleted)
        assertEquals(null, user.deletedAt)
    }

    @Test
    fun `이메일이 있는 카카오 전용 계정에 구글이 연결된 것으로 나오지 않는다`() {
        val user = UserEntity(userId = 41L, email = "k@kakao.com", nickname = "n")
        `when`(authInfoJpaRepository.findAllByUser_UserId(41L))
            .thenReturn(listOf(AuthInfoEntity(provider = AuthProvider.KAKAO, authId = "k-41", user = user)))

        assertEquals(setOf(AuthProvider.KAKAO), authService.connectedAuthMethods(user))
    }

    @Test
    fun `구글 행을 지운 뒤에는 연결 목록에서 구글이 빠진다`() {
        val user = UserEntity(userId = 42L, email = "g@gmail.com", nickname = "n")
        val kakao = AuthInfoEntity(provider = AuthProvider.KAKAO, authId = "k-42", user = user)
        `when`(authInfoJpaRepository.findAllByUser_UserId(42L)).thenReturn(listOf(kakao))

        assertEquals(setOf(AuthProvider.KAKAO), authService.connectedAuthMethods(user))
    }

    private companion object {
        /** NicknameGenerator 형식: 한글 단어 둘 + 32자 문자셋 4자리. */
        val GENERATED = Regex("^[가-힣]{2,8}[0-9A-HJKMNP-TV-Z]{4}$")
    }
}
