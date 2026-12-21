package com.somniwave.app.controller_new

import com.somniwave.app.config.JwtTokenProvider
import com.somniwave.app.config.RtdnPushVerifier
import com.somniwave.app.service_new.SubscriptionService
import org.junit.jupiter.api.Test
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.Base64

/**
 * Pub/Sub 푸시 구독은 `/api/billing/rtdn` 으로 보낸 적이 있다(12-10 전부 404 → 무한 재시도).
 * 두 경로 모두 같은 처리로 가는지 지킨다.
 */
@WebMvcTest(RtdnWebhookController::class)
@AutoConfigureMockMvc(addFilters = false)
@EnableWebSecurity
class RtdnWebhookControllerTest {

    @Autowired private lateinit var mockMvc: MockMvc
    @MockitoBean private lateinit var rtdnVerifier: RtdnPushVerifier
    @MockitoBean private lateinit var subscriptionService: SubscriptionService
    @MockitoBean private lateinit var jwtTokenProvider: JwtTokenProvider

    private fun envelope(token: String): String {
        val data = Base64.getEncoder().encodeToString(
            """{"subscriptionNotification":{"notificationType":4,"purchaseToken":"$token"}}""".toByteArray()
        )
        return """{"message":{"data":"$data","messageId":"1"},"subscription":"projects/p/subscriptions/s"}"""
    }

    @Test
    fun `기본 경로와 google-play 경로 모두 구독 알림을 처리한다`() {
        `when`(rtdnVerifier.verify("Bearer oidc")).thenReturn(true)

        for ((path, token) in listOf("/api/billing/rtdn" to "tok-a", "/api/billing/rtdn/google-play" to "tok-b")) {
            mockMvc.perform(
                post(path).header("Authorization", "Bearer oidc")
                    .contentType(MediaType.APPLICATION_JSON).content(envelope(token))
            ).andExpect(status().isOk)
            verify(subscriptionService).handleRtdn(token, 4)
        }
    }

    @Test
    fun `OIDC 검증에 실패하면 401`() {
        `when`(rtdnVerifier.verify("Bearer bad")).thenReturn(false)

        mockMvc.perform(
            post("/api/billing/rtdn").header("Authorization", "Bearer bad")
                .contentType(MediaType.APPLICATION_JSON).content(envelope("x"))
        ).andExpect(status().isUnauthorized)
    }
}
