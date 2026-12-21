package com.somniwave.app.config

import com.somniwave.app.config.ReviewerReadOnlyFilter.Decision
import jakarta.servlet.FilterChain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder

/** 심사관 계정의 읽기 전용 규칙. */
class ReviewerReadOnlyFilterTest {

    @AfterEach
    fun clear() = SecurityContextHolder.clearContext()

    private fun authenticate(reviewer: Boolean) {
        val authorities = if (reviewer) listOf(SimpleGrantedAuthority(ROLE_REVIEWER)) else emptyList()
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken("1", null, authorities)
    }

    @Test
    fun `조회와 로그아웃·재발급·탈퇴는 허용한다`() {
        assertEquals(Decision.ALLOW, ReviewerReadOnlyFilter.decide("GET", "/api/billing/status"))
        assertEquals(Decision.ALLOW, ReviewerReadOnlyFilter.decide("POST", "/auth/logout"))
        assertEquals(Decision.ALLOW, ReviewerReadOnlyFilter.decide("POST", "/auth/refresh"))
        assertEquals(Decision.ALLOW, ReviewerReadOnlyFilter.decide("DELETE", "/auth/withdraw"))
    }

    @Test
    fun `수면 기록 백업은 저장하지 않고 성공처럼 끝낸다`() {
        assertEquals(Decision.SKIP_SILENTLY, ReviewerReadOnlyFilter.decide("POST", "/sleep/session"))
    }

    @Test
    fun `그 밖의 쓰기는 막는다`() {
        listOf(
            "DELETE" to "/api/sleep-session/reset",
            "DELETE" to "/api/sleep-session/abc",
            "POST" to "/auth/connect/social",
            "POST" to "/auth/social/disconnect/GOOGLE",
            "PATCH" to "/user/nickname",
            "POST" to "/api/billing/verify",
            "POST" to "/api/billing/restore",
        ).forEach { (method, path) ->
            assertEquals(Decision.FORBID, ReviewerReadOnlyFilter.decide(method, path), "$method $path")
        }
    }

    @Test
    fun `심사관의 막힌 쓰기는 403 과 읽기 전용 코드로 응답하고 다음 필터로 넘기지 않는다`() {
        authenticate(reviewer = true)
        val response = MockHttpServletResponse()
        val chain = mock(FilterChain::class.java)
        val request = MockHttpServletRequest("DELETE", "/api/sleep-session/reset")

        ReviewerReadOnlyFilter().doFilter(request, response, chain)

        assertEquals(403, response.status)
        assertEquals("""{"code":"REVIEWER_READ_ONLY"}""", response.contentAsString)
        verify(chain, never()).doFilter(org.mockito.Mockito.any(), org.mockito.Mockito.any())
    }

    @Test
    fun `일반 사용자의 쓰기는 그대로 통과한다`() {
        authenticate(reviewer = false)
        val chain = mock(FilterChain::class.java)
        val request = MockHttpServletRequest("DELETE", "/api/sleep-session/reset")

        ReviewerReadOnlyFilter().doFilter(request, MockHttpServletResponse(), chain)

        verify(chain).doFilter(org.mockito.Mockito.eq(request), org.mockito.Mockito.any())
    }
}
