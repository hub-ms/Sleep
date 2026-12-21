package com.somniwave.app.controller_new

import com.somniwave.app.config.JwtTokenProvider
import com.somniwave.app.data.remote.dto.response.AuthInfoResponse
import com.somniwave.app.data.remote.dto.response.UserResponse
import com.somniwave.app.enum_.AuthProvider
import com.somniwave.app.exception.LastAuthMethodException
import com.somniwave.app.exception.WithdrawnAccountException
import com.somniwave.app.exception.WithdrawnStatus
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import com.somniwave.app.service_new.AuthService
import com.somniwave.app.service_new.ReviewerAuthService
import com.somniwave.app.exception.ReviewerLoginException
import java.time.LocalDateTime

/**
 * 인증 컨트롤러 스모크 테스트. [AuthService]는 목(mock)으로 대체해 라우팅·인증 가드·
 * 예외→상태코드 매핑만 검증한다(서비스 내부 비즈니스 로직은 범위 밖).
 *
 * Spring Security 필터 체인은 끄고([AutoConfigureMockMvc] addFilters=false) 테스트가
 * [SecurityContextHolder]에 직접 인증을 주입해 `@AuthenticationPrincipal`에 들어갈 값만
 * 채운다 — 실제 JWT 발급/검증은 이 슬라이스의 관심사가 아니다. MockMvc가 같은 스레드에서
 * 동기적으로 디스패치하므로, 필터(스레드 전환 없이)가 없어도 이 방식으로 충분하다.
 * [EnableWebSecurity]는 `@AuthenticationPrincipal` 인자 리졸버를 이 슬라이스 컨텍스트에
 * 등록하기 위해서만 필요하다(실제 보안 규칙은 적용되지 않는다 — addFilters=false).
 * [JwtTokenProvider]는 슬라이스에 함께 올라오는 보안 설정이 의존할 수 있어 목으로만 채워 둔다.
 */
@WebMvcTest(AuthController::class)
@AutoConfigureMockMvc(addFilters = false)
@EnableWebSecurity
class AuthControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var authService: AuthService

    @MockitoBean
    private lateinit var jwtTokenProvider: JwtTokenProvider

    @MockitoBean
    private lateinit var reviewerAuthService: ReviewerAuthService

    private fun authenticateAs(userId: String) {
        val principal = User.withUsername(userId).password("").authorities(emptyList()).build()
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(principal, null, principal.authorities)
    }

    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    private fun sampleAuthInfoResponse() = AuthInfoResponse(
        accessToken = "access-token",
        refreshToken = "refresh-token",
        user = UserResponse(userId = 1L, nickname = "tester"),
        authId = "1",
        provider = AuthProvider.GOOGLE,
    )

    @Test
    fun `소셜 로그인은 인증 없이 호출 가능하고 서비스 응답을 그대로 돌려준다`() {
        `when`(authService.socialLogin(AuthProvider.GOOGLE, "raw-token", false))
            .thenReturn(sampleAuthInfoResponse())

        mockMvc.perform(
            post("/auth/social/GOOGLE")
                .header("X-Social-Token", "Bearer raw-token")
        )
            .andExpect(status().isOk)
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
    }

    @Test
    fun `심사관 로그인은 인증 없이 호출되고 성공하면 토큰을 돌려준다`() {
        // MockMvc 요청의 원격 주소는 127.0.0.1 이다.
        `when`(reviewerAuthService.login("r@x.com", "pw", "127.0.0.1")).thenReturn(sampleAuthInfoResponse())

        mockMvc.perform(
            post("/auth/reviewer")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"r@x.com","password":"pw"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.accessToken").value("access-token"))
    }

    @Test
    fun `심사관 로그인 실패는 꺼짐 404, 자격 불일치 401, 시도 초과 429 로 돌려준다`() {
        val body = """{"email":"r@x.com","password":"pw"}"""
        listOf(
            ReviewerLoginException.Disabled() to 404,
            ReviewerLoginException.Failed() to 401,
            ReviewerLoginException.RateLimited() to 429,
        ).forEach { (error, code) ->
            // when(...) 안에서 이미 예외를 던지도록 묶인 목을 다시 부르지 않게 doThrow 로 묶는다.
            doThrow(error).`when`(reviewerAuthService).login("r@x.com", "pw", "127.0.0.1")
            mockMvc.perform(post("/auth/reviewer").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().`is`(code))
        }
    }

    @Test
    fun `탈퇴는 인증된 사용자가 아니면 401을 받는다`() {
        mockMvc.perform(delete("/auth/withdraw"))
            .andExpect(status().isUnauthorized)

        verify(authService, never()).withdraw(anyLong(), any())
    }

    @Test
    fun `탈퇴는 인증된 사용자면 서비스로 위임하고 200을 돌려준다`() {
        authenticateAs("1")

        mockMvc.perform(
            delete("/auth/withdraw")
                .header("Authorization", "Bearer access-token")
        )
            .andExpect(status().isOk)

        verify(authService).withdraw(1L, "access-token")
    }

    @Test
    fun `마지막 로그인 수단 해제 시도는 409로 변환된다`() {
        authenticateAs("1")
        doThrow(LastAuthMethodException()).`when`(authService).disconnectSocial(1L, AuthProvider.KAKAO)

        mockMvc.perform(post("/auth/social/disconnect/KAKAO"))
            .andExpect(status().isConflict)
    }

    @Test
    fun `유예기간이 남은 탈퇴 계정으로 로그인하면 410과 복구 가능 여부를 함께 받는다`() {
        val restorableUntil = LocalDateTime.now().plusDays(3)
        `when`(authService.socialLogin(AuthProvider.KAKAO, "raw-token", false, false))
            .thenThrow(WithdrawnAccountException(restorableUntil = restorableUntil, status = WithdrawnStatus.RESTORABLE))

        mockMvc.perform(
            post("/auth/social/KAKAO")
                .header("X-Social-Token", "Bearer raw-token")
        )
            .andExpect(status().isGone)
            // 앱(WithdrawnAccountResponse DTO)은 이 키 이름 그대로 읽는다. "restorable" 로 바뀌면
            // 앱이 본문을 못 읽어 복구 다이얼로그가 반복되던 문제가 다시 생긴다.
            .andExpect(jsonPath("$.isRestorable").value(true))
            .andExpect(jsonPath("$.restorableUntil").isString)
            .andExpect(jsonPath("$.message").isString)
            .andExpect(jsonPath("$.status").value("RESTORABLE"))
    }
}
