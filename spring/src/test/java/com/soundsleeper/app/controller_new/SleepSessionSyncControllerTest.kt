package com.soundsleeper.app.controller_new

import com.fasterxml.jackson.databind.JsonNode
import com.soundsleeper.app.config.JwtTokenProvider
import com.soundsleeper.app.service_new.SleepSessionSyncService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 세션 백업 엔드포인트(`POST /sleep/session`)의 바디 파싱·인증 가드.
 *
 * 실제 MVC 메시지 컨버터(Spring Boot 4 = Jackson 3)를 거치므로, 바디를 Jackson 2 JsonNode로 바로 받던
 * 시절의 "모든 업로드가 500" 회귀를 잡는다.
 */
@WebMvcTest(controllers = [SleepSessionSyncController::class])
@AutoConfigureMockMvc(addFilters = false)
@EnableWebSecurity
class SleepSessionSyncControllerTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @MockitoBean private lateinit var syncService: SleepSessionSyncService
    @MockitoBean private lateinit var jwtTokenProvider: JwtTokenProvider

    private fun authenticateAs(userId: String) {
        val principal = User.withUsername(userId).password("").authorities(emptyList()).build()
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(principal, null, principal.authorities)
    }

    @AfterEach
    fun clearSecurityContext() = SecurityContextHolder.clearContext()

    @Test
    fun `앱이 보낸 세션 JSON 은 200 으로 받아 사용자 ID 와 함께 서비스에 넘긴다`() {
        authenticateAs("7")

        mockMvc.perform(
            post("/sleep/session").contentType(MediaType.APPLICATION_JSON)
                .content("""{"sessionId":"s-1","updatedAt":1700000000000,"deepSleepMinutes":80.5}""")
        ).andExpect(status().isOk)

        val captor = ArgumentCaptor.forClass(JsonNode::class.java)
        verify(syncService).upsert(org.mockito.ArgumentMatchers.eq(7L), captor.capture() ?: EMPTY)
        assertEquals("s-1", captor.value["sessionId"].asText())
        assertEquals(80.5, captor.value["deepSleepMinutes"].asDouble())
    }

    @Test
    fun `JSON 이 아닌 바디는 400 이고 서비스는 호출되지 않는다`() {
        authenticateAs("7")

        mockMvc.perform(post("/sleep/session").contentType(MediaType.APPLICATION_JSON).content("{not json"))
            .andExpect(status().isBadRequest)

        verifyNoInteractions(syncService)
    }

    @Test
    fun `로그인하지 않으면 401`() {
        mockMvc.perform(post("/sleep/session").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized)

        verifyNoInteractions(syncService)
    }

    private companion object {
        // Kotlin 비널 파라미터에 Mockito 캡처(null 반환)를 넘기기 위한 자리표시.
        val EMPTY: JsonNode = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode()
    }
}
