package com.somniwave.app.config

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User
import org.springframework.web.filter.OncePerRequestFilter

/**
 * 요청마다 `Authorization: Bearer <JWT>`를 확인해, 유효하면 userId를 사용자 이름으로 하는 인증 정보를
 * SecurityContext에 넣는 필터. 토큰이 없거나 잘못되면 익명으로 그대로 통과시키고, 접근 허용 여부는
 * SecurityConfig의 경로 규칙이 정한다.
 *
 * 빈으로 등록하지 않는다 — SecurityConfig 가 직접 만들어 보안 필터 체인에만 넣는다. `@Component` 로
 * 두면 Spring Boot 가 서블릿 필터로도 자동 등록해 같은 필터가 체인 밖에 한 번 더 걸린다.
 */
import org.springframework.data.redis.core.RedisTemplate

class JwtAuthenticationFilter(
    private val jwtTokenProvider: JwtTokenProvider,
    private val reviewerProperties: ReviewerProperties = ReviewerProperties(),
    private val redisTemplate: RedisTemplate<String, String>? = null,
) : OncePerRequestFilter() {

    private val logger = LoggerFactory.getLogger(JwtAuthenticationFilter::class.java)

    /**
     * RTDN 푸시는 앱 JWT 가 아니라 Google OIDC 토큰을 달고 온다(검증은 RtdnPushVerifier).
     * 여기서 우리 키로 검증하려 들면 매 알림마다 서명 오류 로그만 쌓이므로 건너뛴다.
     */
    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.servletPath.startsWith(RTDN_PATH_PREFIX)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val authHeader = request.getHeader("Authorization")

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            val token = authHeader.substring(7)

            if (redisTemplate != null && java.lang.Boolean.TRUE == redisTemplate.hasKey("BLACKLIST:$token")) {
                logger.debug("블랙리스트에 등록된 JWT 토큰 거부 - token: $token")
                SecurityContextHolder.clearContext()
                filterChain.doFilter(request, response)
                return
            }

            if (jwtTokenProvider.validateToken(token)) {
                try {
                    val userId = jwtTokenProvider.extractUserId(token)
                    val username = userId.toString()
                    val reviewer = jwtTokenProvider.isReviewer(token)

                    // 심사관 로그인을 끄면(승인 후) 이미 발급한 심사 토큰도 바로 인증되지 않는다.
                    if (reviewer && !reviewerProperties.isEnabled()) {
                        SecurityContextHolder.clearContext()
                        logger.debug("심사관 로그인이 꺼져 있어 심사 토큰을 거부 - userId: $userId")
                        filterChain.doFilter(request, response)
                        return
                    }

                    val userDetails = User.withUsername(username)
                        .password("")
                        .authorities(if (reviewer) listOf(SimpleGrantedAuthority(ROLE_REVIEWER)) else emptyList())
                        .build()

                    val authentication = UsernamePasswordAuthenticationToken(
                        userDetails, null, userDetails.authorities
                    )
                    SecurityContextHolder.getContext().authentication = authentication
                    logger.debug("JWT 인증 성공 - userId: $userId")
                } catch (e: Exception) {
                    logger.error("JWT 인증 처리 중 예외: ${e.message}")
                    SecurityContextHolder.clearContext()
                }
            } else {
                SecurityContextHolder.clearContext()
                logger.debug("JWT 만료 또는 유효하지 않음 - anonymous로 진행")
            }
        }
        filterChain.doFilter(request, response)
    }
}

/** 심사관 토큰에 붙는 권한. [ReviewerReadOnlyFilter] 가 이 권한으로 쓰기 요청을 막는다. */
const val ROLE_REVIEWER = "ROLE_REVIEWER"

/** Pub/Sub RTDN 푸시 경로. JWT 필터가 건너뛴다. */
const val RTDN_PATH_PREFIX = "/api/billing/rtdn"
