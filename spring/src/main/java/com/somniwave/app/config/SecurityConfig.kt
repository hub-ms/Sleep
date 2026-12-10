package com.somniwave.app.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.http.HttpStatus

/** Spring Security 설정: 세션 없는 JWT 인증, 공개/보호 경로 규칙, CORS. */
@Configuration
class SecurityConfig(
    private val jwtTokenProvider: JwtTokenProvider,
    private val reviewerProperties: ReviewerProperties,
    // 브라우저에서 접근하는 출처만 적는다(안드로이드 네이티브 클라이언트는 CORS 대상이 아니다).
    // 운영에서는 APP_CORS_ALLOWED_ORIGINS 환경변수로 지정하고, 없으면 로컬 개발용 기본값만 쓴다.
    @Value($$"${app.cors.allowed-origins:http://localhost:*}")
    private val corsAllowedOrigins: List<String>,
) {

    /** 경로별 접근 규칙과 JWT 필터를 등록한다. 인증이 필요한 경로에 토큰이 없으면 401로 응답한다. */
    @Bean
    fun filterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .cors { it.configurationSource(corsConfigurationSource()) }
            .sessionManagement {
                it.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            }
            .anonymous { }
            // 인증 없음/만료된 JWT는 401을 반환해야 클라이언트(Ktor Auth 플러그인)의
            // refreshTokens{} 자동 재발급 로직이 트리거된다. 이 설정이 없으면 Spring Security
            // 기본값인 403이 반환되어(Ktor는 401에서만 재시도) 토큰이 만료될 때마다 재로그인 없이는
            // 아무 보호된 API도 호출할 수 없게 된다.
            .exceptionHandling { it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)) }
            .authorizeHttpRequests {
                it.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                it.requestMatchers("/error").permitAll()
                it.requestMatchers(HttpMethod.GET, "/legal/**").permitAll()
                it.requestMatchers(HttpMethod.GET, "/api/v1/version/**").permitAll()
                it.requestMatchers(HttpMethod.GET, "/api/v1/app-config").permitAll()
                it.requestMatchers("/auth/social/disconnect/**", "/auth/connect/**", "/auth/withdraw", "/user/**").authenticated()
                it.requestMatchers(HttpMethod.POST, "/auth/social/*").permitAll()
                it.requestMatchers(HttpMethod.POST, "/auth/refresh").permitAll()
                it.requestMatchers(HttpMethod.POST, "/auth/reviewer").permitAll()
                it.requestMatchers(HttpMethod.POST, "/api/billing/rtdn", "/api/billing/rtdn/google-play/**").permitAll()
                it.requestMatchers(HttpMethod.POST, "/api/billing/early-bird/guest").permitAll()
                it.anyRequest().authenticated()
            }
            // ✅ FIX #3: Filter ordering is correct
            .addFilterBefore(
                JwtAuthenticationFilter(jwtTokenProvider, reviewerProperties),
                UsernamePasswordAuthenticationFilter::class.java
            )
            // 심사관 계정은 인증 직후 읽기 전용 규칙을 적용한다.
            .addFilterAfter(ReviewerReadOnlyFilter(), JwtAuthenticationFilter::class.java)

        return http.build()
    }

    /** 브라우저에서 오는 요청에 대한 CORS 허용 규칙. 허용 출처는 설정값에서 읽는다(네이티브 앱 요청은 CORS와 무관하다). */
    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val config = CorsConfiguration().apply {
            // 이름을 corsAllowedOrigins 로 둔 이유: apply 블록 안에서 allowedOrigins 라고 쓰면
            // 수신 객체(CorsConfiguration)의 동명 프로퍼티(= null)가 잡혀서 아무 출처도 허용되지
            // 않는다(모든 CORS 요청이 403 "Invalid CORS request"). 컴파일은 통과하므로 런타임에만 드러난다.
            allowedOriginPatterns = corsAllowedOrigins

            allowedMethods = listOf("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH")
            allowedHeaders = listOf("*")
            allowCredentials = false
            exposedHeaders = listOf("Authorization", "Content-Type")
            maxAge = 3600
        }

        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/**", config)
        return source
    }
}