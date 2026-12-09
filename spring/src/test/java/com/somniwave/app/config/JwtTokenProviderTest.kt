package com.somniwave.app.config

import jakarta.servlet.FilterChain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User

/** JWT 발급·검증·만료 계산과, 그 토큰으로 요청을 인증하는 필터를 함께 검증한다. */
class JwtTokenProviderTest {

    private val secret = "test-secret-key-that-is-long-enough-for-hs256-signing!!"
    private val provider = JwtTokenProvider(JwtProperties(secretKey = secret, accessTokenExpiry = 60_000L, refreshTokenExpiry = 120_000L))

    @AfterEach
    fun clear() = SecurityContextHolder.clearContext()

    @Test
    fun `발급한 access 토큰은 검증되고 userId 를 되돌려준다`() {
        val token = provider.getAccessToken(42L)

        assertTrue(provider.validateToken(token))
        assertEquals(42L, provider.extractUserId(token))
    }

    @Test
    fun `남은 시간은 설정한 만료 시간 이내다`() {
        val remaining = provider.getRemainingTime(provider.getRefreshToken(1L))

        assertTrue(remaining in 1..120_000L)
    }

    @Test
    fun `다른 키로 서명했거나 형식이 깨진 토큰은 거부한다`() {
        val other = JwtTokenProvider(JwtProperties(secretKey = secret.reversed()))

        assertFalse(provider.validateToken(other.getAccessToken(1L)))
        assertFalse(provider.validateToken("not.a.jwt"))
        assertEquals(0L, provider.getRemainingTime("not.a.jwt"))
    }

    @Test
    fun `이미 만료된 토큰은 검증에 실패한다`() {
        val expired = JwtTokenProvider(JwtProperties(secretKey = secret, accessTokenExpiry = 1L)).getAccessToken(1L)
        Thread.sleep(5)

        assertFalse(provider.validateToken(expired))
    }

    @Test
    fun `필터는 유효한 Bearer 토큰이면 userId 를 사용자 이름으로 인증하고 다음 필터로 넘긴다`() {
        val request = MockHttpServletRequest().apply { addHeader("Authorization", "Bearer ${provider.getAccessToken(9L)}") }
        val chain = mock(FilterChain::class.java)

        JwtAuthenticationFilter(provider).doFilter(request, MockHttpServletResponse(), chain)

        val principal = SecurityContextHolder.getContext().authentication?.principal as User
        assertEquals("9", principal.username)
        verify(chain).doFilter(org.mockito.Mockito.eq(request), org.mockito.Mockito.any())
    }

    @Test
    fun `필터는 토큰이 없거나 잘못되면 익명으로 그대로 넘긴다`() {
        val chain = mock(FilterChain::class.java)
        val bad = MockHttpServletRequest().apply { addHeader("Authorization", "Bearer broken") }

        JwtAuthenticationFilter(provider).doFilter(bad, MockHttpServletResponse(), chain)

        assertNull(SecurityContextHolder.getContext().authentication)
        verify(chain).doFilter(org.mockito.Mockito.eq(bad), org.mockito.Mockito.any())
    }

    private val reviewerOn = ReviewerProperties(loginEnabled = true, allowedEmail = "r@x.com", firebaseWebApiKey = "k")

    @Test
    fun `심사관 토큰은 reviewer 표시가 붙고 일반 토큰은 붙지 않는다`() {
        assertTrue(provider.isReviewer(provider.getAccessToken(1L, reviewer = true)))
        assertTrue(provider.isReviewer(provider.getRefreshToken(1L, reviewer = true)))
        assertFalse(provider.isReviewer(provider.getAccessToken(1L)))
        assertFalse(provider.isReviewer("not.a.jwt"))
    }

    @Test
    fun `심사관 로그인이 켜져 있으면 필터가 심사관 권한을 붙인다`() {
        val request = MockHttpServletRequest().apply { addHeader("Authorization", "Bearer ${provider.getAccessToken(5L, reviewer = true)}") }

        JwtAuthenticationFilter(provider, reviewerOn).doFilter(request, MockHttpServletResponse(), mock(FilterChain::class.java))

        val authorities = SecurityContextHolder.getContext().authentication!!.authorities.map { it.authority }
        assertEquals(listOf(ROLE_REVIEWER), authorities)
    }

    @Test
    fun `심사관 로그인을 끄면 이미 발급한 심사 토큰은 인증되지 않는다`() {
        val request = MockHttpServletRequest().apply { addHeader("Authorization", "Bearer ${provider.getAccessToken(5L, reviewer = true)}") }
        val chain = mock(FilterChain::class.java)

        JwtAuthenticationFilter(provider, reviewerOn.copy(loginEnabled = false)).doFilter(request, MockHttpServletResponse(), chain)

        assertNull(SecurityContextHolder.getContext().authentication)
        verify(chain).doFilter(org.mockito.Mockito.eq(request), org.mockito.Mockito.any())
    }
}
