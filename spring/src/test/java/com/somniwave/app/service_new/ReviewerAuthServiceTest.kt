package com.somniwave.app.service_new

import com.somniwave.app.config.JwtProperties
import com.somniwave.app.config.JwtTokenProvider
import com.somniwave.app.config.ReviewerProperties
import com.somniwave.app.entity_new.AuthInfoEntity
import com.somniwave.app.entity_new.SubscriptionEntity
import com.somniwave.app.entity_new.SubscriptionStatusType
import com.somniwave.app.entity_new.UserEntity
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.exception.ReviewerLoginException
import com.somniwave.app.repository_new.AuthInfoJpaRepository
import com.somniwave.app.repository_new.SubscriptionJpaRepository
import com.somniwave.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.ArgumentCaptor
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.data.redis.core.ValueOperations
import java.time.LocalDateTime

class ReviewerAuthServiceTest {

    private val email = "reviewer@somniwave-official.com"
    private val enabledProps = ReviewerProperties(loginEnabled = true, allowedEmail = email, apiKey = "key")

    @Suppress("UNCHECKED_CAST")
    private val redisTemplate = mock(RedisTemplate::class.java) as RedisTemplate<String, String>
    @Suppress("UNCHECKED_CAST")
    private val valueOps = mock(ValueOperations::class.java) as ValueOperations<String, String>
    private val firebase = mock(FirebasePasswordVerifier::class.java)
    private val userRepo = mock(UserJpaRepository::class.java)
    private val authInfoRepo = mock(AuthInfoJpaRepository::class.java)
    private val subscriptionRepo = mock(SubscriptionJpaRepository::class.java)
    private val authService = mock(AuthService::class.java)
    private val jwt = JwtTokenProvider(
        JwtProperties(secretKey = "test-secret-key-that-is-long-enough-for-hs256-signing!!", accessTokenExpiry = 60_000L, refreshTokenExpiry = 120_000L)
    )

    @BeforeEach
    fun setUp() {
        `when`(redisTemplate.opsForValue()).thenReturn(valueOps)
        `when`(userRepo.save(any(UserEntity::class.java))).thenAnswer { it.arguments[0] }
        `when`(authInfoRepo.save(any(AuthInfoEntity::class.java))).thenAnswer { it.arguments[0] }
        `when`(userRepo.existsByMemberNumber(anyString())).thenReturn(false)
        `when`(authService.generateUniqueNickname()).thenReturn("고요한달빛1234")
    }

    private fun service(props: ReviewerProperties = enabledProps) = ReviewerAuthService(
        reviewerProperties = props,
        firebasePasswordVerifier = firebase,
        redisTemplate = redisTemplate,
        userJpaRepository = userRepo,
        authInfoJpaRepository = authInfoRepo,
        subscriptionJpaRepository = subscriptionRepo,
        jwtTokenProvider = jwt,
        memberNumberAssigner = MemberNumberAssigner(userRepo),
        authService = authService,
    ).apply { failureDelayMillis = 0 }

    @Test
    fun `플래그가 꺼져 있으면 기능이 없는 것처럼 거절하고 Firebase 를 부르지 않는다`() {
        assertThrows(ReviewerLoginException.Disabled::class.java) {
            service(enabledProps.copy(loginEnabled = false)).login(email, "pw", "1.1.1.1")
        }
        verify(firebase, never()).verify(anyString(), anyString())
    }

    @Test
    fun `허용되지 않은 이메일은 Firebase 를 부르지 않고 실패로 센다`() {
        assertThrows(ReviewerLoginException.Failed::class.java) {
            service().login("someone@else.com", "pw", "1.1.1.1")
        }
        verify(firebase, never()).verify(anyString(), anyString())
        verify(valueOps).increment("${ReviewerAuthService.FAIL_KEY_PREFIX}1.1.1.1")
    }

    @Test
    fun `Firebase 가 거절하면 401 로 실패한다`() {
        `when`(firebase.verify(email, "wrong")).thenThrow(ReviewerLoginException.Failed())

        assertThrows(ReviewerLoginException.Failed::class.java) { service().login(email, "wrong", "1.1.1.1") }
    }

    @Test
    fun `실패가 한도에 이르면 시도 자체를 막는다`() {
        `when`(valueOps.get("${ReviewerAuthService.FAIL_KEY_PREFIX}1.1.1.1")).thenReturn(ReviewerAuthService.MAX_FAILURES.toString())

        assertThrows(ReviewerLoginException.RateLimited::class.java) { service().login(email, "pw", "1.1.1.1") }
        verify(firebase, never()).verify(anyString(), anyString())
    }

    @Test
    fun `처음 로그인하면 프리미엄 심사 계정을 만들고 심사 토큰을 돌려준다`() {
        `when`(firebase.verify(email, "pw")).thenReturn(FirebaseAccount(localId = "uid1", email = email))

        val response = service().login(email, "pw", "1.1.1.1")

        assertTrue(response.user.isPremium)
        assertEquals(email, response.user.email)
        assertEquals(AuthProvider.GOOGLE, response.provider)
        assertEquals("reviewer:uid1", response.authId)
        assertFalse(response.isNewUser)
        assertTrue(jwt.isReviewer(response.accessToken))
        assertTrue(jwt.isReviewer(response.refreshToken))
        val savedSubscription = ArgumentCaptor.forClass(SubscriptionEntity::class.java)
        verify(subscriptionRepo).save(savedSubscription.capture())
        assertEquals(response.user.userId, savedSubscription.value.userId)
        assertEquals("somniwave_premium", savedSubscription.value.productId)
        assertEquals("manual-grant-store-reviewer", savedSubscription.value.purchaseToken)
        assertEquals(SubscriptionStatusType.ACTIVE, savedSubscription.value.status)
        assertEquals(LocalDateTime.of(2027, 3, 31, 23, 59, 59), savedSubscription.value.expiryTime)
        verify(redisTemplate).delete("${ReviewerAuthService.FAIL_KEY_PREFIX}1.1.1.1")
    }

    @Test
    fun `탈퇴한 심사 계정은 다음 로그인 때 되살린다`() {
        val withdrawn = UserEntity(userId = 7L, email = email, nickname = "n", memberNumber = "12345678").apply {
            isDeleted = true
            deletedAt = LocalDateTime.now()
            deleteAfter = LocalDateTime.now().plusDays(7)
        }
        `when`(firebase.verify(email, "pw")).thenReturn(FirebaseAccount(localId = "uid1", email = email))
        `when`(authInfoRepo.findByAuthIdAndProvider("reviewer:uid1", AuthProvider.GOOGLE))
            .thenReturn(AuthInfoEntity(provider = AuthProvider.GOOGLE, authId = "reviewer:uid1", user = withdrawn))

        service().login(email, "pw", "1.1.1.1")

        assertFalse(withdrawn.isDeleted)
        assertNull(withdrawn.deletedAt)
        assertNull(withdrawn.deleteAfter)
        assertTrue(withdrawn.isPremium)
    }
}
