package com.soundsleeper.app.controller_new

import com.soundsleeper.app.config.JwtTokenProvider
import com.soundsleeper.app.data.remote.dto.response.SleepBriefingResponse
import com.soundsleeper.app.data.remote.dto.response.UserResponse
import com.soundsleeper.app.service_new.SleepAdviceService
import com.soundsleeper.app.service_new.SleepBriefingService
import com.soundsleeper.app.service_new.SleepService
import com.soundsleeper.app.service_new.UserService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.ArgumentMatchers.anyLong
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 수면 기록 삭제, 위젯 브리핑, 닉네임 변경 API 의 라우팅·인증 가드·상태코드 매핑.
 * 서비스는 목으로 대체한다([AuthControllerTest]와 같은 슬라이스 구성).
 */
@WebMvcTest(controllers = [SleepController::class, SleepAdviceController::class, UserController::class])
@AutoConfigureMockMvc(addFilters = false)
@EnableWebSecurity
class SleepAndUserControllerTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @MockitoBean private lateinit var sleepService: SleepService
    @MockitoBean private lateinit var sleepAdviceService: SleepAdviceService
    @MockitoBean private lateinit var sleepBriefingService: SleepBriefingService
    @MockitoBean private lateinit var userService: UserService
    @MockitoBean private lateinit var jwtTokenProvider: JwtTokenProvider

    private fun authenticateAs(userId: String) {
        val principal = User.withUsername(userId).password("").authorities(emptyList()).build()
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(principal, null, principal.authorities)
    }

    @AfterEach
    fun clearSecurityContext() = SecurityContextHolder.clearContext()

    // ── 수면 기록 삭제 ──────────────────────────────────────

    @Test
    fun `세션 삭제는 로그인한 사용자 범위로 문자열 세션 ID 를 넘긴다`() {
        authenticateAs("7")

        mockMvc.perform(delete("/api/sleep-session/a1b2-c3"))
            .andExpect(status().isNoContent)

        verify(sleepService).delete(7L, "a1b2-c3")
    }

    @Test
    fun `reset 경로는 세션 ID 로 해석되지 않고 전체 삭제로 간다`() {
        authenticateAs("7")

        mockMvc.perform(delete("/api/sleep-session/reset"))
            .andExpect(status().isNoContent)

        verify(sleepService).deleteAllForUser(7L)
        verify(sleepService, never()).delete(7L, "reset")
    }

    @Test
    fun `로그인하지 않으면 삭제는 401`() {
        mockMvc.perform(delete("/api/sleep-session/x")).andExpect(status().isUnauthorized)
        verifyNoInteractions(sleepService)
    }

    // ── 위젯 브리핑 ─────────────────────────────────────────

    @Test
    fun `브리핑은 비로그인 401, 무료 사용자 403`() {
        mockMvc.perform(get("/api/sleep-advice/briefing")).andExpect(status().isUnauthorized)

        authenticateAs("3")
        `when`(userService.isPremium(3L)).thenReturn(false)
        mockMvc.perform(get("/api/sleep-advice/briefing")).andExpect(status().isForbidden)
        verify(sleepBriefingService, never()).latestBriefing(anyLong())
    }

    @Test
    fun `프리미엄 사용자는 최근 기록 브리핑을 받는다`() {
        authenticateAs("3")
        `when`(userService.isPremium(3L)).thenReturn(true)
        `when`(sleepBriefingService.latestBriefing(3L)).thenReturn(SleepBriefingResponse("요약", "소음", "2026-11-21"))

        mockMvc.perform(get("/api/sleep-advice/briefing"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.briefingText").value("요약"))
            .andExpect(jsonPath("$.sessionDate").value("2026-11-21"))
    }

    // ── 닉네임 변경 ─────────────────────────────────────────

    @Test
    fun `닉네임 변경 성공 시 바뀐 사용자 정보를 돌려준다`() {
        authenticateAs("1")
        `when`(userService.updateNickname(1L, "새벽별")).thenReturn(UserResponse(userId = 1L, nickname = "새벽별"))

        mockMvc.perform(
            patch("/user/nickname").contentType(MediaType.APPLICATION_JSON).content("""{"nickname":"새벽별"}""")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.nickname").value("새벽별"))
    }

    @Test
    fun `길이 위반은 400, 중복·쿨다운은 409 로 사용자 문구를 그대로 돌려준다`() {
        authenticateAs("1")
        `when`(userService.updateNickname(1L, "a")).thenThrow(IllegalArgumentException("닉네임은 2~12자여야 해요."))
        `when`(userService.updateNickname(1L, "중복")).thenThrow(IllegalStateException("이미 사용 중인 닉네임이에요."))

        mockMvc.perform(patch("/user/nickname").contentType(MediaType.APPLICATION_JSON).content("""{"nickname":"a"}"""))
            .andExpect(status().isBadRequest)
            .andExpect(content().string("닉네임은 2~12자여야 해요."))
        mockMvc.perform(patch("/user/nickname").contentType(MediaType.APPLICATION_JSON).content("""{"nickname":"중복"}"""))
            .andExpect(status().isConflict)
            .andExpect(content().string("이미 사용 중인 닉네임이에요."))
    }

    @Test
    fun `로그인하지 않으면 닉네임 변경은 401`() {
        mockMvc.perform(patch("/user/nickname").contentType(MediaType.APPLICATION_JSON).content("""{"nickname":"x"}"""))
            .andExpect(status().isUnauthorized)
    }
}
