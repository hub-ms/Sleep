package com.soundsleeper.app.config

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
                // 플랫폼 헬스체크. 인증을 걸면 로드밸런서가 멀쩡한 인스턴스를 죽은 것으로 본다.
                it.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                // 에러 디스패치까지 막혀 있으면 공개 엔드포인트의 미처리 예외가 전부 빈 403 으로
                // 나온다. 진짜 원인(400/500)이 가려져서 원격 호스트에서는 손도 못 댄다.
                it.requestMatchers("/error").permitAll()
                it.requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()
                it.requestMatchers(HttpMethod.GET, "/legal/**").permitAll()
                // 🐛 버그 수정: 로그인 전(또는 토큰 만료 뒤) 앱 버전 체크가 안 되면 강제
                // 업데이트 안내가 아예 못 뜬다. SettingViewModel은 이 호출이 실패(401)하면
                // latestVersion을 null로 받아 "최신 버전"으로 오판하므로, 업데이트가 있어도
                // 게스트/만료 사용자에게는 조용히 묻힌다.
                it.requestMatchers(HttpMethod.GET, "/api/v1/version/**").permitAll()
                it.requestMatchers("/auth/social/disconnect/**", "/auth/connect/**", "/auth/withdraw",
                    "/user/**").authenticated()
                it.requestMatchers(HttpMethod.POST, "/auth/social/*").permitAll()
                it.requestMatchers(HttpMethod.POST, "/auth/refresh").permitAll()
                // 스토어 심사 계정 로그인. 설정이 없으면 컨트롤러가 404 로 응답한다.
                it.requestMatchers(HttpMethod.POST, "/auth/reviewer").permitAll()
                // Google Play RTDN(Pub/Sub 푸시). RtdnWebhookController 주석은 permitAll 이라고
                // 적혀 있었지만 실제 규칙에는 없어서 anyRequest().authenticated() 에 걸렸다.
                // Pub/Sub 가 붙여 보내는 OIDC 토큰은 JwtAuthenticationFilter 가 검증할 수 있는
                // JWT 가 아니라, 모든 배달이 컨트롤러에 닿기도 전에 401 을 받고 무한 재시도됐다.
                // 실제 발신자 검증은 RtdnPushVerifier 가 따로 한다.
                it.requestMatchers(HttpMethod.POST, "/api/billing/rtdn/**").permitAll()
                // 게스트 페이월이 "지금 가입하면 얼리버드 요금"인지 판단하는 공개 요금제 분기.
                // 계정 정보를 전혀 담지 않는다(전환 시각과 그 시각이 지났는지뿐).
                it.requestMatchers(HttpMethod.GET, "/api/billing/pricing-tier/public").permitAll()
                it.anyRequest().authenticated()
            }
            // ✅ FIX #3: Filter ordering is correct
            .addFilterBefore(
                JwtAuthenticationFilter(jwtTokenProvider),
                UsernamePasswordAuthenticationFilter::class.java
            )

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