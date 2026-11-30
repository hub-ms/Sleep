package com.soundsleeper.app.service_new

import com.soundsleeper.app.config.JwtTokenProvider
import com.soundsleeper.app.config.ReviewerProperties
import com.soundsleeper.app.entity_new.AuthInfoEntity
import com.soundsleeper.app.entity_new.UserEntity
import com.soundsleeper.app.enum_.AuthProvider
import com.soundsleeper.app.repository_new.AuthInfoJpaRepository
import com.soundsleeper.app.repository_new.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder

class ReviewerAuthServiceTest {

    private val userJpaRepository = mock(UserJpaRepository::class.java)
    private val authInfoJpaRepository = mock(AuthInfoJpaRepository::class.java)
    private val jwtTokenProvider = mock(JwtTokenProvider::class.java)

    private val password = "review-pass-123"
    private val enabled = ReviewerProperties(
        email = "reviewer@example.com",
        passwordBcrypt = BCryptPasswordEncoder(4).encode(password)!!,
    )

    private fun service(properties: ReviewerProperties) =
        ReviewerAuthService(properties, userJpaRepository, authInfoJpaRepository, jwtTokenProvider)

    @Test
    fun `설정이 없으면 비활성 예외`() {
        assertThrows(ReviewerLoginDisabledException::class.java) {
            service(ReviewerProperties()).login("reviewer@example.com", password)
        }
    }

    @Test
    fun `비밀번호나 이메일이 틀리면 실패`() {
        val s = service(enabled)
        assertThrows(ReviewerLoginFailedException::class.java) { s.login("reviewer@example.com", "wrong") }
        assertThrows(ReviewerLoginFailedException::class.java) { s.login("other@example.com", password) }
    }

    @Test
    fun `맞으면 기존 심사 계정으로 토큰을 발급하고 프리미엄을 준다`() {
        val user = UserEntity(userId = 7L, email = "reviewer@example.com", nickname = "심사용 계정", isDeleted = true)
        val link = AuthInfoEntity(
            id = 1L,
            provider = AuthProvider.GOOGLE,
            authId = ReviewerAuthService.REVIEWER_AUTH_ID,
            user = user,
        )
        `when`(authInfoJpaRepository.findByAuthIdAndProvider(ReviewerAuthService.REVIEWER_AUTH_ID, AuthProvider.GOOGLE))
            .thenReturn(link)
        `when`(userJpaRepository.save(user)).thenReturn(user)
        `when`(jwtTokenProvider.getAccessToken(7L)).thenReturn("access")
        `when`(jwtTokenProvider.getRefreshToken(7L)).thenReturn("refresh")

        val response = service(enabled).login(" Reviewer@Example.com ", password)

        assertEquals("access", response.accessToken)
        assertEquals("refresh", response.refreshToken)
        assertTrue(user.isPremium)
        assertFalse(user.isDeleted)
    }

    @Test
    fun `심사 계정 이메일 판정은 대소문자를 무시하고 비활성이면 항상 false`() {
        assertTrue(enabled.isReviewerEmail("REVIEWER@example.com"))
        assertFalse(enabled.isReviewerEmail(null))
        assertFalse(ReviewerProperties().isReviewerEmail(""))
    }
}
