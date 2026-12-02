package com.soundsleeper.app.service_new

import com.soundsleeper.app.config.JwtTokenProvider
import com.soundsleeper.app.dto_new.SocialLoginInfo
import com.soundsleeper.app.entity_new.AuthInfoEntity
import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.exception.WithdrawnAccountException
import com.soundsleeper.app.repository_new.AuthInfoJpaRepository
import com.soundsleeper.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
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

    private lateinit var authService: AuthService

    @BeforeEach
    fun setUp() {
        authService = AuthService(
            redisTemplate = redisTemplate,
            userJpaRepository = userJpaRepository,
            authInfoJpaRepository = authInfoJpaRepository,
            jwtTokenProvider = jwtTokenProvider,
            socialVerifierFactory = socialVerifierFactory,
        )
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

    /** 탈퇴한 [daysAgo]일 전 사용자가 구글로 로그인하는 상황을 준비한다. */
    private fun givenWithdrawnUser(daysAgo: Long): UserEntity {
        val provider = AuthProvider.GOOGLE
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
        assertEquals(true, user.isDeleted)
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
}
