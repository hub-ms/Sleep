package com.somniwave.app.config

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter

/**
 * 심사관 계정([ROLE_REVIEWER])의 쓰기 요청을 명시적으로 허용 목록으로 제한한다. [JwtAuthenticationFilter] 뒤에 둔다.
 *
 * - 심사관 계정에서도 로그인 수단 연결·해제, 수면 기록 생성·삭제·초기화, 구독 검증·복원,
 *   닉네임 변경을 실제로 실행할 수 있도록 명시적인 본인 범위 API만 허용한다.
 * - Play 결제 RTDN 등 서버 간 웹훅과 목록에 없는 모든 쓰기 경로는 계속 차단한다.
 *
 * 빈으로 등록하지 않는다 — SecurityConfig 가 직접 만들어 보안 필터 체인에만 넣는다.
 */
class ReviewerReadOnlyFilter : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val isReviewer = SecurityContextHolder.getContext().authentication
            ?.authorities?.any { it.authority == ROLE_REVIEWER } == true
        if (!isReviewer) {
            filterChain.doFilter(request, response)
            return
        }
        when (decide(request.method, request.requestURI)) {
            Decision.ALLOW -> filterChain.doFilter(request, response)
            Decision.FORBID -> {
                response.status = HttpStatus.FORBIDDEN.value()
                response.contentType = MediaType.APPLICATION_JSON_VALUE
                response.writer.write("""{"code":"$READ_ONLY_CODE"}""")
            }
        }
    }

    enum class Decision { ALLOW, FORBID }

    companion object {
        const val READ_ONLY_CODE = "REVIEWER_READ_ONLY"

        private val READ_METHODS = setOf(HttpMethod.GET.name(), HttpMethod.HEAD.name(), HttpMethod.OPTIONS.name())
        private val ALLOWED_WRITES = setOf(
            "POST /auth/logout",
            "POST /auth/refresh",
            "DELETE /auth/withdraw",
            "POST /auth/connect/social",
            "POST /auth/social/disconnect/{provider}",
            "POST /sleep/session",
            "DELETE /api/sleep-session/reset",
            "POST /api/billing/verify",
            "POST /api/billing/restore",
            "PATCH /user/nickname",
        )
        private const val SLEEP_DELETE_PREFIX = "DELETE /api/sleep-session/"

        /** 심사관 요청 하나를 어떻게 처리할지 정한다. */
        fun decide(method: String, path: String): Decision {
            val upper = method.uppercase()
            if (upper in READ_METHODS) return Decision.ALLOW
            val key = "$upper ${path.trimEnd('/')}"
            return when {
                key in ALLOWED_WRITES -> Decision.ALLOW
                upper == HttpMethod.POST.name() && path.startsWith("/auth/social/disconnect/") &&
                    path.removePrefix("/auth/social/disconnect/").isNotBlank() &&
                    '/' !in path.removePrefix("/auth/social/disconnect/") -> Decision.ALLOW
                upper == HttpMethod.DELETE.name() && path.startsWith("/api/sleep-session/") &&
                    path.removePrefix("/api/sleep-session/").isNotBlank() &&
                    '/' !in path.removePrefix("/api/sleep-session/") -> Decision.ALLOW
                else -> Decision.FORBID
            }
        }
    }
}
