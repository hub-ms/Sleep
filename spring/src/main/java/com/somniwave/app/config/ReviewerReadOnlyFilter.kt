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
 * 심사관 계정([ROLE_REVIEWER])을 읽기 전용으로 묶는다. [JwtAuthenticationFilter] 뒤에 둔다.
 *
 * - 조회(GET 등)와 로그아웃·토큰 재발급은 그대로 통과한다.
 * - 회원탈퇴는 계정 삭제 기능을 심사관이 확인할 수 있어야 해서 허용한다. 다음 심사관 로그인 때 서버가 되살린다.
 * - 수면 기록 백업(`POST /sleep/session`)은 저장하지 않고 204 로 끝낸다. 실패로 돌려주면 앱의 재시도 대기열이 막힌다.
 * - 그 밖의 쓰기(데이터 초기화, 세션 삭제, 로그인 수단 연결·해제, 결제 검증·복원 등)는 403 과
 *   `{"code":"REVIEWER_READ_ONLY"}` 로 막는다. 앱은 이 코드로 "심사용 계정에서는 사용할 수 없는 기능"을 안내한다.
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
            Decision.SKIP_SILENTLY -> response.status = HttpStatus.NO_CONTENT.value()
            Decision.FORBID -> {
                response.status = HttpStatus.FORBIDDEN.value()
                response.contentType = MediaType.APPLICATION_JSON_VALUE
                response.writer.write("""{"code":"$READ_ONLY_CODE"}""")
            }
        }
    }

    enum class Decision { ALLOW, SKIP_SILENTLY, FORBID }

    companion object {
        const val READ_ONLY_CODE = "REVIEWER_READ_ONLY"

        private val READ_METHODS = setOf(HttpMethod.GET.name(), HttpMethod.HEAD.name(), HttpMethod.OPTIONS.name())
        private val ALLOWED_WRITES = setOf(
            "POST /auth/logout",
            "POST /auth/refresh",
            "DELETE /auth/withdraw",
        )
        private val SILENT_WRITES = setOf("POST /sleep/session")

        /** 심사관 요청 하나를 어떻게 처리할지 정한다. */
        fun decide(method: String, path: String): Decision {
            val upper = method.uppercase()
            if (upper in READ_METHODS) return Decision.ALLOW
            val key = "$upper ${path.trimEnd('/')}"
            return when (key) {
                in ALLOWED_WRITES -> Decision.ALLOW
                in SILENT_WRITES -> Decision.SKIP_SILENTLY
                else -> Decision.FORBID
            }
        }
    }
}
